# 多机厅交互审查阶段 9 交接报告

2026-12-30 · `main` · 基线 `c9c40c6`

## 本阶段范围

本阶段复核 Android 玩家端、Android 管理端和现场终端在多机厅切换时的页面状态、轮询和迟到响应。重点是确认是否还有可以直接修复的卡顿或交互错误，同时补齐上一阶段玩家队列操作文案变更留下的跨端测试夹具。

## 审查结论

### Android 玩家端

- `AppState.useVenue()` 会为目标机厅建立新的 `VenueRepository`，并清除上一机厅的页面级和扫码级状态。
- `MainActivity` 用仓库实例作为 Compose key。切厅后旧队列页面被销毁，新机厅重新开始轮询。
- 地址目录读取使用请求序号和当前页面判断，旧地址的迟到结果不会覆盖当前选择。
- 账号和机厅资料按已确认规则处理。账户属于实例，队列、日志和机厅操作属于机厅。
- 正在执行的操作仍保留原机厅 API 和仓库引用，直到原操作完成。这是为了防止切厅后把旧操作的回执发到新机厅，不能为了减少请求而取消。

没有发现新的 Android 玩家端串厅或页面卡顿缺陷，因此没有扩大改动。

### Android 管理端

- 目录读取、队列刷新和操作跟踪均使用 `dataGeneration` 或请求序号，切厅后旧结果不会更新当前状态。
- 切厅会清空页面、队列、待处理操作、设置草稿和测试数据状态。
- 管理端 API 请求使用目标机厅 UUID，旧机厅响应会被拒绝或丢弃。

管理端的网络连接使用阻塞式 `HttpURLConnection`。当前代码没有证据表明它会把旧机厅数据写入新页面。把所有请求改为可取消连接会影响操作回执跟踪和跨页面继续等待，因此本阶段不做这一高风险扩大改动。网页管理端的旧请求回收已在上一阶段 `c9c40c6` 完成。

### 现场终端

现场终端当前固定绑定一个机厅，切换机厅必须先解绑再重新注册。没有多机厅页面切换产生的旧队列轮询问题，本阶段不改终端代码。

## 夹具同步修复

上一阶段网页端为 `playerQueueActions.js` 增加了空游玩位置进入本轮的 `ENTER_PLAYING_POSITION` 操作，但 Android 玩家客户端的跨端一致性夹具仍记录旧模块摘要。完整 Android 回归因此先失败在 `PlayerQueueActionParityTest.theFixturesBelongToTheWebsitesCurrentModule`，不是功能取值不一致。

按项目脚本重新生成：

```bash
cd public-site
node scripts/export-player-queue-action-fixtures.mjs
```

更新文件：

- `android/player-client/src/test/resources/player-queue-action-fixtures.json`
- 新增 `ENTER_PLAYING_POSITION` 的两个成功标题取值。
- 更新 `playerQueueActions.js` 的 SHA-256 摘要。

没有手工改动夹具内容。

## 验证

```bash
cd android
bash gradlew --offline --console=plain :player-client:test :player-app:testDebugUnitTest
```

结果：

- Android 玩家共享模块测试通过。
- Android 玩家应用 `:player-app:testDebugUnitTest` 通过。
- 先前的夹具摘要失败已消失。
- Gradle 仍有项目已有的 compile SDK 37.2 兼容性提示，本阶段没有处理。

## 文案范围

本阶段没有新增界面文案。夹具中的“登记已进入游玩位置”来自上一阶段已确认的网页操作成功标题，只同步已有内容，未引入新的玩家可见句子。

## 后续边界

仍需真实设备或浏览器复核的内容包括 Android 双厅快速切换、弱网下的页面销毁、系统返回手势、现场终端重新注册和管理网页长时间切厅。当前本地代码审查没有足够证据修改 Android 的请求取消策略或现场终端固定机厅模型。
