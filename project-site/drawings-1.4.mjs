// The screens 1.4.0 adds or changes, drawn with the parts of drawings.mjs after the released code:
// the website's home page (QueueStatusPanel.vue, ui.css .q-top … .q-sub-acts), the position dialog
// with the players' operations (PlayerQueuePositionActions.vue, playerQueueActions.js), the login
// page that keeps a profile (PlayerAccountDialog.vue, keptProfile.js), the visual operation log
// (QueueLogRow.vue, QueueLogDiagram.vue, ui.css .lv-*), and the terminal's banner after a player's
// operation and its 扫码认证 dialog (QueueTerminalUi.kt, PlayerQueueActions.kt,
// TerminalOperationConfirmation.kt). Phone pages are 390 wide, the terminal's dialog 500.
import { C, T, R, L, I, svg, qr, width, AV } from './drawings.mjs'

const W = 390
// The website's own colours (public-site/src/queue/ui.css).
const Q = {
  muted: '#6E6E73', tert: '#8E8E93', sep: '#D2D2D7', line: '#E5E5EA', dis: '#E8E8ED', soft: '#EAF3FF', blueLine: '#B9D7FF',
  position: '#F9F9FB', warn: '#9A5B00', warnBg: '#FFF4E5', online: '#087F73', onlineBg: '#E8F7F4', onlineLine: '#BFE6DF',
  success: '#248A4B', successBg: '#EAF8EF', noshow: '#C9342C', noshowBg: '#FFEFEE', absence: '#B85C00', absenceBg: '#FFF1DC',
  red: '#FF3B30', redSoft: '#FFF3F2', radio: '#C7C7CC'
}
const mid = (x, cy, s, size, o = {}) => T(x, cy, s, size, { ...o, a: 'middle' })
const page = (h, body, fill = C.card) => svg(W, h, R(0, 0, W, h, 0, fill) + body)
const dialog = (w, h, body) => svg(w, h, R(0, 0, w, h, 20, C.card) + body)
const back = () => I('back', 25, 24, 18, C.blue, 2) + T(40, 24, '返回', 15, { w: 500, c: C.blue })
const chev = (x, cy, c = Q.tert, size = 14) => I('chev', x, cy, size, c, 2)
const avatar = (cx, cy, r, s, fill = C.blue) => `<circle cx="${cx}" cy="${cy}" r="${r}" fill="${fill}"/>` + mid(cx, cy, s, r * 0.8, { w: 600, c: '#fff' })
const primary = (x, y, w, s) => R(x, y, w, 52, 12, C.blue) + mid(x + w / 2, y + 26, s, 15, { w: 600, c: '#fff' })
const secondary = (x, y, w, s) => R(x + .5, y + .5, w - 1, 51, 12, C.card, Q.blueLine) + mid(x + w / 2, y + 26, s, 15, { w: 600, c: C.blue })
// Icons of OperationIcon.vue and OperationIcons.kt that drawings.mjs does not have: path data on a
// 24 grid, with circles where the product draws one.
const PATHS = {
  'return-to-waiting': ['M11 6h10M11 12h10M11 18h10M2.5 12h5.5M6 9.5L8.5 12L6 14.5'],
  'advance-to-position': ['M5.5 5.8v12.4a.8.8 0 0 0 1.25.66l8.6-6.2a.8.8 0 0 0 0-1.32L6.75 5.14A.8.8 0 0 0 5.5 5.8zM18.5 5v14'],
  'no-show': ['M2.8 20v-.8a5.2 5.2 0 0 1 5.2-5.2h2.4M17.2 10.2a2.4 2.4 0 1 1 3.3 2.2c-.7.3-1.1.9-1.1 1.6v.5M19.4 18.3v.1', [9, 8, 3.4]],
  info: ['M12 11v5.5', [12, 12, 9], [12, 7.8, .6, true]]
}
const J = (name, cx, cy, size, c = C.blue, sw = 2) => `<g transform="translate(${cx - size / 2} ${cy - size / 2}) scale(${size / 24})" fill="none" stroke="${c}" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round">${
  PATHS[name].map((p) => (typeof p === 'string' ? `<path d="${p}"/>` : `<circle cx="${p[0]}" cy="${p[1]}" r="${p[2]}"${p[3] ? ` fill="${c}"` : ''}/>`)).join('')}</g>`
