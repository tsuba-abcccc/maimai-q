# 玩家机厅到访公开范围阶段交接

日期：2026-12-30

## 阶段结果

本阶段完成了“公开机厅到访情况”和现场终端玩家资料详情的完整链路。设置现在是三个互斥选项，服务端使用 `venue_visit_visibility` 作为规范字段，旧字段 `visited_venues_public` 继续保留用于旧版本终端兼容。

三个选项及其行为如下。

- “不公开”对应 `PRIVATE`，玩家资料详情不返回机厅使用记录。
- “仅公开常去的机厅”对应 `FREQUENT`，只统计滚动最近 30 天内的到访记录。按到访次数排序，再按最近到访时间排序。没有记录时显示“最近 30 天内没有记录”。
- “公开完整机厅使用情况”对应 `FULL`，返回所有有使用记录的机厅。按累计使用次数排序，再按最近到访时间排序。现场终端显示机厅名称、城市、简介、累计使用次数和“最近到访”。没有记录时显示“还没有机厅使用记录”。

玩家面向的现场终端、移动端和网页端使用“你”。管理端继续使用“这名玩家”。三档选项的标题已经统一为“不公开”“仅公开常去的机厅”“公开完整机厅使用情况”。

## 服务端实现

主要文件是 [`cloud-server/app.py`](/Users/tsuba_abcccc/Developer/maimai-q/cloud-server/app.py)。

- `player_profile.venue_visit_visibility` 已加入建表语句和数据库迁移，旧数据按照 `visited_venues_public = 1` 映射为 `FULL`，否则映射为 `PRIVATE`。
- 账户创建、账户绑定、玩家账户资料更新、管理端资料命令、终端回流和资料同步都接受规范字段。
- `visited_venues_public` 由规范字段派生。旧客户端发送旧布尔字段时，`true` 映射为 `FULL`，`false` 映射为 `PRIVATE`。
- `read_public_profile_venue_usage` 负责构造终端资料详情使用的 `public_venue_usage`。
- `FREQUENT` 使用 `player_venue_visit` 最近 30 天的记录，`FULL` 使用累计 `player_venue_usage.usage_count` 并以追加到访记录提供 `last_visit_at`。
- 服务器响应中的条目包含 `venue_id`、`name`、`city`、`description`、`usage_count` 和 `last_visit_at`。
- 管理端命令应用后，绑定账户的公开范围会写回服务端账户资料，避免下一次终端同步时回退。

协议说明已同步到 [`docs/cloud-queue-sync.md`](/Users/tsuba_abcccc/Developer/maimai-q/docs/cloud-queue-sync.md)。

## Android 终端和移动端

现场终端的模型和同步位于 [`android/app/src/main/java/com/abcccc/maimaiqueue/PlayerProfiles.kt`](/Users/tsuba_abcccc/Developer/maimai-q/android/app/src/main/java/com/abcccc/maimaiqueue/PlayerProfiles.kt) 与 [`android/app/src/main/java/com/abcccc/maimaiqueue/QueueCloudSync.kt`](/Users/tsuba_abcccc/Developer/maimai-q/android/app/src/main/java/com/abcccc/maimaiqueue/QueueCloudSync.kt)。

- 终端解析并保存 `venue_visit_visibility`，缺少新字段时由旧布尔字段回退。
- 玩家资料详情在 [`QueueTerminalUi.kt`](/Users/tsuba_abcccc/Developer/maimai-q/android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt) 按三个档位显示内容。
- 现场终端资料的字段时钟包含 `venue_visit_visibility`，避免跨端更新时被旧值覆盖。
- 本地玩家资料仓库保存新的公开范围和公开机厅列表。
- 移动端账户模型在 [`android/player-client/src/main/kotlin/com/abcccc/maimaiqueue/player/PlayerApi.kt`](/Users/tsuba_abcccc/Developer/maimai-q/android/player-client/src/main/kotlin/com/abcccc/maimaiqueue/player/PlayerApi.kt) 解析新字段。
- 移动端玩家资料的“隐私与权限”改为单选列表，并保留“允许现场终端编辑资料”和“允许现场终端操作登记”两个开关。
- 管理 Android 端的玩家详情页使用同一组三档选项，但说明中继续称呼“这名玩家”。

## 网页端

玩家账户页面位于 [`public-site/src/queue/PlayerAccountDialog.vue`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/queue/PlayerAccountDialog.vue)。隐私页面使用三个单选行和 `role="radiogroup"`，保存时提交 `venue_visit_visibility`。

管理网页端的资料解析和提交位于以下文件。

- [`public-site/src/manage/model.js`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/manage/model.js)
- [`public-site/src/manage/api.js`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/manage/api.js)
- [`public-site/src/manage/profiles/ProfilePage.vue`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/manage/profiles/ProfilePage.vue)
- [`public-site/src/manage/profiles/profilesTab.js`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/manage/profiles/profilesTab.js)

管理网页使用已有的 `ChoiceList` 组件。无编辑权限时三项均为禁用状态，仍保留当前选择。

## 验证结果

已完成以下验证。

- `uv run --project . python -m py_compile app.py`
- 服务端新增的最近 30 天、完整公开和不公开回归测试
- `uv run --project . python -m unittest test_app.QueueStatusApiTest.test_terminal_profile_sync_exposes_public_venues_from_recent_thirty_days`
- 服务端完整测试 `uv run --project . python -m unittest test_app`，542 项中有 542 项通过。运行期间出现了已有的 release check timeout 警告，不影响测试结果。
- `bash ./gradlew :app:compileLocalDebugKotlin :player-app:compileDebugKotlin`
- Android 管理端和终端相关单元测试
- `npm run build`，构建产物生成成功
- `git diff --check`

## 本阶段未处理的事项

下面两项仍按原计划保留，和本阶段的公开范围功能相互独立。

- 网页端在游玩位置为空时，不能使用移动设备操作队列进入游玩位置。需要把网页端、移动端和现场终端的进入游玩位置入口及空位置规则放在同一个功能阶段核对。
- 网页管理端切换机厅后，页面返回可能仍停留在上一个页面并出现卡顿。需要单独检查路由状态、缓存页面和切换后的数据重载。

本阶段没有部署，也没有修改生产配置。

## 后续建议

下一阶段可以先处理“空游玩位置时移动设备进入游玩位置”，因为它涉及终端、移动端和网页端的共同操作规则。完成后再单独排查管理网页切换机厅的返回状态。新增其他玩家资料展示位置前，需要重新核对公开范围、排序时间窗和面向玩家的文案。
