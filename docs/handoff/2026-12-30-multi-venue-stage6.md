# 多机厅阶段 6 交接报告

2026-12-30 · `feature/multi-venue` · 实现提交 `267a7a2` · 上一阶段 `f244a92`

## 接手先看

**本轮停在部署前的本地演练。下一步是带数据的隔离试装和真机联调。** 旧版升级与配套退回、两套安卓终端身份、管理命令、玩家资料合并、离线登记冲突和网页选厅均有可重复的验证。未访问生产主机、推送分支、打标签、发布安装包或启用线上第二厅。

用户希望按大阶段推进。本次要求模拟结束后先提交，再留详细交接，由其他模型继续。接手先核对工作区，后续提交可能已超过本报告。旧目录名 `maimai-queue-terminal` 与本轮实际工程路径不同。本轮没有改 iOS 工作树。

```bash
cd /Users/tsuba_abcccc/Developer/maimai-q
git rev-parse --show-toplevel
git status --short --branch
git log -6 --oneline
git show --stat 267a7a2
git log --oneline 267a7a2..HEAD
```

若目录、分支或提交不同，先定位包含 `267a7a2` 的工作树，保留他人的未提交改动。代码提交时本地工作区干净。本报告和使用说明随后单独提交。实际版本以代码、测试和设备结果为准。

| 基线 | 已落地的内容 | 继续查阅 |
| --- | --- | --- |
| 阶段 2、3，管理端 `9b45a9a` | 服务端按机厅隔离，安卓和网页管理端可切厅、管理、解绑、补发凭证，登记优先于删除 | [早期服务端契约](2026-12-29-multi-venue-stage3.md)、[管理端方案](../plans/multi-venue-management-2026-12.md) |
| 阶段 4，`4d67627`、`bb1a456`、`5575991`、`c91c422` | 终端选厅与重注册、本地数据隔离、协议 9 逐字段合并、五类二维码带机厅编号 | [阶段 4 交接](2026-12-29-multi-venue-stage4.md)、[同步协议](../cloud-queue-sync.md) |
| 阶段 5，`693ac6b`、`eac022e`、`f244a92` | 玩家网页与安卓选厅、同服登录共享、切厅后继续扫码、旧响应隔离、有效扫码链接回归 | [阶段 5 交接末尾的 5D-7、5E、5F](2026-12-29-multi-venue-stage5.md) |
| 阶段 6，`267a7a2` | 升级与退回演练、部署检查、多厅版本显示修复、安卓双终端 HTTP 联调 | [本地演练入口](../../deploy/rehearse_multi_venue.py)、[部署指南](../deploy.md) |

## 已确认的产品边界

这些决定已由维护者确认。除非出现新的真实冲突，直接按现有规则验证。

- **身份。** 同一实例共享玩家资料、账号和登录。队列、日志、使用记录、机台设置、命令和回执按机厅隔离。持久化选择要同时确认实例 `instance_id` 和机厅 UUID。网页链接和二维码用公开机厅编号 `venue=<code>`，请求头 `X-Queue-Venue-ID` 用 UUID。两个机厅的队列 UUID 即使相同也互不代替。
- **管理。** 管理端仅用列表切厅，不加扫码和总览。只有一个可用机厅时可直接进入，多厅优先回到上次选择，已保存目标失效时回列表。查看其他机厅详情不会改变当前操作机厅。新厅先停用，可用默认设置或复制已有设置，手动启用并首次同步后再微调。未同步时不展示资料库，不能借另一厅终端下命令。
- **兼容。** 创建第二家之前先升级管理端，即使新厅还停用，机厅级管理接口也可能已经需要目标。启用第二家之前核对终端、玩家端和旧链接。现场检查 `QUEUE_DEVICE_ID` 是否仍限单设备。`QUEUE_PRIMARY_DEVICE_ID` 的优先接管仅适用于默认机厅。
- **停用和换厅。** 可以停用最后一家，不提供强制停用。先清登记、同步、结束待处理命令和测试同步，再让终端离线。终端换厅须先解绑再用一次性凭证注册，不直接修改归属。凭证是 8 位、15 分钟、一次有效。旧设备损坏且最后快照有登记时，异常恢复流程仍待单独设计，不能用直接改库代替。
- **重复登记。** 可识别的同一玩家不允许同时在两个在线机厅登记。超过原厅的 `QUEUE_ONLINE_TIMEOUT_SECONDS` 后，其他机厅可登记。原厅恢复时有冲突就拒绝整份快照，现场清理再同步。已离线的旧登记仍保护共享资料。匿名临时登记没有可靠的共享身份。
- **资料删除和修改。** 新登记优先，即使删除已被领取也撤销尚未完成的删除。终端要读 HTTP 200 内的实际结果，收到拒绝后拉回原资料。阶段 4C 已实现字段级 LWW。昵称和偏好独立比较，协议 9 记录实际修改的字段及其时钟，旧协议不能拿旧整份快照冲掉已有时钟的字段。
- **扫码。** 玩家安卓和网页同一服务端跨厅时，标题保留问句“切换到这个机厅？”，显示名称和公开机厅 ID。取消留在原厅，确认后续接原流程并保留机台。最终授权或业务提交仍走原确认。跨服务端保留原行为。不能仅因收到二维码就迁移原厅登记或授权。

