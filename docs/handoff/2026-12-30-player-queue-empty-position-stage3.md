# 空游玩位置操作与管理端切换阶段交接

日期：2026-12-30

## 阶段范围

本阶段收尾交接文档中两项待办。

1. 网页端在游玩位置为空时，允许玩家使用移动设备操作队列，让下一组登记进入游玩位置。
2. 修复网页管理端切换机厅后浏览器返回仍可能回到旧页面，以及旧页面状态造成的卡顿问题。

本阶段没有修改现场终端和 Android 移动端的排队规则。现有移动端已经实现空游玩位置的入口和 `ENTER_PLAYING_POSITION` 请求，本阶段核对其逻辑后保持不变。

## 网页端设计与实现

### 入口

- 当机台的游玩位置为空、存在可以进入的下一组登记、账户权限列表包含 `ENTER_PLAYING_POSITION` 时，机台标题右侧显示带 `enter-playing` 图标的“进入游玩位置”。
- 网页端沿用移动端和终端现有的操作名，不增加新的解释性入口。
- 终端离线、管理员停用移动设备操作、需要现场确认或机台停止使用时，入口保留现有的灰色状态和既有原因。需要现场确认时仍进入既有扫码流程。
- 游玩位置有人时继续显示原来的“结束本轮”，两种操作不会同时出现。

### 确认页

新增 `enterPlaying` 操作步骤，确认页使用以下文案。

- 标题：`进入游玩位置`
- 变化标题：`确认后的变化`
- 队列变化：`现场队列已经更新，请刷新后重试。`
- 确认按钮：`确认`
- 取消按钮：`取消`
- 操作完成标题：`登记已进入游玩位置`
- 操作者说明继续使用已有句式：`操作日志和受影响的玩家收到的通知会写明由“操作者”操作。`

确认页只列出下一组登记进入对应的游玩位置。网页端不把终端内部的执行过程写入玩家界面。

### 请求与状态校验

- `ENTER_PLAYING_POSITION` 加入网页端的机台操作集合。
- 这项请求的 `registration_ids` 固定为空，由服务端和终端根据当前队列计算下一组登记。
- 打开确认页时保存游玩位置和下一组登记的 ID。确认前如果游玩位置或下一组发生变化，网页端拒绝发送并显示既有队列变化提示。
- 服务端已经具备该动作的校验和执行能力，网页端只补齐入口和请求路径。

### 代码文件

- [`public-site/src/queue/playerQueueActions.js`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/queue/playerQueueActions.js)
  - 增加 `ENTER_PLAYING_POSITION` 常量。
  - 增加 `enterPlayingButton`。
  - 将该动作纳入空登记的机台请求。
  - 增加成功标题“登记已进入游玩位置”。
- [`public-site/src/queue/QueueStatusPanel.vue`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/queue/QueueStatusPanel.vue)
  - 机台标题根据空游玩位置显示进入入口。
  - 允许空登记的确认请求，并使用现有队列快照校验。
- [`public-site/src/queue/QueueMachineCard.vue`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/queue/QueueMachineCard.vue)
  - 机台标题按钮根据操作显示对应图标和名称。
- [`public-site/src/queue/PlayerQueueActionDialog.vue`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/queue/PlayerQueueActionDialog.vue)
  - 增加空游玩位置的确认页。
- [`public-site/src/queue/operationDialogs.js`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/queue/operationDialogs.js)
  - 增加下一组登记进入游玩位置的变化行。
- [`public-site/scripts/player-queue-actions.test.mjs`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/scripts/player-queue-actions.test.mjs)
  - 增加入口、确认变化和空 `registration_ids` 的回归测试。
- [`public-site/scripts/export-player-queue-action-fixtures.mjs`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/scripts/export-player-queue-action-fixtures.mjs)
  - 补充成功标题的固定测试样例。

## 管理端切换机厅修复

管理端在切换机厅时会清除当前机厅的队列、操作、页面和弹窗。原实现依赖页面状态监听器在下一轮渲染后再调用浏览器返回，这段时间可能让旧页面继续参与渲染，也可能保留旧的覆盖层历史记录。再次点击浏览器返回时，页面会回到已经切换前的页面，表现为卡顿或停在旧页面。

现在 `switchData` 在清除页面层前同步回收当前的浏览器覆盖层记录。与这次回收对应的 `popstate` 会被忽略，页面状态和浏览器历史保持一致。该处理也覆盖管理端从正式数据切换到测试数据和返回正式数据的路径。

代码文件：

- [`public-site/src/manage/store.js`](/Users/tsuba_abcccc/Developer/maimai-q/public-site/src/manage/store.js)
  - 新增 `closeOverlayForDataSwitch`。
  - 在 `switchData` 中同步关闭页面层的历史记录。

本修复没有新增管理员可见文案，原有“请等待当前操作提交完成，或返回正式数据后再切换机厅。”等提示保持不变。

## 验证结果

已完成：

- `node --test public-site/scripts/player-queue-actions.test.mjs`，10 项通过。
- `node --test public-site/scripts/*.test.mjs`，41 项通过。
- `npm --prefix public-site run build`，网页端生产构建成功。
- `uv run --project . python -m unittest test_app.QueueStatusApiTest.test_terminal_profile_sync_exposes_public_venues_from_recent_thirty_days`，通过。
- `uv run --project . python -m unittest test_app.QueueStatusApiTest.test_a_player_starts_the_next_round_and_a_no_show_can_leave_the_position_empty`，通过。
- `bash android/gradlew :player-client:test --tests '*PlayerQueueActionFixTest*'`，通过。
- `git diff --check`，通过。

由于当前环境没有对登录后的管理端进行浏览器真机操作，本阶段没有做真实浏览器的点击和历史返回验收。路由修复已经通过构建和静态状态路径核对，发布前仍建议在管理端切换两个实际机厅后分别点一次页面返回。

## 本阶段提交

提交前工作区应只包含本阶段列出的网页端代码、测试和本交接文档。

## 后续待办

- 多机厅场景下各端可能存在的卡顿和交互问题。需要按现场终端、Android 移动端、玩家网页端、管理网页端分别复现，重点检查切换机厅后的数据请求取消、缓存页面释放、焦点和返回路径。
- 玩家网页端和移动端在游玩位置为空时的入口还可以在真机环境检查视觉状态和辅助功能焦点，但排队请求和服务端动作已完成。
- 涉及玩家可见文案的新设计继续先整理整组用语，再与现有文案规范一起复核。
