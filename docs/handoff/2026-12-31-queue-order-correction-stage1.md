# 等待顺序校正入口阶段 1 交接报告

日期：2026-12-31  
实现提交：`95b854d`  
方案文件：[queue-order-correction-entry-2026-12.md](../plans/queue-order-correction-entry-2026-12.md)  
上一基线：`9f9c43f`

## 接手入口

```bash
cd /Users/tsuba_abcccc/Developer/maimai-q
git status --short --branch
git log -6 --oneline
git show --stat 95b854d
```

本阶段已提交，当前没有未提交代码。没有推送、发布或部署，也没有访问生产服务器。

## 本阶段目标

在“屏幕记录与现场不一致时”增加等待顺序校正入口。

- 等待中的每份已现场签到登记详情都能进入“调整等待顺序”。
- 第一等待位置已有“补入至游玩位置”时，保留原按钮，后面增加另一条说明和“调整等待顺序”。
- 等待位置菜单在至少有两个真实等待位置时说明现有的标题拖动方式。
- 游玩位置继续只提供“撤回至等待顺序”。
- 尚未现场签到的线上登记继续不显示这个情形控件。

## 已确认的交互和文案

用户确认了以下范围。

- 现场终端、玩家网页端、玩家移动端、管理网页端、管理移动端都统一处理。
- 玩家网页端和玩家移动端没有调整等待顺序页面，也没有远程提交顺序调整的权限。两端保留灰色情形说明，不新增远程权限。
- 管理网页端和管理移动端可以操作登记，因此显示可点击的“调整等待顺序”，直接进入当前机台的已有页面。
- 玩家端在终端可以补入游玩位置时保留第二行说明“或者在现场终端上调整这份登记在等待顺序中的先后。”，不显示第二个远程按钮。
- 等待位置菜单的说明只在至少两个真实可调整的等待位置时出现。合并预览位置不计入。
- 待签到线上登记不显示新的情形控件。

当前采用的精确文案如下。

| 场景 | 文案 |
| --- | --- |
| 第一等待位置已有补入操作 | `将这份登记补入至游玩位置 A，与“某玩家”共同游玩。` |
| 第一等待位置的第二行 | `或者调整这份登记在等待顺序中的先后。` |
| 普通等待登记详情 | `调整这份登记在等待顺序中的先后。` |
| 等待位置菜单 | `拖动等待位置的标题，即可交换它们的先后。` |
| 玩家网页端和玩家移动端的普通灰色情形 | `只能在现场终端上调整这份登记在等待顺序中的先后。` |
| 玩家网页端和玩家移动端的等待位置灰色情形 | `只能在现场终端上拖动等待位置的标题，即可交换它们的先后。` |
| 玩家端补入操作的第二行 | `或者在现场终端上调整这份登记在等待顺序中的先后。` |

“先后”已统一用于逻辑顺序，避免使用“后”造成时间先后的误解。等待位置说明使用“它们”承接前面的复数位置。

## 实现内容

### 1. 共享灰色情形控件

`android/ui-common/src/main/java/com/abcccc/maimaiqueue/MenuParts.kt`

`MenuBandCell` 增加了 `additionalDescription` 和 `additionalButtons`。原有 `button`、`textAction` 和 `icon` 的调用方式保持兼容。

- 终端和管理端可以在主按钮后显示一行说明，再显示第二个普通按钮。
- 第二个“调整等待顺序”按钮使用蓝色标准按钮。
- 没有按钮的等待位置说明仍使用灰色标题。

网页管理端的 `public-site/src/manage/components/MenuBand.vue` 同步支持无按钮情形、补充说明和补充按钮。玩家网页端的 `OperationBand.vue` 支持无图标的灰色情形，避免为“调整等待顺序”临时绘制未经确认的图标。

### 2. 现场终端

`android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt`

- `RegistrationActions` 为所有非待签到的等待登记提供“调整等待顺序”。
- 第一等待位置同时显示“补入至游玩位置”和“调整等待顺序”。
- 点击“调整等待顺序”关闭登记详情，直接调用已有 `beginReorder(selection.machineId, true)`，不会再次选择机台。
- 等待位置菜单在真实等待位置数量至少为 2 时显示拖动说明。
- 具有既有“推进至此位置”操作的等待位置，将拖动说明放在该操作后面，避免重复使用同一个折叠标题。

### 3. 管理端

Android 管理端：