const icon = (name, cx, cy, size, c, sw) => (PATHS[name] ? J : I)(name, cx, cy, size, c, sw)
// A line of words broken where the browser breaks it: no line starts with a closing mark.
function wrap(s, size, max) {
  const out = []; let line = ''
  for (const ch of s) {
    if (line && width(line + ch, size) > max && !/[，。、；：”）]/.test(ch)) { out.push(line); line = '' }
    line += ch
  }
  return [...out, line]
}
const lines = (x, cy, list, size, lh, o) => list.map((l, i) => T(x, cy + i * lh, l, size, o)).join('')

// --- the website's home page (1.4.0) ---------------------------------------------------------
// .q-top: 14 padding; the row is 44 high (the account button); the count 13px; the big button 52
// high 12 below it; its sentence 12px; 加入排队 and 操作日志 44 high 10 below; 12 padding under.
function homeTop(checkIn) {
  const note = checkIn ? wrap('须在 21:32 前、轮到游玩之前扫描现场终端上的二维码完成签到。', 12, 354) : ['到店后用于加入排队或签到。']
  const subY = 177.5 + (note.length - 1) * 18
  return T(16, 36, '示例机厅', 22, { w: 600 }) + chev(116,36) +
    `<circle cx="302" cy="36" r="20" fill="${Q.soft}"/>` + J('info', 302, 36, 22, C.blue) + avatar(352, 36, 18, 'M') +
    T(16, 70, '2 台机台·当前共 9 份登记', 13, { c: Q.muted }) +
    R(16, 91.5, 358, 52, 14, C.blue) + (() => {
      const s = checkIn ? '扫码签到' : '扫描终端上的二维码'; const w = 22 + 8 + width(s, 17); const x = 195 - w / 2
      return I(checkIn ? 'checkin' : 'scan', x + 11, 117.5, 22, '#fff', 2) + T(x + 30, 117.5, s, 17, { w: 600, c: '#fff' })
    })() +
    lines(18, 158.5, note, 12, 18, { c: Q.muted }) +
    R(16.5, subY + .5, 174, 43, 12, C.card, Q.blueLine) + (() => { const x = 103.25 - (17 + 5 + width('加入排队', 15)) / 2; return I('plus', x + 8.5, subY + 22, 17, C.blue, 2.2) + T(x + 22, subY + 22, '加入排队', 15, { w: 600, c: C.blue }) })() +
    R(199, subY, 175, 44, 12, C.card, Q.blueLine) + (() => { const x = 286.5 - (17 + 5 + width('操作日志', 15)) / 2; return I('log', x + 8.5, subY + 22, 17, C.blue, 2) + T(x + 22, subY + 22, '操作日志', 15, { w: 600, c: C.blue }) })()
}
const homeCheckIn = () => page(234 + (wrap('须在 21:32 前、轮到游玩之前扫描现场终端上的二维码完成签到。', 12, 354).length - 1) * 18, homeTop(true), C.page)

// --- the terminal's banner after a player's operation (plan 4.5) -------------------------------
// HomeFeedbackBanner: 64 high, 14 round, 16 in front, the 32 round icon (the phone of 使用移动设备),
// the title in the tone's colour, the machine, the sentence, 撤销本次操作 and the close button.
function banner(y, tone, title, machineName, detail) {
  const accent = tone === 'ok' ? Q.success : Q.noshow; const bg = tone === 'ok' ? Q.successBg : Q.noshowBg
  let x = 16 + 16
  let s = R(16.5, y + .5, 899, 63, 14, bg, tone === 'ok' ? '#C7E5D2' : '#F2C6C2') + `<circle cx="${x + 16}" cy="${y + 32}" r="16" fill="${accent}"/>` +
    R(x + 10, y + 21, 12, 22, 2.6, '#fff') + R(x + 12, y + 24.5, 8, 14, .8, accent)
  x += 32 + 12; s += T(x, y + 32, title, 15, { w: 600, c: accent }); x += width(title, 15) + 10
  s += T(x, y + 33, machineName, 12, { c: C.sec }); x += width(machineName, 12) + 12
  s += T(x, y + 32, detail, 15)
  s += T(916 - 4 - 48 - 12, y + 32, '撤销本次操作', 14, { w: 600, c: C.blue, a: 'end' }) + I('close', 916 - 4 - 24, y + 32, 20, C.ter, 2)
  return s
}
const remoteBanner = () => svg(932, 172, R(0, 0, 932, 172, 0, C.page) +
  banner(16, 'ok', '本轮已结束，下一轮已开始', '左侧·机台 A', '“Kai”使用移动设备结束了本轮，现在由“Rin”进入游玩位置 A。') +
  banner(92, 'warn', '登记已移除', '右侧·机台 B', '“Kai”使用移动设备移除了“Noa”的登记。'))

