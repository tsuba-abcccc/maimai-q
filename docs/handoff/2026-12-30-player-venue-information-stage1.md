# 玩家可见机厅资料阶段 1 交接

日期：2026-12-30。分支：`main`。

## 本阶段目标

让玩家在已有的机厅信息页面看到管理端为机厅设置的城市和简介，同时不改变多机厅选择器的既定信息密度。选择器继续只显示机厅名称和公开的八位机厅 ID。

## 已完成

### 玩家网页

- `public-site/src/queue/playerVenues.js` 解析公开机厅目录中的 `city` 和 `description`，并保留到当前机厅对象。
- `public-site/src/queue/QueueStatusPanel.vue` 将当前机厅的完整公开资料传给“机厅与系统”页面。
- `public-site/src/queue/QueueVenuePage.vue` 在“机厅信息”中增加城市和机厅简介。字段为空时省略整行，避免出现空标签。
- 简介使用现有信息行排版，长内容在窄屏中换行。机厅名称和机厅 ID 的原有兜底文案保持不变。

### 安卓移动端

- `PlayerVenue`、`SavedVenue`、账户响应中的 `Venue` 和队列快照中的 `QueueVenue` 均保留城市和简介。
- 公开机厅目录写入已保存机厅时同步保存城市和简介。旧设备已有的保存记录没有这两个字段时仍按空值读取。
- “当前机厅”页面在机厅信息中显示城市和机厅简介。优先使用最新队列快照，快照暂时不可用时使用设备保存的机厅资料。
- 旧版服务端没有城市或简介时继续显示原来的名称、编号和终端状态行，不增加选择步骤。

### 规范与计划

- `docs/copywriting-guide.md` 已更新玩家端“你”和管理端玩家称呼的范围。面向玩家的现场终端、移动端和玩家网页端可以直接称呼“你”，管理端涉及玩家时继续使用“这份登记”“这名玩家”或昵称。
- `docs/plans/player-venue-information-and-profile-2026-12.md` 记录了机厅资料、常去机厅和后续顺序。

## 已确认的下一阶段边界

下一阶段只做现场终端玩家资料库中点开后的“玩家资料”详情页。

- 玩家开启“公开到访过的机厅”后，详情页显示“常去的机厅”。
- 只在有记录时显示，按使用次数排序，再按最近到访时间排序。
- 每项显示机厅名称、城市和简介。
- 暂不把这项内容放到移动端、玩家网页端或管理端。
- 暂不新增通过玩家编号访问的公开玩家资料页，也不为此改变现有资料权限。

服务端已经有 `player_venue_usage` 和 `player_venue_visit` 表，管理端已有 `GET /api/queue-management/profiles/<profile_id>/venue-usage`。下一阶段要为现场终端的资料同步增加受 `visited_venues_public` 控制的最小数据字段，再在终端详情页展示。不要把使用次数称为实际到访次数。

## 验证

已执行并通过：

```text
public-site
  node --test scripts/*.test.mjs                         40 项通过
  pnpm build                                             通过

android
  :player-client:test                                    通过
  :player-app:testDebugUnitTest                          通过
  :player-client:test --tests '*PlayerVenuesTest'        通过
  :player-app:testDebugUnitTest --tests '*SavedVenueTest' 通过
```

本地构建仍输出项目原有的 compile SDK 37.2 兼容性警告和依赖弃用警告，本阶段没有处理这些无关问题。没有访问生产主机、修改部署配置、发布版本或部署 APK。

## 继续工作前先看

```bash
cd /Users/tsuba_abcccc/Developer/maimai-q
git status --short --branch
git log -6 --oneline
sed -n '1,260p' docs/plans/player-venue-information-and-profile-2026-12.md
```

下一阶段实现时，先核对 `android/app` 的现场终端资料同步与 `PlayerProfileBrowseScreen`，不要同时扩展网页、移动端或管理端展示位置。
