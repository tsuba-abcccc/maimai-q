# 阶段 1 交接：服务端多机厅数据模型与迁移

日期：2026-12-29。分支：`feature/multi-venue`（已合并最新 `main` `4788a7c`）。

## 已完成

- `cloud-server` 数据库 schema 版本从隐式 8 代升级到 `DATABASE_SCHEMA_VERSION = 9`，记录在 `schema_migrations`。
- 新增 `service_instance` 单行表（稳定 `instance_id`、服务端编号 `instance_code`、可空 `instance_name`），首次建库或升级时自动生成。
- `venue` 解除 `profile_scope_id UNIQUE`（SQLite 需重建表），新增 `city`、`description`、`status`（ACTIVE/DISABLED）、`is_default`、`sort_order`。升级时原机厅成为第一个机厅（`is_default = 1`），保留 `venue_id`、`venue_code`、`display_name`、`business_hours_json` 和时间戳。
- 按机厅隔离的队列相关表：
  - `queue_snapshot`：去掉 `CHECK (id = 1)`，改为 `AUTOINCREMENT` + `UNIQUE(venue_id)`，新增 `last_accessed_at`；旧行保留 `id = 1` 并回填默认机厅；`publish_snapshot` 改为按 `venue_id` upsert，读当前快照按 `venue_id`。
  - `terminal_status`、`player_queue_action_settings`：去掉单行 `CHECK`，改为按 `venue_id` 唯一；旧单行归默认机厅。
  - `terminal_command`、`terminal_connection`：新增 `venue_id` 并回填默认机厅；`terminal_connection` 读取兼容 `venue_id IS NULL` 的旧行/直接插入行。
- 新增 `player_venue_usage`（机厅使用统计）与 `player_venue_visit`（到访记录，追加式去重，不伪造历史）。升级时把 `player_profile` 的 `usage_count / last_used_at / recent_usage_at` 回填到原机厅的 `player_venue_usage`；`player_profile` 原有字段保持不动以兼容旧终端和旧读取路径。
- 迁移前自动备份 `<db>.pre-v9.bak`（非 `existing=True` 时，已存在则跳过；先写 `.tmp` 再原子替换）；迁移全部在 `BEGIN IMMEDIATE` 单事务内，失败回滚；重复执行安全。
- 现有单机厅语义的查询（`read_active_venue`、45 处 `queue_snapshot` 读取、玩家账户/绑定/资料会话的 venue JOIN、资料记忆机厅查询）在阶段 1 均解析到默认机厅，保持单机厅行为与现有 499+ 测试兼容。
- 新增迁移测试 `test_migrates_a_single_venue_database_to_multi_venue`（旧单机厅库升级后原机厅身份、快照、终端状态、设置、使用统计保留，可插入第二个机厅，重复迁移幂等，生成 `.pre-v9.bak`）。

## 测试

`cloud-server`：`.venv/bin/python -m unittest test_app test_test_sync test_webpush` → 545 项全部通过。

## 已知边界 / 阶段 2 接着做

- `read_active_venue` 目前恒取默认机厅；阶段 2 要改为按请求上下文解析机厅：管理端按目标机厅、终端按已注册机厅、公开访问按明确机厅入口，绝不信任客户端未校验的机厅 ID。
- 管理端仍按默认机厅工作；需要新增实例级机厅管理 API（列表、创建、详情、编辑、停用/启用）与 `PUBLIC_SITE_URL` 等访问地址配置展示。
- `terminal_command`、`terminal_connection`、离线通知、接管与命令取消目前按默认机厅；阶段 2 改为每机厅隔离（每机厅独立权威终端，接管逻辑加机厅过滤）。
- `serialize_venue` 目前只返回 `id/code/name/registered`；阶段 2 增加 city/status 等字段并按需保持兼容。
- 公开 API（`/api/queue-status` 等）尚未支持按机厅编号定位机厅；阶段 2 补充机厅入口参数并保持旧单机厅访问兼容。
- `copy_database_for_test` 已自动包含新表，test sync 复制测试通过；阶段 2 新增机厅相关表/接口时需同步评估 test sync 复制语义。

## 文件

- `cloud-server/app.py`：常量、`REQUIRED_DATABASE_COLUMNS`、`generate_instance_code`、`backup_database_before_migration`、`database_migration_is_needed`、`initialize_database`、`read_default_venue`、`read_active_venue`、终端状态/连接函数、玩家操作设置函数、`publish_snapshot`、`read_snapshot`、venue JOIN 查询。
- `cloud-server/test_app.py`：新增迁移测试。
