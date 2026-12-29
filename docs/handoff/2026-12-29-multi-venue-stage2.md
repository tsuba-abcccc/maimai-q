# 阶段 2 交接：服务端请求级机厅上下文与多机厅 API（盘点与实施方案）

日期：2026-12-29。分支：`feature/multi-venue`。

## 本阶段的实际状态

**本阶段没有修改任何代码**（`git status` 只有未跟踪的阶段 1 交接文档 `docs/handoff/2026-12-29-multi-venue-stage1.md`）。原因是：本阶段的调研已经定位了 `cloud-server/app.py` 中所有需要改动的行与函数，但还没有写入任何改动。下一次接续时应**直接从"阶段 2 实施方案"第 1 步开始在 `app.py` 落地**，不需要重复只读调研。

当前基线验证：

```
cd /Users/tsuba_abcccc/Developer/maimai-q/cloud-server
.venv/bin/python -m unittest test_app test_test_sync test_webpush
# Ran 545 tests in ~40s, OK
```

阶段 1（已提交 `b969e39`）交付：schema 9、`service_instance`、`venue` 多机厅列、`queue_snapshot`/`terminal_status`/`player_queue_action_settings` 按机厅唯一、`terminal_command`/`terminal_connection` 加 `venue_id`、`player_venue_usage`/`player_venue_visit`、`.pre-v9.bak` 备份、迁移测试。详见 `docs/handoff/2026-12-29-multi-venue-stage1.md`。

## 关键约束（实施时必须遵守）

- 请求级机厅上下文：**不能信任客户端提交的机厅 ID**，必须在服务端校验归属。管理端没传目标机厅时，单机厅兼容默认机厅；**多机厅时不能静默操作默认机厅**，要报明确的 409/400（例如 `VENUE_ID_REQUIRED`）。
- 终端绑定：已注册终端按 `registered_terminal.venue_id` 解析；`authorize_terminal_venue()` 对 schema>=8 的客户端要求 `X-Queue-Venue-ID`，且应比对**已注册终端绑定的机厅**，而不是 `read_active_venue`。
- DISABLED 机厅：不能排队/不能接收公开访问；不出现在公开的有效机厅列表；管理端仍可查看和重新启用；历史数据保留。
- 实例级 vs 机厅级：玩家资料、账户、登录、编号是实例级（不放 `venue_id`）；队列快照、命令、终端状态、设置、日志、使用记录是机厅级。
- 改 `terminal_command` 的所有查询/更新都要加 `venue_id` 过滤（尤其 `publish_snapshot` L9463/L9488 两处接管 UPDATE 全局无过滤，必须加 `AND venue_id = ?`）。
- 只读调研时确认过：SQLite 用户自定义函数抛异常会变成 `sqlite3.OperationalError: user-defined function raised exception`，如果实现 `active_venue_id()` 自定义函数，异常返回码会丢失，所以**建议改用绑定参数或请求上下文 helper，不要用自定义 SQL 函数传递业务错误**。
- 每个新增 `/api/` 路由前缀都要在 `nginx-location.conf.example` 中加 `^~` location，否则 `test_nginx_example_proxies_all_api_routes_before_the_site_fallback` 失败。

## 阶段 2 实施方案（按顺序落地）

### 1. 请求级机厅上下文 helper

在 `read_default_venue` / `read_active_venue`（app.py L10214/L10231）附近新增：

- `resolve_request_venue(connection) -> sqlite3.Row`：
  1. 终端请求：取 `X-Device-ID` → `SELECT venue_id FROM registered_terminal WHERE terminal_id=?`；没有注册记录时回退默认机厅（兼容现有 schema 1-7 和 `test_previous_terminal_cannot_correct_timeout_after_takeover` 中未注册的 `terminal-2`）。
  2. 管理端请求：读显式目标机厅（见第 2 步），未提供时若有效机厅只有 1 个则用默认机厅，否则返回 409 `VENUE_ID_REQUIRED`（或 400）。目标机厅可以是 DISABLED。
  3. 公开/玩家请求：读 `?venue=<venue_code>` 或路径中的机厅编号（见第 4 步）；只有一个 ACTIVE 机厅时兼容旧入口。找不到或机厅为 DISABLED 时返回 404 或 409 明确错误（不静默落到默认机厅）。
  4. Bot：保持默认机厅行为（`authorize_bot_link` L19554/L19560 读取默认快照的 `onebot_sync_enabled`）。