// --- 登录玩家账户 with a profile that has no account (W1) ---------------------------------------
const keep = () => page(560,
  back() + T(16, 70, '登录玩家账户', 22, { w: 600 }) +
  T(16, 108, '登录 QQ', 13, { w: 600, c: Q.muted }) +
  R(16, 122, 358, 46, 12, C.page) + T(30, 145, '45678901', 17, { w: 600 }) + T(360, 145, '更换 QQ', 14, { c: C.blue, a: 'end' }) +
  R(16, 180, 358, 104, 12, Q.warnBg) + T(28, 201, '这个 QQ 仅绑定了本地玩家资料', 15, { w: 600, c: Q.warn }) +
  lines(28, 225, wrap('可以先在此设备上记住这份资料，查看本人的登记并接收排队通知。修改资料或更改登记前，需要在现场终端绑定玩家账户。', 13, 334), 13, 19.5, { c: Q.muted }) +
  R(16.5, 296.5, 357, 67, 16, C.card, Q.sep) + avatar(52, 330, 22, '北', AV[1]) + T(86, 320, '北川', 17, { w: 600 }) + T(86, 342, '玩家编号 451907', 13, { c: Q.muted }) +
  L(0, 412, W, 412, Q.line) + primary(16, 424, 358, '在此设备上记住这份资料') + secondary(16, 484, 358, '扫描现场终端上的二维码'))