## 本轮发现和修复

### 1. 旧服务端能通过健康检查，却可能读错机厅

本地用 `v1.7.1`（`4b164bd`）生成单厅库，迁移后新增并启用尚无快照的乙厅。用乙厅身份读取队列，新程序返回 404。给隔离副本换回旧程序、保留多厅库时，健康检查返回 200，乙厅请求却拿到了甲厅队列。两份程序的 `SERVER_VERSION` 都是 `1.7.1`，单看版本字符串也分不出来。

[server_apply.py](../../deploy/server_apply.py) 现在在自动撤销和手动只退程序前比较 `schema_migrations` 的最高版本与备份 `server/app.py` 声明的 `DATABASE_SCHEMA_VERSION`。没有该常量的历史程序按旧单厅上限 8 保守处理。当前数据库版本是 **10**，现场终端上报协议版本是 **9**，旧版演练发送协议 **8**。三个数字含义不同。

- 若备份程序不支持现库，拒绝替换服务端，不自动回卷业务数据。部署中其他组件可能已经退回，需逐项核对服务端、网页和更新清单。不能假定服务仍正常运行。
- 手动指定 `--with-database` 才恢复配套库。检查服务端备份文件、数据库可读性、队列表、完整性和版本兼容性后，在目标文件系统准备好替换文件。停服命令失败时保留原库、WAL 和 SHM。停服成功后才替换并清理旧边文件。
- 上述保护来自新版部署脚本。旧包中的脚本、手工覆盖程序或手工改库都绕开这些检查。头像目录与部署配置需要另行备份，部署工具不会替用户保存这两项。`.pre-v10.bak` 只尝试创建一次，已有同名文件会被保留。

### 2. 多厅时的版本检查必须区分服务端与现场终端

[服务端](../../cloud-server/app.py)成功的 `GET /healthz` 增加 `version`，无需先选厅。原来的部署检查直接读 `/api/versions`，遇到多厅或没有启用机厅可能误报启动失败。

| 检查位置 | 本轮行为 |
| --- | --- |
| `wait_until_healthy` | 读取本机 `/healthz`，旧响应缺版本时保留原版本接口回退 |
| [deploy.sh](../../deploy/deploy.sh) 调用 `verify-server` | 通过 `/queue-api-healthz` 核对实例版本，比较 `/api/queue-instance` 与 `/api/queue-venues` 的实例信息 |
| 目录有启用机厅 | 只读选择第一家的 UUID 查询版本和日志，核对未登录的资料记忆接口，不保存当前机厅。仅证明这组路由可用，现场需逐厅核对 |
| 目录为空 | 版本和日志详情应返回 `409 NO_ACTIVE_VENUES`，未登录资料记忆接口应返回 401。检查 JSON，防止站点首页被当作接口响应 |
| 玩家网页 | [QueueStatusPanel.vue](../../public-site/src/queue/QueueStatusPanel.vue) 的版本请求及旧接口回退都带固定机厅。切厅清除版本结果和加载状态，丢弃迟到响应。在“机厅与系统”直接切厅时，即使已有刷新定时器也重新读版本 |
| 安卓现场终端 | [QueueTerminalUi.kt](../../android/app/src/main/java/com/abcccc/maimaiqueue/QueueTerminalUi.kt) 与 [TerminalUpdate.kt](../../android/app/src/main/java/com/abcccc/maimaiqueue/TerminalUpdate.kt) 使用已确认的机厅 UUID 查询版本，含管理端触发检查时的缺清单提示。下载清单和 APK 保持原请求 |