- 将 `read_active_venue(connection)` 改为调用上下文 helper；但注意它被约 25 处调用（列表见下方探查结果），其中 `authorize_terminal_venue`（L19523）要改为比对已绑定机厅，`take_terminal_offline_notices_for_period`（L23361）应改用参数 `period` 的 venue，`read_player_queue_action_settings`/`serialize_player_queue_action_settings`（L24881/L24935/L25000）应按上下文机厅。
- 所有 45 处 `queue_snapshot WHERE venue_id = (SELECT venue_id FROM venue ORDER BY is_default DESC ... LIMIT 1)` 改为使用请求上下文机厅 `venue["venue_id"]`（直接用参数绑定；`sqlite3.Row` 支持 `["venue_id"]`）。函数分布见下。初始化/迁移 SQL（L1925/1948/1951/2064/2127/3002/3045/3131/3258）**不改**。
- 需要实例级 venue 信息展示的 5 处 `JOIN (SELECT ... FROM venue WHERE is_default = 1)`（L4461/4815/5126/5627/5771）和 `serialize_profile_memory`（L7623）是实例级身份（玩家账户/绑定/资料会话），不依赖当前机厅；可以改为 `ORDER BY is_default DESC, ... LIMIT 1` 的行子查询，或接受一个 `venue_id` 参数（账户 token 携带当前机厅时）。最简单兼容：保留默认机厅语义的 `JOIN (SELECT ... FROM venue ORDER BY is_default DESC, sort_order ASC, created_at ASC, venue_id ASC LIMIT 1)`。

### 2. 管理端显式目标机厅

管理端是实例级管理令牌，不绑定机厅。设计：

- 所有 `/api/queue-management/*` 管理路由接受 `X-Queue-Venue-ID` 头或 `?venue_id=<uuid>` 查询参数；两者同时给出且不一致 → 400/409。
- 管理端在列表/详情/编辑/停用/启用等新 API 中显式传 `venue_id` 路径参数（例如 `PATCH /api/queue-management/venues/<venue_id>`）。
- 已存在的 30+ 个管理接口未传机厅时：单机厅保持默认机厅兼容（545 项现有测试全部不传），多机厅时报 409 `VENUE_ID_REQUIRED`（错误文案如"当前服务端包含多个机厅，请先选择机厅。"）。**不要把"未传"静默解析成默认机厅**（多机厅下）。
- 目标机厅存在但属于其他实例/不存在 → 404 或 409（不能泄露）。
- `create_simple_management_command`（L24254）、各 `create_management_*` 命令构造函数读取的快照查询（列表见下）全部改成上下文机厅；`insert_terminal_command`（L22317）加 `venue_id` 参数并写入列（13 个调用点全部补 `venue_id=snapshot_row["venue_id"]`；两处直接 INSERT L16265 与 L17232 补列）。如只以唯一索引 `terminal_command_one_pending_profile` 涉及 (device_id, command_type, profile_id)，device 已属于单机厅，可不改索引。
- `list_management_commands`（L22624）按目标机厅的快照 `device_id` 及 `venue_id` 过滤 waiting/recent；`cancel_management_command`（L22694）按 command_id 并对 `venue_id` 校验（不允许跨机厅取消）；`take_command_failures`（L23903）按每一行的 `venue_id` 取对应快照构造 `CommandListContext`；`pending_command_count`/`pending_command_of_type`（L22683/L24338）加 venue 过滤或在调用方按机厅 device 过滤。
- `expire_pending_commands`（L18684）保持全局（按时间/状态），无需机厅过滤。