// --- the visual operation log (W1 of the two mockups) ------------------------------------------
// .lv-row: 10 padding; the time 38 wide, the icon 20, then the title (15, line 21), the name tiles
// (13, 6 below), and 机台·来源 (12, 4 below); a consequence indented under a line of its own.
const TILE = { plain: [C.page, C.text], play: [Q.soft, C.blue], noshow: [Q.noshowBg, Q.noshow], removed: [Q.redSoft, Q.red], postponed: [Q.absenceBg, Q.absence], ended: [Q.dis, Q.tert] }
function tiles(x, y, list) {
  let s = ''
  for (const [name, kind, self] of list) {
    const w = width(name, 13) + 16; const [bg, c] = TILE[kind]
    s += R(x, y, w, 23, 6, bg, self ? C.blue : null, self ? 1.5 : 1) + T(x + 8, y + 11.5, name, 13, { w: 500, c })
    if (kind === 'removed') s += L(x + 7, y + 12.5, x + w - 7, y + 12.5, Q.red)
    x += w + 5
  }
  return s
}
function logRow(y, time, ic, title, names, meta, o = {}) {
  let s = T(16, y + 20.5, time, 12, { w: 500, c: Q.tert }) + icon(ic, 72, y + 20.5, 17, C.text) + T(90, y + 20.5, title, 15, { w: 600 }) + tiles(90, y + 37, names)
  let my = y + 37 + 23
  if (o.sub) {
    s += R(90, my + 8, 2, 45, 0, Q.line) + T(101, my + 17, o.sub[0], 13, { w: 600, c: Q.muted }) + tiles(101, my + 30, o.sub[1])
    my += 53
  }
  s += T(90, my + 12.5, meta, 12, { c: Q.tert })
  if (o.mine) s += R(90 + width(meta, 12) + 8, my + 4, width('与我有关', 11) + 12, 17, 6, Q.soft) + T(96 + width(meta, 12) + 8, my + 12.5, '与我有关', 11, { w: 600, c: C.blue })
  const h = my + 21 + 10 - y
  return [s + chev(366, y + h / 2, Q.radio, 14) + L(16, y + h, 374, y + h, Q.line), h]
}
function chips(y, label, list) {
  let x = 16; let s = T(16, y, label, 12, { w: 600, c: Q.muted })
  list.forEach((name, i) => { const w = width(name, 12) + 11; s += R(x, y + 14, w, 32, 16, i ? C.page : Q.soft) + T(x + 5.5, y + 30, name, 12, { w: i ? 400 : 600, c: i ? C.text : C.blue }); x += w + 4 })
  return s
}
function log() {
  let s = back() + I('log', 27, 70, 22, C.text, 2) + T(44, 70, '操作日志', 22, { w: 600 }) +
    lines(16, 104, ['仅显示与公开排队状态有关的变动，不包含联系方式或玩', '家资料。'], 14, 21, { c: Q.muted }) +
    `<clipPath id="lgc"><rect x="0" y="0" width="${W}" height="2000"/></clipPath><g clip-path="url(#lgc)">` +
    chips(152, '机台', ['全部', '机台 A', '机台 B']) + chips(214, '类别', ['全部', '加入和离开', '游玩位置', '延后游玩和未到场', '转至和调整']) +
    chips(276, '来源', ['全部', '现场终端', '移动设备', '管理端', '系统']) + '</g>' +
    T(16, 348, '今天', 12, { w: 600, c: Q.muted })
  let y = 358
  for (const r of [
    ['22:47', 'transfer', '转至 右侧·机台 B', [['Kai', 'plain']], '左侧·机台 A·移动设备'],
    ['22:46', 'no-show', '记录未到场并移至队尾', [['北川', 'noshow']], '右侧·机台 B·现场终端'],
    ['22:44', 'remove', '移除登记', [['阿杰', 'removed']], '左侧·机台 A·管理端'],
    ['22:43', 'postpone', '暂缓一次', [['Mika', 'postponed', true]], '左侧·机台 A·移动设备', { mine: true }],
    ['22:42', 'end', '结束本轮', [['小雨', 'ended'], ['Rin', 'play']], '左侧·机台 A·移动设备', { sub: ['自动清除未到场记录', [['小雨', 'plain']]] }]
  ]) { const [part, h] = logRow(y, ...r); s += part; y += h }
  return page(y + 8, s)
}
// Opening one: the whole sentence, then 这项操作刚完成时 and the machine's positions.
function ptile(x, y, w, name, state, kind) {
  const bg = kind === 'noshow' ? Q.noshowBg : 'rgba(255,255,255,.9)'
  return R(x, y, w, 47, 10, bg) + T(x + 8, y + 15, name, 15, { w: 500 }) + T(x + 8, y + 34, state, 12, { w: kind === 'noshow' ? 500 : 400, c: kind === 'noshow' ? Q.noshow : Q.muted })
}
function pos(y, label, from, list, play) {
  let s = R(20.5, y + .5, 325, 52, 12, play ? Q.soft : Q.position, play ? Q.blueLine : Q.sep) +
    T(28, y + (from ? 19 : 26.5), label, 12, { w: 600, c: play ? C.blue : Q.muted }) + (from ? T(28, y + 36, from, 11, { w: 500, c: C.blue }) : '')
  const w = Math.min(150, (325 - 6 - 88 - 5 * list.length) / list.length)
  list.forEach(([name, state, kind], i) => { s += ptile(20 + 3 + 88 + 5 + i * (w + 5), y + 3, w, name, state, kind) })
  return s
}
const logEntry = () => dialog(366, 410,
  J('no-show', 32, 36, 20, C.text) + T(50, 36, '记录未到场并移至队尾', 20, { w: 600 }) +
  T(20, 63, '今天 22:46·右侧·机台 B·现场终端', 13, { c: Q.muted }) +
  lines(20, 91, ['“北川”本次未到场，记录已更新并移至队尾；游玩', '位置保持当前状态。'], 14, 21, { c: Q.muted }) +
  T(20, 146, '这项操作刚完成时', 12, { w: 600, c: Q.muted }) + L(20 + width('这项操作刚完成时', 12) + 10, 146, 346, 146, Q.line) +
  T(20, 174, '右侧·机台 B', 15, { w: 600 }) +
  pos(190, '游玩位置 B', '', [['Noa', '允许他人加入'], ['阿澈', '允许他人加入']], true) +
  pos(249, '位置 B1', '', [['Yuki', '单人游玩']]) +
  pos(308, '位置 B2', '原 B1', [['北川', '未到场 1 次', 'noshow']]) +
  mid(183, 388, '关闭', 14, { w: 500, c: C.blue }))

export const drawings = {
  'w14-home-checkin': homeCheckIn(), 't14-banner': remoteBanner(),
  'w14-keep': keep(), 'w14-log': log(), 'w14-log-entry': logEntry()
}
export { homeTop, icon, wrap }
