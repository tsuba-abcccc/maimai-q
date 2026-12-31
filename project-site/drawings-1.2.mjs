import { C, T, R, L, I, esc, sign, svg, round, width } from './drawings.mjs'

const W = 390
const Q = {
  muted: '#6E6E73', tert: '#8E8E93', sep: '#D2D2D7', line: '#E5E5EA', soft: '#EAF3FF', blueLine: '#B9D7FF',
  selected: '#F5F9FF', warn: '#9A5B00', warnBg: '#FFF4E5', online: '#087F73', onlineBg: '#E8F7F4',
  success: '#248A4B', successBg: '#EAF8EF', redSoft: '#FFEFEE', radio: '#C7C7CC'
}
// One line with some runs bold in the text colour, as the summary above the fixed button.
const rich = (x, cy, parts, size) => `<text x="${x}" y="${(cy + size * 0.36).toFixed(1)}" font-size="${size}" fill="${Q.muted}">${parts.map(([v, bold]) => (bold ? `<tspan font-weight="600" fill="${C.text}">${esc(v)}</tspan>` : esc(v))).join('')}</text>`
const page = (h, body, white = true) => svg(W, h, R(0, 0, W, h, 0, white ? C.card : C.page) + body)
const mid = (x, cy, s, size, o = {}) => T(x, cy, s, size, { ...o, a: 'middle' })
const back = (s = '返回') => I('back', 25, 24, 18, C.blue, 2) + T(40, 24, s, 15, { w: 500, c: C.blue })
const heading = (y, s) => T(16, y, s, 22, { w: 600 })
const avatar = (cx, cy, r, s, fill = C.blue) => `<circle cx="${cx}" cy="${cy}" r="${r}" fill="${fill}"/>` + mid(cx, cy, s, r * 0.8, { w: 600, c: '#fff' })
const chip = (x, cy, s, o = {}) => R(x, cy - 11, width(s, 11) + 16, 22, 7, o.fill || '#F2F2F4') + T(x + 8, cy, s, 11, { w: 500, c: o.c || Q.muted })
const primary = (x, y, w, s, o = {}) => R(x, y, w, 52, 12, o.off ? '#E8E8ED' : C.blue) + (o.icon ? I(o.icon, x + w / 2 - width(s, 15) / 2 - 8, y + 26, 18, o.off ? Q.tert : '#fff') : '') + mid(x + w / 2 + (o.icon ? 13 : 0), y + 26, s, 15, { w: 600, c: o.off ? Q.tert : '#fff' })
const secondary = (x, y, w, s) => R(x + .5, y + .5, w - 1, 51, 12, C.card, Q.blueLine) + mid(x + w / 2, y + 26, s, 15, { w: 600, c: C.blue })
const fixedFoot = (y, h, inner) => L(0, y, W, y, Q.line) + R(0, y + .5, W, h, 0, C.card) + inner
const status = (x, y, w, h, tone, title, lines, o = {}) => {
  const bg = { blue: Q.soft, green: Q.onlineBg, warn: Q.warnBg }[tone]
  const tc = { blue: C.blue, green: Q.online, warn: Q.warn }[tone]
  return R(x, y, w, h, 12, bg) + T(x + 12, y + (o.small ? 20 : 24), title, o.small ? 15 : 20, { w: 600, c: tc }) + lines.map((l, i) => T(x + 12, y + (o.small ? 44 : 50) + i * 20, l, 13, { c: Q.muted })).join('')
}
const row = (x, y, w, a, b, last) => T(x, y, a, 13, { c: Q.muted }) + T(x + w, y, b, 14, { w: 500, a: 'end' }) + (last ? '' : L(x, y + 21, x + w, y + 21, Q.line))
const chev = (x, cy, c = Q.tert, size = 16) => I('chev', x, cy, size, c, 2)
const listBox = (x, y, w, h) => R(x + .5, y + .5, w - 1, h - 1, 14, C.card, Q.sep)
const radio = (cx, cy, on) => on
  ? `<circle cx="${cx}" cy="${cy}" r="10" fill="none" stroke="${C.blue}" stroke-width="2"/><circle cx="${cx}" cy="${cy}" r="5" fill="${C.blue}"/>`
  : `<circle cx="${cx}" cy="${cy}" r="10.25" fill="none" stroke="${Q.radio}" stroke-width="1.5"/>`