### 3. 实例与机厅管理 API（新增）

新增路由（要在 `nginx-location.conf.example` 给新前缀加 `^~`）：

- 实例信息（公开，供管理端和终端读）：`GET /api/queue-instance`（或 `/api/queue-venues/instance`）：`{"instance_id","name","code","public_url"}`。`public_url` 取 `PUBLIC_SITE_URL` 配置（现有 config 键名见下），名称取 `service_instance.instance_name`（可空，未设置为空字符串或 null）。区分服务端身份（名称/编号/实例 ID/访问地址）与机厅身份（venue id/code/name/city/status）。
- 管理端更新服务端名称：`PATCH /api/queue-management/instance`（body `instance_name` 1..40）；可选展示编号只读。
- 公开有效机厅列表：`GET /api/queue-venues`（或 `/api/queue-status/venues`）：返回 ACTIVE 机厅 `[{id,code,name,city,status}]`（不含 DISABLED），按 `is_default DESC, sort_order, created_at, venue_id` 排序。终端安装流程与管理端选择器、移动端、网页端都用它。
- 管理端机厅列表：`GET /api/queue-management/venues` → 全部机厅（含 DISABLED）+ 运行状态摘要（是否有在线快照/终端在线/队列人数等可复用 `read_management_overview` 的在线判断）。
- 创建：`POST /api/queue-management/venues`，body：`{request_id, name, city?, description?, initial_settings: "default" | "copy_from": venue_id}`。必须：名称 1..40、城市 ≤20、说明 ≤200；生成唯一 `venue_id`（uuid4）、`venue_code`（`generate_venue_code`）、`profile_scope_id`（实例级 `PROFILE_SCOPE_ID` 或现有用法——阶段 1 中 venue.profile_scope_id 不再唯一，同一实例所有机厅共享 `PROFILE_SCOPE_ID`，需确认 `initialize_database` L1934 附近的写法）、`status='ACTIVE'`、`is_default=0`、`sort_order=max+1`。复制设置范围：仅复制 `venue_synced_settings` 的 settings（默认机版不给新机厅）、`venue.business_hours_json`、`player_queue_action_settings`（不含 blocked 列表）、机台配置（`venue_synced_settings` 中的 machine_groups/machines）——**不复制** `queue_snapshot`、`queue_event*`、`terminal_command`、`registered_terminal`（终端认证）、`terminal_status`、`terminal_connection`、`player_venue_usage`/`player_venue_visit`、`player_queue_action_block`、操作日志。默认设置 = 空（business_hours 空、synced settings 无、player action 关闭）。不强制创建时终端注册/机台配置。
- 详情：`GET /api/queue-management/venues/<venue_id>` → 机厅信息（id/code/name/city/description/status/is_default/created_at/updated_at）+ 概览摘要（终端列表/在线状态、当前队列人数、business_hours、synced settings revision、player_queue_action_settings、最近日志等；复用 `read_management_overview` 按目标机厅参数化）。区分实例级数据（玩家资料）与当前机厅数据。
- 编辑：`PATCH /api/queue-management/venues/<venue_id>`（name/city/description/sort_order）。
- 停用：`POST /api/queue-management/venues/<venue_id>/disable`：停用前检查队列及终端同步状态——队列有排队/游玩登记，或终端在线/有待处理命令/未完成同步时返回 409 并给出原因与确认参数（如 `force` 需谨慎，产品要求明确"停用前检查队列及终端同步状态"，拒绝并给原因即可，不做强制覆盖或需确认）。停用只设 `status='DISABLED'`，不删除数据。停用后：不能排队（`publish_snapshot` 拒绝 DISABLED 机厅，或终端离线后公开入口 404）、不出现在 `/api/queue-venues`、管理端列表/详情可见并可重新启用；保留历史数据。
- 启用：`POST /api/queue-management/venues/<venue_id>/enable`：`status='ACTIVE'`。
- 默认机厅不可停用？产品没有禁止，但原机厅是默认机厅，停用后其他机厅仍可用；如只有一个机厅则不允许停用（或允许但公开 API 明确 404），建议：唯一 ACTIVE 机厅可停用但给出确认；简化：只禁止停用默认机厅（`is_default=1`）以免旧入口失效，需在实现时记录决策。**建议**：允许停用默认机厅但公开入口回退到第一个 ACTIVE 机厅（single-active 兼容）；若 0 个 ACTIVE 则公开返回明确错误。