浏览器回归原本拦截所有版本请求并返回 404。本轮去掉这项拦截，发现修好请求头后，直接在设置页切厅仍少了一次请求。原因是已有刷新定时器时提前返回。现在给两厅上报不同的终端版本，实际断言了两次请求的目标和返回值。

## 模拟一　单厅升级和配套退回

### 复现

从仓库根目录运行。需要本地 Git 标签 `v1.7.1` 和安装好 `cloud-server/requirements.txt` 的 Python。本机测试环境为 Python 3.13。脚本在临时目录从标签读取旧服务端和测试帮助函数，不切换当前分支。无需生产配置、外部服务或 SSH。

```bash
git rev-parse --short 'v1.7.1^{commit}'
cloud-server/.venv/bin/python -B -u deploy/rehearse_multi_venue.py
```

本机另有两份历史备份，以下为本轮完整命令。`--backup` 可重复，缺少对应文件时省略即可。`--android` 会追加下节的安卓双终端模拟，使用本机 Android SDK 和离线 Gradle 缓存。

```bash
cloud-server/.venv/bin/python -B -u deploy/rehearse_multi_venue.py --android \
  --backup cloud-server/data/queue.db.pre-v9.bak \
  --backup cloud-server/data/queue.db.pre-v10.bak
```

**只传已经独立成库的单厅 SQLite 备份。** 不要把运行中的数据库当作输入。脚本检查相邻的 WAL 和回滚日志，复制到临时目录后才用 SQLite 打开。运行前后另用 `shasum -a 256` 比对两份原文件，本轮结果一致。临时数据、测试令牌和登录 Cookie 不提交到 Git。

| 数据来源 | 可证明的结果 | 仍缺的证据 |
| --- | --- | --- |
| 本机 `queue.db.pre-v9.bak`，未记录迁移版本 | 完整性检查、迁移到 10、默认厅 UUID 与编号、再次启动实例 ID 稳定 | 队列快照、玩家资料、账号和注册终端均为 0 |
| 本机 `queue.db.pre-v10.bak`，版本 9 | 同上，原文件校验不变 | 同样没有上述业务记录 |
| 标签 `v1.7.1` 生成的虚拟业务库 | 一个机厅、一台已注册终端、一份资料、一个已绑定账号、一个有效登记，包含已保存机台设置和旧登录会话 | 缺少真实历史规模、头像文件与长期累积日志的覆盖 |

演练先由旧程序签发登录 Cookie、生成协议 8 快照和机台设置，调用实际部署函数创建备份、安装当前程序，启动隔离进程读取同一个临时库。核对原登录能读到原资料和一条登记、机厅 ID 与编号及名称不变、保存设置一致、旧终端能继续写入。再新增并启用第二厅，确认没有快照时不会借用甲厅。分别触发自动撤销和手动只退程序，两次均被拦下，第二厅仍存在。

随后在临时库上明确恢复配套备份，校验旧程序文件摘要、旧队列版本、原登录和设置，再用协议 8 写入。自动生成的迁移前备份也单独复制、迁移并重开两次。零厅、单厅、双厅以及旧单厅的公开检查均通过回环 HTTP 实测。模拟中用本机路径映射代替 Nginx，停服和重启命令用空操作代替，安装依赖关闭。停服失败等分支由单元测试覆盖。未在 Linux systemd 或真实反向代理上执行过整个发布包。

## 模拟二　两个安卓终端身份和管理端