const tick = (x, y, on) => on ? R(x, y, 22, 22, 6, C.blue) + I('check', x + 11, y + 11, 15, '#fff', 3) : R(x + 1, y + 1, 20, 20, 5, 'none', Q.radio, 2)
const toggle = (x, cy, on, off) => R(x, cy - 15, 50, 30, 15, on ? '#34C759' : '#E9E9EB', null) + `<circle cx="${on ? x + 35 : x + 15}" cy="${cy}" r="13" fill="#fff" stroke="rgba(0,0,0,.08)"/>` + (off ? R(x, cy - 15, 50, 30, 15, 'rgba(255,255,255,.5)') : '')
const ellipsis = (cx, cy, c) => [-6, 0, 6].map((d) => `<circle cx="${cx}" cy="${cy + d}" r="1.8" fill="${c}"/>`).join('')
const opName = (cx, y, lines, o = {}) => lines.map((s, i) => mid(cx, y + i * 17, s, 13, { w: 600, c: o.red ? C.red : C.blue })).join('')
const kindChip = (x, cy) => R(x, cy - 10, 64, 20, 10, Q.soft) + mid(x + 32, cy, '现场扫码', 11, { w: 600, c: C.blue })
const steps = (y, on) => T(16, y, '选择玩家资料', 13, { w: on === 0 ? 600 : 400, c: on === 0 ? C.blue : Q.tert }) + T(16 + width('选择玩家资料', 13) + 6, y, '›', 13, { c: Q.tert }) + T(16 + width('选择玩家资料', 13) + 20, y, '确认', 13, { w: on === 1 ? 600 : 400, c: on === 1 ? C.blue : Q.tert })
const section = (y, title, cap) => T(16, y, title, 15, { w: 600 }) + (cap ? T(16 + width(title, 15) + 8, y + 1, cap, 12, { c: Q.muted }) : '')
// .q-note: 10 padding, the first line 14px (21 high), then 13px lines 19.5 high.
const note = (x, y, w, h, lines) => R(x, y, w, h, 12, C.page) + lines.map(([s, strong], i) => T(x + 12, i === 0 ? y + 20.5 : y + 40.75 + (i - 1) * 19.5, s, strong ? 14 : 13, { c: strong ? C.text : Q.muted })).join('')

// --- 加入排队 (online), signed in: the own profile, the machine already selected ---------------
const machineRow = (y, name, desc, wait, on, o = {}) => (on ? R(16.5, y, 357, 72, 0, Q.selected) : '') + (o.fixed ? '' : radio(40, y + 36, on)) +
  T(o.fixed ? 30 : 64, y + 26, name, 15, { w: 600 }) + T(o.fixed ? 30 : 64, y + 48, desc, 13, { c: Q.muted }) +
  T(360, y + 24, '新登记预计等待', 11, { c: Q.muted, a: 'end' }) + T(360, y + 46, wait, 14, { w: 600, a: 'end' })
const playerCard = (y, name, number, g, rows, o = {}) => R(16.5, y + .5, 357, 82 + rows.length * 42, 16, C.card, Q.sep) + avatar(52, y + 40, 22, name[0], o.fill || C.blue) +
  T(86, y + 30, name, 17, { w: 600 }) + sign(86 + width(name, 17), y + 30, g, 17, Q.muted) + T(86, y + 52, `玩家编号 ${number}`, 13, { c: Q.muted }) +
  rows.map(([a, b], i) => row(30, y + 98 + i * 42, 330, a, b, i === rows.length - 1)).join('')