### 4. 公开入口与终端安装流程

- 公开查询接口（`/api/queue-status` GET、`/api/queue-logs`、`/api/queue-logs/<id>`、`/api/queue-versions`、`/api/versions`、`/api/queue-online/profile`、`/api/queue-online/join`、`/api/queue-online/commands/<id>`、`/api/queue-mobile/*`、玩家端 `/api/player-account/queue*`、`/api/player-account/queue-actions`、`/api/player-account/queue-commands`、`/api/player-profile-memory/queue` 等）按 `?venue=<venue_code>`（或请求头 `X-Queue-Venue-ID` + code）解析目标机厅；只有一个 ACTIVE 机厅时兼容旧 URL。`read_snapshot`（L10751）已经按 venue_id 读快照，只需换成上下文机厅；`read_queue_*`/`read_versions`/`read_bot_*`/`read_synced_profiles`/`read_online_profile`/`read_player_queue`/`read_player_status` 的 45 处子查询全部换成上下文机厅。
- 终端安装 `/api/queue-terminal/installation`（L10561）：
  - GET：未注册终端返回服务端信息 + 有效机厅列表（`{"instance":{...},"venues":[ACTIVE...],"venue":<current or null>,"multiple_venues": len(venues)>1 ...}`）以便终端选择所属机厅；已注册终端返回其绑定机厅信息（`venue` 为其所属机厅）。当前 `multiple_venues: False` 需动态为 `len(active_venues) > 1`。
  - POST：新终端（未注册）可自由选 `venue_id`（必须存在于 ACTIVE 机厅列表，否则 409 `VENUE_MISMATCH` 保留现有测试 `test_terminal_installation_rejects_a_different_expected_venue`）；已注册终端只能提交自己绑定的 `venue_id`，不同 → 409 `VENUE_MISMATCH`（不能自由切换归属）。
  - `upsert_registered_terminal`（L10519）已实现"已绑定其他机厅→ValidationError(code=VENUE_MISMATCH)"，保留。
  - 选择机厅不代表获得注册权限：现有 token + ALLOWED_DEVICE_ID 校验（`authorize_terminal` L19472）保持。
  - 更换归属：新增管理端 API（如 `POST /api/queue-management/venue-terminals/<terminal_id>/rebind` 或解绑 `DELETE /api/queue-management/venues/<venue_id>/terminals/<terminal_id>`）并重新授权：解绑时把原机厅该终端快照标记离线/清理其 terminal_status、terminal_connection、pending 命令（或 cancel）；不把原机厅队列/命令/状态转移给新机厅。
- `serialize_venue`（L10510）增加 `city`/`status`/`description` 等字段（保持 `id/code/name/registered` 兼容）。

### 5. 终端归属隔离与每机厅权威终端