入口为上节的 `--android`。脚本单独启动一份空白测试库与临时回环 HTTP 服务，自动给 Gradle 提供 `MAIMAI_Q_REHEARSAL_PORT`，随后执行 `:app:testTerminalDebugUnitTest --tests "*MultiVenueRehearsalTest" --rerun`。该测试位于 [MultiVenueRehearsalTest.kt](../../android/app/src/testTerminal/java/com/abcccc/maimaiqueue/MultiVenueRehearsalTest.kt)，普通单测未设置端口时会跳过。本轮独立运行结果为 1 项通过、0 跳过，脚本还检查最终快照版本，避免把跳过当作成功。

1. 使用安卓 `ManagementApi` 读取目录，甲终端注册到原厅。创建乙厅，断言仍停用，手动启用并注册乙终端。两套 `TerminalRuntimeIdentity` 共用相同队列 UUID，各自持有独立终端和机厅身份。管理端切换目标读取到甲版 1、乙版 10。
2. 管理端要求乙厅检查更新。甲领取列表为空，乙能解析 `CheckForUpdateCommand`。甲提交该命令回执返回 404，乙提交成功，管理端读取 `APPLIED`。模拟的是命令交付与回执，不会下载安装包。
3. 甲乙基于同一基线各自离线编辑。甲改昵称，乙改为单人游玩偏好。用 `stampChangedPlayerProfileFields` 盖字段时钟，乙先传版 11，甲后传版 2。安卓解析服务端回流并合并后，昵称和偏好同时保留，两端读到相同字段时钟。反向顺序、并发写入和旧协议回传另由服务端测试覆盖。
4. 甲版 3 带登记，乙版 12 尝试重复登记，返回 `409 PLAYER_IN_OTHER_VENUE`，乙仍为版 11。测试专用 `/__fixture__/expire-first` 仅把甲的接收时间往前调 91 秒，超过测试配置 90 秒的在线时限。确认甲显示离线后，乙版 13 登记成功。
5. 甲重连带旧登记上传版 4，又收到 409，甲仍为版 3。模拟现场移除冲突登记后，甲版 5 同步成功并恢复在线，乙仍为版 13。
6. 乙版 14 移除登记，甲管理端发起删除，甲终端领取。乙版 15 重新登记，甲迟到的成功回执收到 HTTP 200，正文为 `REJECTED`。管理端看到删除已拒绝，两个终端均能重新读到原资料。

**覆盖边界。** 测试使用实际 Flask 服务端、安卓管理客户端、终端协议头、快照生成、命令与资料解析。测试代码用 JVM 回环请求替代 Android 设备身份存储和 HTTPS 传输，主动构造快照与回执。没有启动两台实体终端，没有让真实断网持续 90 秒，也未实际从设备本地删除并恢复资料。`/__fixture__/expire-first` 只注册在测试服务，生产程序没有这个路由。

## 其余验证及复跑方法

| 项目 | 本轮结果 |
| --- | --- |
| 服务端 `test_app test_test_sync test_webpush` | 586 项通过，版本检查超时有警告，未造成失败 |
| 部署目录 `unittest discover`、`bash -n deploy/deploy.sh` | 20 项通过，Shell 语法通过。包含同库版本保留新增数据、跨版本阻止退回、备份异常和停服失败保护 |
| 安卓现场终端与管理端 | 两个变体常规测试各 900 项通过，包含共用测试。两个 Debug 包构建成功。双终端测试在这之后单独新增并跑通，不计入这两组 900 |
| 安卓玩家客户端 | 146 项通过，包含临时双厅服务的 `LiveServerTest`，无跳过 |
| 安卓玩家应用 | Gradle 复用已有结果，XML 记录 57 项通过，Debug 构建任务成功。此次未强制重跑这 57 项 |
| 玩家网页 | Node 40 项通过，生产构建通过。新版本查询用例在 Chromium 中复现过设置页切厅超时，修正后最终构建的完整浏览器脚本通过 |

测试报告有两个容易混淆的地方。`--android` 会用筛选过的测试覆盖此前同一变体的 JUnit XML，此时只看到 1 项属于正常现象。单独调用 Gradle 而没有启动对应的临时服务，会导致带环境条件的测试跳过，不能当作联调成功。

### 服务端和部署脚本

以下各段默认从仓库根目录分别执行。导入 `cloud-server/app.py` 会创建应用并初始化库。调试或运行本地测试时，在导入前显式指定临时 `QUEUE_DATABASE_PATH`，避免碰到默认数据目录。下列命令保留各自的临时目录，检查完成后可清理。