const joinPage = () => page(882,
  back() + heading(70, '加入排队') +
  playerCard(96, 'Mika', '911123', '♀', [['默认游玩偏好', '允许他人加入'], ['上次加入', '右侧·机台 B·3 天前']]) +
  T(374, 280, '为他人线上加入排队', 14, { w: 500, c: C.blue, a: 'end' }) +
  section(318, '机台', '已选择上次加入的机台') +
  listBox(16, 336, 358, 145) +
  `<clipPath id="jm"><rect x="16.5" y="336.5" width="357" height="144" rx="14"/></clipPath><g clip-path="url(#jm)">` + machineRow(336.5, '左侧·机台 A', '3 个等待位置·5 份登记', '约 1 小时 5 分钟', false) + machineRow(408.5, '右侧·机台 B', '2 个等待位置·4 份登记', '约 35 分钟', true) + '</g>' +
  L(17, 408.5, 373, 408.5, Q.line) + R(16.5, 336.5, 357, 144, 14, 'none', Q.sep) +
  section(508, '本次游玩偏好') + note(16, 530, 358, 80, [['本次将使用“允许他人加入”。', true], ['这是玩家资料中的默认游玩偏好；加入排队以后，可以在', false], ['“我的排队”中更改游玩偏好。', false]]) +
  section(637, '签到') + R(16, 656, 358, 120, 12, Q.onlineBg) + T(28, 677, '须在 45 分钟内、轮到游玩之前完成签到', 15, { w: 600, c: Q.online }) +
  T(28, 702.5, '创建后，这份登记会显示为“线上登记·待签到”。', 13, { c: Q.muted }) +
  T(28, 725, '到店后，请扫描现场终端上的二维码完成签到。', 13, { c: Q.muted }) +
  fixedFoot(784, 98, rich(16, 804, [['“Mika”将加入 '], ['右侧·机台 B', true], ['，新登记预计等待 '], ['约 35 分钟', true], ['。']], 13) + primary(16, 818, 358, '完成并加入排队')))

// --- 加入排队·现场扫码 -----------------------------------------------------------------
const profileRow = (y, name, g, line, letter, fill, o = {}) => avatar(42, y + 33, 20, letter, fill) + T(74, y + 23, name, 15, { w: 600 }) + sign(74 + width(name, 15), y + 23, g, 15, Q.muted) + T(74, y + 45, line, 13, { c: o.warn ? '#B85C00' : Q.muted }) + chev(360, y + 33)
const scanSelect = () => page(636,
  back() + heading(70, '加入排队') + kindChip(112, 70) + steps(104, 0) +
  R(16.5, 124.5, 357, 47, 12, C.card, C.blue, 2) + T(30, 148, 'Mi', 16) + R(48, 136, 1.5, 24, 0, C.blue) + I('close', 352, 148, 16, Q.tert, 2) +
  T(16, 192, '输入昵称，或完整的 QQ 号、玩家编号，搜索本人的玩家资料。', 12, { c: Q.muted }) +
  listBox(16, 210, 358, 198) + profileRow(210, 'Mika', '♀', '允许他人加入·玩家编号 911123', 'M', '#5E5CE6') + L(74, 276, 374, 276, Q.line) +
  profileRow(276, 'Mikan', '', '每次询问·玩家编号 520337', 'M', '#FF9500') + L(74, 342, 374, 342, Q.line) +
  profileRow(342, 'Miki', '♂', '需要补全玩家资料', 'M', '#34C759', { warn: true }) +
  T(16, 436, '其他方式', 12, { w: 600, c: Q.muted }) +
  listBox(16, 452, 358, 154) + T(30, 475, '创建玩家资料', 15, { w: 600 }) + T(30, 496, '还没有玩家资料时，在这里创建。', 13, { c: Q.muted }) + chev(360, 485.5) + L(17, 519, 373, 519, Q.line) +
  I('checkin', 41, 542, 18, C.text, 2) + T(56, 542, '登录并签到', 15, { w: 600 }) + T(30, 563, '已有线上登记的玩家，登录玩家账户后即可完成签', 13, { c: Q.muted }) + T(30, 582.5, '到。', 13, { c: Q.muted }) + chev(360, 562))