- `authorize_terminal_venue`（L19493）：schema>=8 的 `X-Queue-Venue-ID` 与终端已注册机厅比对（未注册终端按选定/默认机厅）；已有的 `VENUE_ID_REQUIRED`/`VENUE_MISMATCH` 测试必须仍通过（`test_schema_eight_private_terminal_routes_require_the_active_venue` L2926 等在未注册终端 + 默认机厅下）。
- 每机厅权威终端：`publish_snapshot`（L8632）中的 `is_official_terminal`（L10449）/`PRIMARY_DEVICE_ID` 逻辑保持默认机厅兼容（`PRIMARY_DEVICE_ID` 针对默认机厅），其他机厅用 `registered_terminal.role='AUTHORITATIVE'`（或首台/接管逻辑）判断。保留测试 `test_previous_terminal_cannot_correct_timeout_after_takeover`（`terminal-2` 未注册、`ALLOWED_DEVICE_ID=""`、`PRIMARY_DEVICE_ID="terminal-2"`、schema 3 快照接管、重置旧终端命令）——所以默认机厅的未注册终端接管路径必须保留。
- `publish_snapshot` 6 处 `UPDATE terminal_command`（L9043/9069/9197/9231/9463/9488）加 `AND venue_id = ?`（绑定当前快照机厅）；L9463/L9488 原本无过滤，必须加。
- `read_terminal_commands`（L18337）/`complete_terminal_command`（L18527）按终端所属机厅：命令查询加 `venue_id = ?`，快照校验用该机厅快照。
- 终端离线通知：`note_terminal_contact`（L23137）按终端已注册机厅解析（未注册回退默认）；`take_terminal_offline_notices`（L23308）遍历所有未关闭的 `terminal_connection` period，每个按 `period["venue_id"]` 取 venue（NULL 回退默认），`take_terminal_offline_notices_for_period`（L23330）内部 L23361 改用传入的 `venue["display_name"]` 而不是 `read_active_venue`。
- `push_reminders`（L8564）遍历所有 ACTIVE 机厅的快照（或至少所有有快照的机厅），每机厅独立发送；调用点 `publish_snapshot` L9520 和 `run_management_checks` L24214。

### 6. 玩家资料分机厅使用统计（阶段 2 可实施部分）

- 阶段 1 已建表 `player_venue_usage`（profile_scope_id, profile_id, venue_id, usage_count, last_used_at, recent_usage_at, updated_at）和 `player_venue_visit`（append-only 去重到访）。
- `publish_snapshot`/`upsert_player_profiles`（L9619，调用点 L9187）在写入 `player_profile` 总用时，同步 upsert 当前机厅的 `player_venue_usage` 行（机厅级 usage_count/last_used_at/recent_usage_at 按字段合并，不覆盖其他机厅）；`player_profile` 总量字段保留（旧终端/旧接口兼容）。
- 到访记录只在有可靠事件（如终端上报的登记/使用）时追加；不能从 usage 推导伪造历史；迁移旧数据不产生 visit（阶段 1 已如此）。
- 读取接口（阶段 2 可先做后端）：`GET /api/queue-management/profiles/<profile_id>/venue-usage`（管理端"机厅使用情况/常去机厅/最近到访"数据），或先扩展玩家资料读取接口；隐私按 `visited_venues_public` 复用。常去机厅是计算结果（按机厅 usage_count / 最近到访聚合），不是存储字段。
- 具体字段名/响应结构在阶段 2 实现时按 docs/copywriting-guide.md 术语（机厅使用记录、到访记录、常去机厅）确定；注意不要称 usage_count 为实际到访次数。

### 7. 测试与提交

- 新增 `test_app.py` 多机厅测试：实例信息/机厅创建（默认/复制设置、不复制历史数据/终端/队列/日志/使用记录）、列表/详情/编辑、停用（有队列/终端在线时拒绝）与启用、公开入口按机厅编号定位（两机厅不同快照、日志、版本）、`?venue=` 缺失时多机厅行为、终端安装未注册选机厅/已注册不可切换、两台终端分属两机厅命令互不可见/接管不串厅、每机厅权威终端、离线通知按机厅、玩家资料 usage 分机厅写入、既有 545 项回归。
- 测试命令：`cd /Users/tsuba_abcccc/Developer/maimai-q/cloud-server && .venv/bin/python -m unittest test_app test_test_sync test_webpush`。
- 完成后提交到 `feature/multi-venue`（含未提交的 stage1 handoff），写 `docs/handoff/2026-12-29-multi-venue-stage3.md`，停止，不进入阶段 3（管理端/网页端/移动端/终端客户端改造）。