```bash
work="$(mktemp -d)"
(
  cd cloud-server
  QUEUE_DATABASE_PATH="$work/test.db" .venv/bin/python -B -m unittest test_app test_test_sync test_webpush
)
(
  cd deploy
  ../cloud-server/.venv/bin/python -B -m unittest discover -p 'test_*.py'
  bash -n deploy.sh
)
```

有冲突时优先查 [test_app.py](../../cloud-server/test_app.py) 中的 `test_multi_offline_timeout_and_recovery_conflict`、`test_multi_delete_protected_by_expired_registration`、`test_multi_registration_overrides_claimed_delete` 以及 `test_schema_nine_offline_edits` 的顺序、反序和并发用例。退回风险见 [test_server_apply.py](../../deploy/test_server_apply.py)。

### 玩家端和安卓构建

先在一个终端运行[玩家联调服务](../../android/player-client/tools/live_server.py)。这个服务提供合成的玩家、登记和有效二维码，会话业务与 `--android` 独立。仅绑定本机，看到就绪提示再运行对应检查。测试结束后用 Ctrl+C 停止。

```bash
work="$(mktemp -d)"
QUEUE_DATABASE_PATH="$work/player.db" cloud-server/.venv/bin/python -B \
  android/player-client/tools/live_server.py 18765 --two-venues
```

另一个终端进入 `android` 运行。需要项目要求的 JDK、Android SDK、可用的 Gradle Wrapper 和缓存。只运行 `:app:testTerminalDebugUnitTest` 时也要带 `-PENABLE_TERMINAL_BUILD=true`，否则 Gradle 可能找不到终端变体。

```bash
cd android
MAIMAI_Q_LIVE_ORIGIN=http://127.0.0.1:18765 bash gradlew --offline --console=plain \
  -PENABLE_TERMINAL_BUILD=true -PENABLE_MANAGEMENT_BUILD=true \
  :player-client:cleanTest :player-client:test \
  :app:testTerminalDebugUnitTest :app:testManagementDebugUnitTest \
  :app:assembleTerminalDebug :app:assembleManagementDebug \
  :player-app:testDebugUnitTest :player-app:assembleDebug
```

### 网页浏览器

另起一份干净的双厅测试服务，将上方服务命令的端口改成 **18789**。确保 Node 能加载 `playwright-core` 且已有匹配的 Chromium。此工具不随项目网页自动安装。使用新构建目录，避免读取工作区遗留的旧页面。

```bash
cd public-site
out="$(mktemp -d)"
node --test scripts/*.test.mjs
pnpm build --outDir "$out"
node scripts/venue-browser.cjs "$out"
```

[浏览器脚本](../../public-site/scripts/venue-browser.cjs) 使用同源本机测试站点，验证首次选厅、共享登录、设置页版本和切厅、后退前进、刷新、键盘切换、旧账户响应迟到、取消、机台 B、有效现场码、移动登记、建档、绑定、操作确认、旧码、失效目标和目录重试。目录 404 用模拟响应测试向后兼容。扫码测试检查进入正确流程，不代玩家最终提交。未验证物理相机和系统通知。

## 下一大阶段建议　隔离试装与真机验收

先处理直接影响机厅试跑的项目。下表是接手建议，实际部署时间和设备安排由维护者决定。若有新提交，先看是否已经补齐，不必从头重做。

