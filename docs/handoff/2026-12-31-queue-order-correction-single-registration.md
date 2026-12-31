# 等待顺序入口阶段交接

本阶段完成等待登记只有一份时的情形控件调整，日期为 2026-12-31。本阶段接在停止使用机台入口对齐之后，未开始管理端接管设置和“管理权限”页面的审查。

## 已确认的交互设计

- 等待登记详情继续显示“屏幕记录与现场不一致时”。
- 等待中只有一份登记时，隐藏“调整等待顺序”按钮，并在情形控件中直接显示“等待中的登记少于 2 份，不需要调整顺序。”。
- 第一等待位置同时可以“补入至游玩位置”时，保留补入按钮。等待中只有一份登记时，移除第二行调整顺序说明和第二个按钮，不把补入操作变成不可用状态。
- 固定组合按两份登记计数。即使当前只有一个固定组合，登记详情仍保留调整等待顺序入口和调整说明。固定组合的顺序在解除固定组合后仍然有意义，因此不能把固定组合当成一份登记处理。
- 尚未现场签到的线上登记继续不显示这个情形控件。
- 玩家网页端和移动端没有远程调整等待顺序操作。只有一份等待登记时，玩家看到的现场终端操作说明改为“不需要调整顺序”的已有说明。补入至游玩位置仍然保留，只有在等待登记至少两份时才追加“或者在现场终端上调整这份登记在等待顺序中的先后。”。
- 机台停止使用时继续显示原有停止使用说明。停止状态优先于等待顺序数量，未改动“当前机台已停止使用，恢复正常使用前只能移除登记。”等既有文案。

## 修改范围

- `public-site/src/manage/queue/registration/RegistrationMenu.vue`
  - 管理网页端登记详情按原始等待登记数量决定是否渲染调整按钮。
  - 一份登记时使用无按钮的现状说明。

- `android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueSheets.kt`
  - 管理 Android 登记详情同步网页端逻辑。

- `android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt`
  - 现场终端登记详情接收当前机台的等待登记数量。
  - 一份登记时保留情形控件，隐藏调整按钮和第二行说明。

- `public-site/src/queue/playerQueueActions.js`
- `android/player-client/src/main/kotlin/com/abcccc/maimaiqueue/player/PlayerQueueActions.kt`
  - 玩家网页端和移动端共享同一数量判定。
  - 只有一份登记时，现场终端调整说明改为无须调整的说明。
  - 固定组合按登记数量计算，保持两份登记的调整入口。

- `public-site/scripts/player-queue-actions.test.mjs`
- `android/player-client/src/test/kotlin/com/abcccc/maimaiqueue/player/PlayerQueueActionFixTest.kt`
- `android/player-client/src/test/resources/player-queue-action-fixtures.json`
  - 增加一份登记和固定组合的覆盖，并刷新网页端与移动端对照数据。

## 验证结果

- `public-site` 的 42 项脚本测试通过。
- `public-site` 的 `pnpm build` 通过。
- `node scripts/export-player-queue-action-fixtures.mjs --check` 通过，共 9434 条对照取值。
- Android 玩家端 `:player-client:test` 通过，包含玩家操作规则和网页端对照测试。
- Android 现场终端和管理端通过
  - `:app:testLocalDebugUnitTest`
  - `:app:testManagementDebugUnitTest`
- `git diff --check` 通过。
- 本阶段没有推送、发布或部署。

## 保留的后续事项

- 网页管理端无按钮情形没有显示为灰色标题，按此前决定暂缓。
- 网页管理端从登记详情进入整页调整时的焦点恢复，按此前决定暂缓。
- 管理端接管设置的完整权限审查和重做仍排在最后。“管理权限”页面的可用功能设计也未开始。
- 管理端整页调整页面现有的固定组合分组方式没有在本阶段重做。当前阶段只修正登记详情入口按原始登记数量判断，避免把固定组合误判为一份登记。

## 提交

本阶段代码、测试和交接文档应作为一个提交。没有生产环境变更。