## 已定位的代码清单（行号基于当前 `b969e39`）

### `read_active_venue` / 默认机厅语义

- 定义：`read_default_venue` L10214，`read_active_venue` L10231（第 1 步改这里）。
- 45 处默认机厅快照子查询按函数分布（行号→函数）：
  - L1649 `read_or_change_test_session`；L4679 `create_player_binding_session`；L5042 `check_in_after_binding`；L5223 `create_player_profile_creation_session`；L5370 `complete_player_profile_creation_session`；L6028 `update_current_player_account_profile`；L6396 `read_player_queue`；L6731/L6768 `read_player_status`；L8583 `push_reminders`；L10452 `is_official_terminal`；L10744 `active_profile_scope_id`；L10786 `read_queue_versions`；L11111 `read_versions`；L11405 `read_queue_logs`；L11525 `read_queue_log`；L11572 `read_bot_players`；L11744 `read_bot_events`；L11975 `read_synced_profiles`；L12145 `read_online_profile`；L12631 `create_management_terminal_queue_action`；L13001 `create_management_queue_reorder_command`；L13188 `create_management_terminal_policy_command`；L13436 `create_management_terminal_settings_command`；L13638 `create_management_registration_availability_command`；L13797 `create_management_machine_status_command`；L13861/L14079 `read_management_overview`；L14329 `create_management_queue_command`；L14768 `create_queue_operation_command`；L15590 `create_mobile_registration_session`；L15967 `open_on_site_code_once`；L16334 `validate_open_mobile_session`；L16863 `submit_mobile_registration_session`；L17698 `create_profile_update_command`；L17964 `create_management_profile_delete_command`；L18132 `create_management_registration_command`；L18351 `read_terminal_commands`；L18590 `complete_terminal_command`；L19560 `authorize_bot_link`；L22642 `list_management_commands`；L22735 `cancel_management_command`；L23926 `take_command_failures`；L24290 `create_simple_management_command`；L25522 `create_player_queue_action`。
- 5 处 `JOIN ... WHERE is_default = 1`：L4461 `current_player_account_session`、L4815 `read_player_binding_row`、L5126 `find_player_profile_creation_session`、L5627 `current_player_account_session_for_id`、L5771 `login_player_account`。L7623 `serialize_profile_memory` 的 venue 查询同理。
- 迁移/初始化内的 is_default 子查询不修改：L1925、L1948/1951、L2064、L2127、L3002、L3045、L3131、L3258。
- 直接调用 `read_active_venue` 的位置（约 25 处）：L4675、L8804、L10265、L10283、L10421、L10594、L10611、L10753、L13867、L19523、L22474、L23151、L23326、L23361、L23577、L23637、L24807、L24881、L24935、L25000。

### 终端命令

- `insert_terminal_command` L22317（无 venue_id 列写入）。13 个调用点：L12826、L13088、L13241、L13518、L13688、L13840、L14436、L14991、L17836、L18043、L18225、L24313、L25715。两处直接 INSERT：L16265 `create_on_site_check_in_command`、L17232 `submit_mobile_registration_session`。
- `publish_snapshot` 内 UPDATE：L9043、L9069、L9197、L9231、L9463（全局无过滤）、L9488（全局无过滤）。
- 其他 UPDATE：L18390 `read_terminal_commands`、L18627 `complete_terminal_command`、L18692/L18709 `expire_pending_commands`、L22710 `cancel_management_command`、L23922 `take_command_failures`（仅标记 failure_notified_at，无需 venue）、L24726 `create_management_rollback_command`、L25108 `reject_unavailable_player_queue_actions`。
- `pending_command_count` L22683、`pending_command_of_type` L24338（调用 L24388/L24416/L24435/L24739/L24772）。

