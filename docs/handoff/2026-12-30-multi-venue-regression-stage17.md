# maimai Q 多机厅切换回归验证交接

日期：2026-12-30

## 本阶段完成内容

本阶段没有新增产品行为，集中验证最近几个多机厅切换收尾提交在服务端、网页和 Android 工程中的回归状态。验证覆盖了玩家网页的空游玩位置入口、目录与队列隔离、日志和账户请求取消、管理网页的旧请求取消与页面历史层保护，以及 Android 玩家库、现场终端和管理端的已有多机厅逻辑。

## 自动化结果

### 服务端

在 `cloud-server` 目录执行：

```text
.venv/bin/python -B -m unittest test_app test_test_sync test_webpush
```

结果：587 项通过。测试中保留了既有的项目最新版本查询超时警告，没有出现测试失败。

### 玩家网页与管理网页

在 `public-site` 目录执行：

```text
node --test scripts/*.test.mjs
npm run build
git diff --check
```

结果：

- 41 项网页自动化测试通过
- Vite 生产构建通过
- 差异格式检查通过

### Android

在 `android` 目录执行：

```text
bash gradlew --offline --console=plain \
  -PENABLE_TERMINAL_BUILD=true -PENABLE_MANAGEMENT_BUILD=true \
  :app:testTerminalDebugUnitTest \
  :app:testManagementDebugUnitTest \
  :player-client:test
```

结果：Android 现场终端单元测试、管理端单元测试和 `player-client` 测试均通过。Gradle 只报告既有的编译 SDK 和 Kotlin 警告，没有出现测试失败。

## 当前判断

最近的多机厅代码和文档提交在本地自动化范围内保持通过。没有发现需要为了跨端一致性再修改服务端协议、玩家文案或终端布局的问题。

本阶段没有访问生产服务器，没有推送，没有部署，也没有把本地测试当作真实浏览器、移动设备或现场终端验收。

## 仍需保留的边界

- Android 手输地址是否支持路径前缀，仍按未确定的协议待办保留。
- 终端机厅 ID 排版中的全角空格仍未调整。
- 真实浏览器返回手势、慢网络切厅和 Android 双机厅快速切换仍需要现场观察。
- 版本发布和生产部署仍需要单独授权。
