# 多机厅整合回归阶段 10 交接报告

2026-12-30 · `main` · 基线 `680b329`

## 阶段结论

本阶段对前面多机厅交互修正、玩家网页空游玩位置操作、管理网页请求回收和 Android 跨端夹具同步做整合回归。所有本地自动化测试通过，没有发现由这些改动引起的服务端、网页或 Android 端逻辑回归。

## 本次验证结果

### 服务端

```bash
cd cloud-server
.venv/bin/python -B -m unittest test_app test_test_sync test_webpush
```

- 587 项测试通过。
- 测试日志仍有既有的发布检查超时警告，未造成测试失败。

### 玩家网页

```bash
cd public-site
node --test scripts/*.test.mjs
npm run build
```

- 41 项 Node 测试通过。
- Vite 生产构建通过。
- 构建内容包含玩家网页、队列状态页和管理网页。

### Android 玩家端

```bash
cd android
bash gradlew --offline --console=plain :player-client:test :player-app:testDebugUnitTest
```

- 玩家共享模块测试通过。
- 玩家应用单元测试通过。
- 之前发现的跨端夹具摘要过期已同步修复。

### Android 现场终端和管理端

```bash
cd android
bash gradlew --offline --console=plain \
  -PENABLE_TERMINAL_BUILD=true -PENABLE_MANAGEMENT_BUILD=true \
  :app:testTerminalDebugUnitTest :app:testManagementDebugUnitTest
```

- 现场终端单元测试通过。
- Android 管理端单元测试通过。
- 构建输出包含项目已有的 compile SDK 37.2 兼容性提示，以及两条既有 Kotlin 条件警告。本阶段没有处理这些无关警告。

## 已纳入的功能改动

- 玩家网页在机台游玩位置为空、下一组登记可进入且操作可用时，显示“进入游玩位置”入口，提交后使用“登记已进入游玩位置”。
- 玩家网页切换机厅时中止旧目录请求并清除旧机厅目录提示。
- 管理网页切换机厅或测试数据时，中止旧数据上下文的请求，保留登录请求，并将上下文中止归类为既有的 `CONTEXT_CHANGED`。
- Android 玩家端跨端操作夹具包含 `ENTER_PLAYING_POSITION`，网页和 Android 的操作成功标题保持一致。

## 文案范围

本阶段没有新增未确认的玩家可见文案。已有的“进入游玩位置”和“登记已进入游玩位置”来自前一阶段的成熟操作文案组，未增加实现说明或内部术语。

## 未做的事情

- 没有访问生产主机、部署服务端、更新发布页或推送新版本标签。
- 没有把本地自动化结果写成真机验收。真实 Android 双厅切换、现场终端重注册、浏览器管理端慢网络和返回手势仍需实际设备或已登录浏览器核验。
- Android 手输地址的路径前缀支持和现场终端“机厅 ID　编号”全角空格排版仍按既有交接报告保留。

## 接手建议

若继续做发布前收尾，下一步是用现有测试环境做一轮真实交互观察，重点记录浏览器管理端快速切厅后的 history、页面销毁和网络请求。若观察结果正常，代码层面没有新的多机厅交互修正项，随后可按既有发布流程决定是否制作候选版本。生产部署仍需维护者单独授权。