| 顺序 | 操作与通过条件 |
| --- | --- |
| 1. 代表性数据 | 准备经授权的单厅一致性备份及匹配的头像副本。核对旧版、时间、数据库与头像对应关系、账户、有效登记、历史日志、机台和营业时间、终端归属。副本只在隔离环境运行，关闭对外通知，避免连接真实设备。演练配套恢复，记录迁移耗时和恢复耗时 |
| 2. 真实部署环境 | 在隔离 Linux 环境验证服务用户权限、WAL 文件属主、停止与启动命令、Nginx 转发、TLS 和缓存。对实际候选包跑外部检查，逐厅核对版本、队列、管理端、扫码和日志。确认目标构建号和启动的程序一致。本轮未制作正式候选包 |
| 3. 现场终端与管理 | 两台测试设备分别注册甲乙厅，核对本地持久化和重启。用安卓与网页管理端实际切厅、操作和查看回执。断开甲厅超过真实在线时限，再让乙厅登记并恢复甲厅，核对冲突提示、现场清理与正常重传。反向重做离线改昵称和偏好 |
| 4. 删除恢复 | 在隔离测试资料上验证已领取删除后新登记、原终端已执行本地删除、迟到和重复回执。观察资料用原 ID 恢复到终端本地，重启后仍在。若命令已完成并删除成功，另按既有已删除标记规则核对 |
| 5. 玩家升级与扫码 | 用相同签名的旧玩家包原地升级，检查上次机厅、登录、记住资料、队列和提醒。用系统相机及应用内相机实扫五类码，覆盖取消、同服继续、跨服原行为、签到和授权。真机分别验证通知到达及点开落到正确机厅。阶段 5 的模拟器结果不能替代这一步 |
| 6. 单厅试跑 | 向维护者汇报前五项结果、候选版本、影响和回退点。取得明确授权后先保留单厅试跑。创建第二厅与启用第二厅分开安排，核对旧管理端和旧玩家端影响，再由维护者决定开放时机 |

### 停止条件与退回注意事项

- 同一操作跨厅串队列或回执、旧登录错绑、资料被迟到删除、原厅未清理便覆盖新登记、备份不能恢复，均应停止扩大试跑。保留版本、操作顺序、时间和脱敏日志，优先用本报告的隔离流程复现。
- 升级后遇到异常时先确认数据库版本、服务状态、各端构建和备份名。若程序与数据库不兼容，不用旧脚本绕过检查。优先保留现有写入并修复当前程序。需要配套退回时先保存现状，明确备份后的登记、资料、账户和日志会丢失，再由维护者确认。
- `--with-database` 会实际换库。脚本不会恢复头像目录、部署配置、设备上已安装的包或设备本地队列。恢复后需核对这些内容与数据库是否一致。详见[发布与部署](../deploy.md)及[服务端配置](../../cloud-server/README.md)。
- 本次授权到本地模拟、提交和交接为止。涉及生产主机访问、部署、配置变更或退回时，先说明主机、拟用命令、影响和恢复方式，再取得明确授权。测试令牌、生产凭据、真实玩家数据和备份均不放入 Git。

## 2026-12-30 交接后收尾复核

本次接手先按本报告的本地命令复核，没有访问生产主机、真实机厅或修改部署配置。

| 项目 | 本次结果 |
| --- | --- |
| `deploy/rehearse_multi_venue.py` 加两份历史单厅备份 | 通过。两份备份原件未被改写，升级、协议 8 写入、退回拦截、配套恢复、零厅、单厅和双厅公开检查均通过 |
| `cloud-server` `test_app test_test_sync test_webpush` | 586 项通过。外部发布检查仍有交接中记录的超时警告 |
| `deploy` 单元测试与 Shell 语法 | 20 项通过，`bash -n deploy.sh` 通过 |
| 安卓玩家客户端与双厅临时服务 | 146 项通过。第一次遗漏启动临时服务导致连接失败，按本报告启动 `live_server.py 18765 --two-venues` 后重跑通过 |
| 现场终端、管理端、玩家应用 Debug 构建 | 终端与管理端测试和构建通过，玩家应用单元测试和 Debug 构建任务通过。Gradle 输出了已知的 compile SDK 37.2 兼容性警告 |
| 玩家网页 Node 测试与构建 | 40 项通过，生产构建通过 |
| `scripts/venue-browser.cjs` 本次复跑 | 当前工作区没有 `playwright-core`，脚本在加载依赖前停止。阶段 5F 和 5D-7 已记录过完整 Chromium 双厅结果，本次没有把环境缺依赖计作产品失败 |

截至本次复核，代码和文档工作区干净。项目仍未发布或部署。阶段 6 剩余内容只涉及物理设备和授权边界，包括真机升级、系统相机、真实通知、两台现场终端、隔离 Linux/Nginx/TLS 试装和单厅试跑。没有这些条件时不应把本地模拟结果写成现场验收完成。