- `android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueueSheets.kt`
- `android/app/src/main/java/com/abcccc/maimaiqueue/ManagementQueuePositionSheet.kt`

管理端登记详情中的“调整等待顺序”关闭当前登记页并调用 `ManagementPage.Reorder(machine.id)`。等待位置菜单同步增加标题拖动说明。管理端保留管理员语气和“这份登记”等称呼。

网页管理端：

- `public-site/src/manage/queue/RegistrationSheet.vue`
- `public-site/src/manage/queue/registration/RegistrationMenu.vue`
- `public-site/src/manage/queue/position/PositionMenu.vue`

登记详情点击后关闭当前 sheet 并打开当前机台的 `reorder` 页面。网页管理端位置菜单同步处理至少两个真实等待位置和已有推进操作的附加说明。

### 4. 玩家网页端和玩家移动端

共享规则文件：

- `public-site/src/queue/playerQueueActions.js`
- `android/player-client/src/main/kotlin/com/abcccc/maimaiqueue/player/PlayerQueueActions.kt`

新增内部动作标识 `ADJUST_WAITING_ORDER`，只用于表达“现场终端可以做这件事”，不会生成远程命令。

- 玩家网页端和玩家移动端的普通等待登记显示灰色情形说明。
- 第一等待位置已有可用的补入操作时，保留补入按钮，并在其后显示终端调整说明。
- 玩家等待位置菜单的校正说明明确写出“只能在现场终端上拖动等待位置的标题”。
- 待签到线上登记仍然不返回校正情形。
- 玩家移动端的 `DetailSheets.kt` 已处理无按钮校正、附加说明以及没有专属图标的调整情形。

## 测试和构建

### 网页端

从 `public-site` 目录运行。

```bash
node --test scripts/*.test.mjs
node scripts/export-player-queue-action-fixtures.mjs --check
pnpm build
```

- Node 测试：42 项通过，0 失败。
- 玩家规则取值：9434 条对照数据为最新。
- Vite 生产构建通过。
- 新增用例覆盖第一等待位置的双路径、普通等待登记、等待位置灰色情形。

### Android

从 `android` 目录运行。

```bash
bash gradlew --offline --console=plain \
  -PENABLE_TERMINAL_BUILD=true -PENABLE_MANAGEMENT_BUILD=true \
  :app:testTerminalDebugUnitTest :app:testManagementDebugUnitTest :player-client:test

bash gradlew --offline --console=plain \
  :player-app:compileDebugKotlin :player-app:testDebugUnitTest
```

结果如下。

| 目标 | 结果 |
| --- | --- |
| 终端单元测试 | 902 项通过，1 项跳过。跳过项是需要临时多机厅服务的 `MultiVenueRehearsalTest`，不是本阶段功能失败 |
| 管理端单元测试 | 901 项通过，0 项失败 |
| 玩家客户端 | 146 项通过，0 项失败 |
| 玩家移动端 | 57 项通过，0 项失败。Debug Kotlin 编译通过 |

本阶段未执行实体终端、真机、系统相机或现场网络验收。

## 代码审查结论

- 位置菜单的拖动说明只在真实等待位置且数量至少为 2 时出现。
- 合并预览位置不会误显示可调整的等待顺序说明。
- 游玩位置没有被加入“调整等待顺序”。
- 待签到线上登记没有被加入新的情形控件。
- 管理端入口使用当前机台，不再次要求选择机台。
- 玩家端不发送新的远程调整命令，避免把现场终端专属能力误开放到网页或玩家移动端。
- 没有新增自绘操作图标。网页端遇到无图标的灰色情形时只显示标题和说明。

有一个取舍需要后续验收时留意。已有“推进至此位置”的等待位置同时符合新说明时，当前实现把拖动说明放在同一个情形控件的按钮之后，没有增加同名的第二个折叠项。这样避免两个同名标题争夺展开状态，也保留了原推进按钮。

## 后续建议

1. 在浏览器或管理端真机上点击第一等待位置登记，确认两条说明和两个按钮的垂直间距符合既有规范。
2. 在玩家网页端和玩家移动端分别打开普通等待登记、第一等待登记、等待位置菜单，核对灰色情形说明没有出现远程按钮。
3. 在管理端打开一台机台只有一个等待位置的菜单，确认没有显示标题拖动说明。再增加第二个真实等待位置复核显示。
4. 若视觉验收通过，再把本阶段作为下一个发布候选的一部分。当前没有生产发布或部署动作。