const scanConfirm = (fixed = true) => page(fixed ? 706 : 778,
  back() + heading(70, '加入排队') + kindChip(112, 70) + steps(104, 1) +
  playerCard(124, 'Mika', '911123', '♀', [['默认游玩偏好', '允许他人加入'], ['上次加入', '右侧·机台 B·今天']], { fill: '#5E5CE6' }) +
  (fixed ? section(316, '机台', '已选择二维码所属的机台') + listBox(16, 334, 358, 73) + machineRow(334.5, '左侧·机台 A', '3 个等待位置·5 份登记', '约 1 小时 5 分钟', false, { fixed: true }) :
  section(318, '机台', '已选择上次加入的机台') +
  listBox(16, 336, 358, 145) +
  `<clipPath id="jm"><rect x="16.5" y="336.5" width="357" height="144" rx="14"/></clipPath><g clip-path="url(#jm)">` + machineRow(336.5, '左侧·机台 A', '3 个等待位置·5 份登记', '约 1 小时 5 分钟', false) + machineRow(408.5, '右侧·机台 B', '2 个等待位置·4 份登记', '约 35 分钟', true) + '</g>' +
  L(17, 408.5, 373, 408.5, Q.line) + R(16.5, 336.5, 357, 144, 14, 'none', Q.sep) ) +
  `<g transform="translate(0 ${fixed ? 0 : 72})">` +
  section(434, '本次游玩偏好') + note(16, 456, 358, 80, [['本次将使用“允许他人加入”。', true], ['这是玩家资料中的默认游玩偏好；加入排队以后，可以在', false], ['“我的排队”中更改游玩偏好。', false]]) +
  note(16, 546, 358, 41, [['这份登记在现场扫码创建，提交成功后无需签到。', true]]) +
  fixedFoot(606, 100, rich(16, 628, [['“Mika”将加入 '], [fixed ? '左侧·机台 A' : '右侧·机台 B', true], ['，新登记预计等待 '], [fixed ? '约 1 小时 5 分钟' : '约 35 分钟', true], ['。']], 13) + primary(16, 646, 358, '完成并加入排队')) + '</g>')

// Signed out, and no new registration can be made: the reason, then 登录并签到.
const scanClosed = () => page(420,
  back('返回队列') + heading(70, '加入排队') + kindChip(112, 70) +
  status(16, 96, 358, 66, 'warn', '现场当前未使用登记排队', ['已经在排队的登记不受影响。'], { small: true }) +
  R(16.5, 176.5, 357, 196, 16, C.card, Q.sep) + T(30, 204, '已有线上登记', 17, { w: 600 }) + T(30, 230, '已有线上登记的玩家，登录玩家账户后即可完成签', 14, { c: Q.muted }) + T(30, 251, '到。', 14, { c: Q.muted }) +
  primary(30, 270, 330, '登录并签到', { icon: 'checkin' }) + T(30, 346, '还没有玩家账户时，请在现场终端点按本人的登记。', 12, { c: Q.muted }))

// 现场签到已完成.
const checkedIn = () => page(380,
  back('返回队列') + I('checkin', 28, 70, 22, C.text, 2) + T(46, 70, '现场签到', 22, { w: 600 }) +
  mid(195, 130, '现场签到已完成', 22, { w: 600 }) + mid(195, 162, '这份线上登记已完成现场签到。', 14, { c: Q.muted }) +
  fixedFoot(296, 84, primary(16, 312, 358, '查看我的排队')))

