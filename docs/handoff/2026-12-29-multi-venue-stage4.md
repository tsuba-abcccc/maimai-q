# 多机厅阶段 3 验收与阶段 4 交接

2026-12-29 · `feature/multi-venue` · 阶段 2 提交 `40b2574`

阶段 3 已在本地接入安卓管理端与网页管理端。尚未发布、部署或启用线上第二家机厅。页面流程见[管理端方案](../plans/multi-venue-management-2026-12.md)，原有接口和数据库迁移方式见[阶段 2 交接](2026-12-29-multi-venue-stage3.md)。

## 阶段 3 的变化

- 安卓主要入口在 `ManagementShell.kt`、`ManagementVenues.kt`、`ManagementState.kt` 和 `ManagementApi.kt`。网页对应 `public-site/src/manage/App.vue`、`VenuePage.vue`、`store.js` 和 `api.js`。机厅切换与管理详情分开。只启用一家仍传机厅 UUID，测试视图保留测试会话头。
- `cloud-server/app.py` 沿用数据库版本 10。下表路径以 `/api/queue-management` 开头，令牌和网页会话权限仍覆盖整个实例。

| 接口 | 阶段 3 约定 |
| --- | --- |
| GET `/venues` | 同时返回 `instance` 和 `venues`。列表含 `last_snapshot_at`、`last_contact_at`、`terminal_online` 和 `snapshot_online` |
| POST `/venues` | 创建即停用。`request_id` 用于相同参数重试。可带 `initial_settings=copy_from` 及 `copy_from` 来源 UUID。启用另调 POST `/venues/<id>/enable` |
| GET `/venues/<id>` | 增加 `disable_blockers`、终端的 `owns_queue` 和 `released_terminals`。待注册记录仅展示设备编号和过期时间 |
| DELETE `/venues/<id>/terminals/<terminal_id>` | 仅解除现有绑定。返回字符串 `registration_token` 和毫秒时间戳 `expires_at` |
| POST `/venues/<id>/terminals/<terminal_id>/reissue` | 只补发尚未重新注册的设备。旧凭证立即失效。已绑定时返回 409 `TERMINAL_NOT_RELEASED` |
| GET `/overview`、GET `/logs` | 首次同步前返回 404 `TERMINAL_NOT_READY`，管理端仍可维护机厅 |
| GET `/profiles/<id>/venue-usage` | 沿用阶段 2 数据，管理端从资料详情按需加载 |

- 管理端通知携带 `venue_id` 和测试标记。PWA 按厅区分通知，点击后另开目标页，不更改已打开的管理页。
- 服务端按最后一份已接受快照保护共享资料，跨厅排队仍有默认 90 秒的超时规则。登记命令或快照可撤销已领取的删除。终端通过 `QueueCloudSync.kt` 识别服务端拒绝的删除，在 `QueueTerminalUi.kt` 提前重新拉取并沿用资料合并和落盘流程。超时或重复的删除回执不得覆盖后续登记和修改。
- 已绑定终端保留原改名权限。机厅名称按保存先后生效。首版不强制停用，不提供直接迁移终端的操作。损坏设备遗留登记的清理途径仍待设计。

## 本地验证

| 检查 | 结果 |
| --- | --- |
| 服务端 `.venv/bin/python -m unittest test_app test_test_sync test_webpush` | 573 项通过，含 28 项多机厅专项。覆盖旧快照删除保护、已领取及未领取删除、新登记、版本更新、超时与重复回执、补发后重新注册 |
| 安卓 `bash gradlew --offline -PENABLE_TERMINAL_BUILD=true :app:testManagementDebugUnitTest :app:testTerminalDebugUnitTest :app:assembleManagementDebug` | 两个构建变体各 882 项通过，包含共用测试。管理端 Debug 包构建成功 |
| 网页 `node --test scripts/*.test.mjs` 和 `pnpm build` | 33 项通过，构建成功。含机厅选择、同名机厅标识和通知路由 |
| 安卓 12 临时模拟器 | 临时调试副本只为回环地址开放本地 HTTP，使用独立测试库。验证选厅、切换、编辑另一厅、复制设置创建、手动启用、未同步资料库和跨厅使用次数 |
| Chromium 与本机 Flask 临时库 | 使用网页会话和 CSRF 验证窄屏、宽屏、双标签页、延迟响应、刷新恢复、跨厅编辑、创建、启用、禁止停用、解绑、补发、全部停用及重新启用 |

模拟器只用于管理端。已用服务端测试验证原资料仍可下载，用安卓单元测试验证原 ID 能重新写入。尚未在两台真实现场终端上复现删除与登记并发，也未通过真实推送服务验收通知。现场终端与玩家端具备多机厅能力之前，不在正式环境启用第二家。由于旧管理端可能无法为多机厅请求传参，创建第二家之前就要先升级管理端。

## 阶段 4 优先级

1. **终端注册与归属。** 现有安装接口 `GET /api/queue-terminal/installation` 已提供实例、机厅列表和 `registration_token_required`。接入选厅、单厅兼容、停用提示和解绑后重新注册。凭证保留前导零，POST 同一路径时提交 `venue_id` 和需要的 `registration_token`。核对本机未上传队列和历史的隔离，不能把原机厅内容上传到新厅。设备仍使用原同步令牌。
2. **玩家资料字段级 LWW。** 本次未实现。`upsert_player_profiles` 目前主要依赖整份资料版本，旧协议使用整份更新时间。终端需要在编辑时保留实际改动的字段以及可比较的更新信息，服务端和终端都要避免用旧快照的未编辑字段覆盖新值。使用计数、账户权限和删除标记沿用各自规则。先写双厅离线修改不同字段、同字段冲突、乱序重试、重启和旧协议混用的测试，再定具体协议与迁移。
3. **终端出码。** 现场码、登记、创建账户、绑定账户和操作确认链接带 `venue=<公开编号>`。继续校验签发机厅，保留原会话和机台。兼顾 `OnSiteCodes.kt` 本地生成及服务端生成的链接。
4. **阶段 5 玩家端接续。** 安卓移动端沿用「当前机厅」，玩家网页端在主标题处切换。两端扫码识别机厅，遇到同一服务端的另一厅时先提示并征得确认，再切换并继续原流程。取消留在原厅，跨服务端保持原行为。管理员只用列表切换。