### 其他相关函数

- `authorize_terminal` L19472、`authorize_terminal_venue` L19493、`authorize_bot` L19534、`authorize_bot_link` L19554、`authorize_management` L19569。
- `read_or_update_venue_settings` L10249、`read_synced_settings` L10325、`read_or_update_synced_settings` L10377、`is_official_terminal` L10449、`serialize_venue` L10510、`upsert_registered_terminal` L10519、`read_or_update_terminal_installation` L10561。
- `read_snapshot` L10751、`read_queue_versions` L10783、`read_versions` L11102、`read_queue_logs` L11347、`read_queue_log` L11512。
- `read_management_overview` L13855、`CommandListContext` L22449、`list_management_commands` L22624、`cancel_management_command` L22694。
- `note_terminal_contact` L23137、`record_terminal_contact` L23196、`check_terminal_connection` L23257、`refresh_terminal_connection` L23287、`take_terminal_offline_notices` L23308、`take_terminal_offline_notices_for_period` L23330、`terminal_recovery_deliveries` L23410、`serialize_terminal_status` L23570、`terminal_reports_management_additions` L23629。
- `run_management_checks` L24196、`create_simple_management_command` L24254、`pending_command_of_type` L24338。
- `venue_business_hours_schedule` L24800、`read_player_queue_action_settings` L24876、`serialize_player_queue_action_settings` L24930、`read_or_update_player_queue_action_settings` L24973、`update_player_queue_action_block` L25030 附近。
- 公开与玩家快照读：`read_snapshot` L10751、`read_queue_logs` L11347、`read_versions` L11102、`read_online_profile` L12131、`read_player_queue` L6386、`read_player_status` L6639、`create_player_binding_session` L4644、`create_player_profile_creation_session` L5162、`complete_player_profile_creation_session` L5322、`update_current_player_account_profile` L5872、`create_player_queue_action` L25443。
- 终端状态 `record_terminal_status`（在 `initialize_database` 之后定义，目前按 `venue_id` 参数写入）与 `is_terminal_request`/`is_management_request` L3290 路由注册区（before_request / CORS headers 已含 `X-Queue-Venue-ID`）。
- 现有测试关键兼容点：见上文"关键约束"与各测试名（`test_terminal_installation_*` L145-220、`test_schema_eight_*` L2926/L2977、`test_a_replaced_terminal_gets_the_settings_of_the_venue_back` L310、`test_previous_terminal_cannot_correct_timeout_after_takeover` 约 L8147、`test_identifiers_that_are_not_strings_are_rejected_as_invalid` L6520、`test_legacy_snapshot_is_assigned_to_the_active_venue` L3063、`test_migrates_a_single_venue_database_to_multi_venue` L3675、`test_nginx_example_proxies_all_api_routes_before_the_site_fallback` L142）。

## 尚未决定/需要实施时确认的小点

1. 创建机厅时 `venue.profile_scope_id` 的取值：同一实例所有机厅共享 `PROFILE_SCOPE_ID`（配置值），`initialize_database` L1934 附近需确认写入值。
2. DISABLED 机厅在公开入口/终端上传时的具体响应码与文案（建议 409 `VENUE_DISABLED`，中文文案按 `docs/copywriting-guide.md`）。
3. 唯一 ACTIVE 机厅/默认机厅是否可停用（建议默认机厅可停用并回退到第一个 ACTIVE 机厅，或在只剩 1 个机厅时拒绝并给原因；实施时二选一并写入文档）。
4. 终端改归属的管理端 API 形态（解绑 + 重新授权注册 vs 直接绑定新机厅）；推荐前者，保证原机厅队列/命令/状态不转移。
5. `PUBLIC_SITE_URL` 配置实际键名以 `create_app` 配置区为准（阶段 1 交接中提到 `PUBLIC_SITE_URL` 与 `configured_public_site_url`；实施前 grep `PUBLIC_SITE_URL` 确认）。