// --- 玩家账户 › 排队通知, with 这台设备 ---------------------------------------------------
// .q-li rows: 12 padding, a 15px title, the line in 13px at 19.5 per line, no padding under the list.
const kindRow = (y, title, lines, last) => toggle(310, y + 32, true) + T(30, y + 24, title, 15, { w: 500 }) + lines.map((s, i) => T(30, y + 46 + i * 19.5, s, 13, { c: Q.muted })).join('') + (last ? '' : L(17, y + 68 + (lines.length - 1) * 19.5, 373, y + 68 + (lines.length - 1) * 19.5, Q.line))
const pushPage = () => page(722,
  back() + heading(70, '排队通知') +
  listBox(16, 92, 358, 363) + T(30, 118, '接收排队通知', 15, { w: 600 }) + T(30, 140, '关闭后，不会向这名玩家发送下列通知。', 13, { c: Q.muted }) + toggle(310, 129, true) + L(17, 162, 373, 162, Q.line) +
  kindRow(162, '轮到游玩', ['即将轮到、进入游玩位置和撤回至等待顺序。']) + kindRow(230, '线上登记签到', ['签到时限将到，以及未签到时轮空和自动移除。']) +
  kindRow(298, '登记变动', ['未到场、移除、转至其他机台、延后的结果，', '以及现场对这份登记的其他更改。']) + kindRow(385.5, '机台和登记排队', ['所在机台停止、恢复使用，以及登记排队关闭。'], true) +
  T(16, 476, '可以在移动端接收排队通知。', 12, { c: Q.muted }) +
  T(16, 510, '这台设备', 13, { w: 600, c: Q.muted }) +
  listBox(16, 526, 358, 82) + T(30, 552, '在这台设备上推送', 15, { w: 600 }) + T(30, 574, '开启后，上面选择的排队通知也会推送到这台', 13, { c: Q.muted }) + T(30, 592, '设备。', 13, { c: Q.muted }) + toggle(310, 564, true) +
  fixedFoot(642, 80, primary(16, 656, 358, '保存设置')))

// --- 添加到主屏幕 (iPhone) ---------------------------------------------------------------
const share = (cx, cy) => `<path d="M${cx} ${cy - 8}v10M${cx - 4} ${cy - 4}l4-4 4 4M${cx - 6} ${cy - 1}h-1.5v8h15v-8H${cx + 6}" fill="none" stroke="${C.blue}" stroke-width="1.6" stroke-linecap="round" stroke-linejoin="round"/>`
// Card heights follow .q-card: 14 padding, a 17px title (line 25.5), 4 below it, 21 per line.
// The share icon sits one space after the measured words (156.7 in PingFang), 16 wide.
const installPage = () => page(400,
  back() + heading(70, '添加到主屏幕') + T(16, 102, '添加后，可以像应用一样从主屏幕打开网页端；没有网络', 14, { c: Q.muted }) + T(16, 124, '时也能打开页面，恢复连接后自动刷新。', 14, { c: Q.muted }) +
  R(16.5, 146.5, 357, 99, 16, C.card, Q.sep) + T(30, 174, '在 iPhone 上添加', 17, { w: 600 }) + T(30, 201, '在 Safari 中点按分享按钮', 14, { c: Q.muted }) + share(199, 200) + T(207, 201, '，在列表中选择“添加到', 14, { c: Q.muted }) + T(30, 222, '主屏幕”，再点按“添加”。', 14, { c: Q.muted }) +
  R(16.5, 256.5, 357, 120, 16, C.card, Q.sep) + T(30, 284, '添加以后', 17, { w: 600 }) +
  ['从主屏幕上的“maimai Q”打开，页面全屏显示。第一', '次从主屏幕打开时，需要重新登录玩家账户；在浏览', '器中标记为自己的登记不会带过去。'].map((s, i) => T(30, 311 + i * 21, s, 14, { c: Q.muted })).join(''))

export const drawings = {
  'w-confirm': scanConfirm(false), 'w12-join': joinPage(), 'w12-scan-select': scanSelect(), 'w12-scan-confirm': scanConfirm(),
  'w12-scan-closed': scanClosed(), 'w12-checked-in': checkedIn(), 'w12-push': pushPage(), 'w12-install': installPage()
}
