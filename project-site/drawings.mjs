import { ICONS, icon } from './operation-icons.mjs'
const aliases = {pref:'change-preference', pair:'form-pair', end:'end-round', noshow:'no-show', remove:'remove-registration', leave:'leave-queue', checkin:'check-in', plus:'join-queue', settings:'change-preference'}
// Drawings of the product's screens (SVG). Every picture on the site comes from here; none is a
// screenshot. Sizes follow the real screens: the terminal's 1280 × 720, a dialog's own width, the
// phone's 390. Icons are the product's path data (OperationIcons.kt, OperationIcon.vue).
const C = { page: '#F5F5F7', card: '#fff', text: '#1D1D1F', sec: '#6E6E73', ter: '#8E8E93', line: '#D2D2D7', hair: '#E5E5EA', blue: '#007AFF', soft: '#EAF3FF', softline: '#B8D7FF', play: '#CFE3FF', pos: '#FAFAFC', teal: '#087F73', tealbg: '#E8F7F4', orange: '#B85C00', red: '#FF3B30', grey: '#EDEDF1', faint: '#C7C7CC' }
const FONT = `-apple-system,BlinkMacSystemFont,'PingFang SC','Segoe UI','Noto Sans SC',sans-serif`
// “·” with a space on each side takes about .86 of a character, as in the product (1.6.0).
const dots = (s) => String(s).replace(/ ?· ?/g, ' · ')
export const esc = (s) => dots(s).replace(/&/g, '&amp;').replace(/</g, '&lt;')
export const width = (s, size) => [...dots(s)].reduce((n, c) => n + (/[⺀-鿿　-〿＀-￯“”]/.test(c) ? 1 : c === ' ' ? 0.28 : /[A-Z0-9]/.test(c) ? 0.62 : c === '·' ? 0.34 : 0.53), 0) * size
const T = (x, cy, s, size, o = {}) => `<text x="${x}" y="${(cy + size * 0.36).toFixed(1)}" font-size="${size}" font-weight="${o.w || 400}" fill="${o.c || C.text}"${o.a ? ` text-anchor="${o.a}"` : ''}>${esc(s)}</text>`
const R = (x, y, w, h, r, fill, stroke, sw = 1) => `<rect x="${x}" y="${y}" width="${w}" height="${h}" rx="${r}" fill="${fill}"${stroke ? ` stroke="${stroke}" stroke-width="${sw}"` : ''}/>`
const L = (x1, y1, x2, y2, c = C.hair) => `<path d="M${x1} ${y1}L${x2} ${y2}" stroke="${c}"/>`
const ICON = {
  pref: 'M3.5 6h9.5M17 6h3.5M3.5 12h2.5M10 12h10.5M3.5 18h11.5M19 18h1.5M13 6a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M6 12a2 2 0 1 0 4 0a2 2 0 1 0 -4 0M15 18a2 2 0 1 0 4 0a2 2 0 1 0 -4 0',
  postpone: 'M20.5 12a8.5 8.5 0 1 1-2.5-6M20.5 3.5v4.4h-4.4M12 8v4.2l2.8 1.7', leave: 'M10 4H6a2 2 0 0 0-2 2v12a2 2 0 0 0 2 2h4M15 8l4 4-4 4M19 12H9',
  log: 'M7 3h8l4 4v12a2 2 0 0 1-2 2H7a2 2 0 0 1-2-2V5a2 2 0 0 1 2-2zM15 3v4h4M9 12h6M9 16h4', end: 'M20.2 4.4v12H3.4M8.7 11.1l-5.3 5.3l5.3 5.3',
  checkin: 'M5.6 8a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0 -6.8 0M2.8 20v-.8a5.2 5.2 0 0 1 5.2-5.2h2a5.2 5.2 0 0 1 5.2 5.2v.8M15.8 10.8l2.3 2.3 4.1-4.6',
  remove: 'M5.6 8a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0 -6.8 0M2.8 20v-.8a5.2 5.2 0 0 1 5.2-5.2h2a5.2 5.2 0 0 1 5.2 5.2v.8M17 11h5',
  noshow: 'M5.6 8a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0 -6.8 0M2.8 20v-.8a5.2 5.2 0 0 1 5.2-5.2h2a5.2 5.2 0 0 1 5.2 5.2v.8M17.2 9a2 2 0 1 1 2.6 1.9c-.6.3-.8.7-.8 1.4M19 15.4v.1',
  pencil: 'M4 20h4L19 9a2.83 2.83 0 0 0-4-4L4 16v4zM13.5 6.5l4 4', plus: 'M12 5v14M5 12h14', back: 'M20 12H4M11 5l-7 7 7 7', chev: 'M9 6l6 6-6 6', check: 'M5 12.5l4.5 4.5L19 7.5',
  queue: 'M5.5 4h13A1.5 1.5 0 0 1 20 5.5v3a1.5 1.5 0 0 1-1.5 1.5h-13A1.5 1.5 0 0 1 4 8.5v-3A1.5 1.5 0 0 1 5.5 4zM3.5 15h17M3.5 20h11', scan: 'M3 8V5.5A2.5 2.5 0 0 1 5.5 3H8M16 3h2.5A2.5 2.5 0 0 1 21 5.5V8M21 16v2.5a2.5 2.5 0 0 1-2.5 2.5H16M8 21H5.5A2.5 2.5 0 0 1 3 18.5V16M7 12h10',
  library: 'M5.6 8a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0 -6.8 0M2.8 20v-.8a5.2 5.2 0 0 1 5.2-5.2h2a5.2 5.2 0 0 1 5.2 5.2v.8M15.6 4.75a3.4 3.4 0 0 1 0 6.5M18.2 14.5a5.2 5.2 0 0 1 3.4 4.7v.8',
  profile: 'M8.2 7.6a3.8 3.8 0 1 0 7.6 0a3.8 3.8 0 1 0 -7.6 0M4.5 20.5v-.8a5.2 5.2 0 0 1 5.2-5.2h4.6a5.2 5.2 0 0 1 5.2 5.2v.8', search: 'M4 10.5a6.5 6.5 0 1 0 13 0a6.5 6.5 0 1 0 -13 0M15.4 15.4L20 20', close: 'M6 6l12 12M18 6L6 18', useradd: 'M5.6 8a3.4 3.4 0 1 0 6.8 0a3.4 3.4 0 1 0 -6.8 0M2.8 20v-.8a5.2 5.2 0 0 1 5.2-5.2h2a5.2 5.2 0 0 1 5.2 5.2v.8M19 8v6M16 11h6'
}
// cx, cy: the centre of the icon
function I(name, cx, cy, size, c = C.blue, sw = 2) {
  const key = aliases[name] || name
  if (ICONS[key]) return `<g color="${c}" transform="translate(${cx-size/2} ${cy-size/2})">${icon(key,size)}</g>`
  if (!ICON[name]) throw new Error('Missing drawing icon '+name)
  return `<g transform="translate(${cx - size / 2} ${cy - size / 2}) scale(${size / 24})" fill="none" stroke="${c}" stroke-width="${sw}" stroke-linecap="round" stroke-linejoin="round">${
  `<path d="${ICON[name]}"/>`}</g>`
}

// The sign after a nickname of [size]: the product's own drawing (GenderMark.kt, GenderMark.vue),
// grey, ♂ at 45° and ♀ upright. x is the end of the nickname, cy its centre line.
const SIGN = { '♂': ['M12.9 13 a5.9 5.9 0 1 1 -11.8 0 a5.9 5.9 0 1 1 11.8 0 z M11.17 8.83 L18.9 1.1 M12.7 1.1 H18.9 V7.3', 1], '♀': ['M12.9 7 a5.9 5.9 0 1 1 -11.8 0 a5.9 5.9 0 1 1 11.8 0 z M7 12.9 V18.9 M3.7 15.9 H10.3', .7] }
const signWidth = (g, size) => g ? size * (.38 + .74 * SIGN[g][1]) : 0
const sign = (x, cy, g, size, c = C.sec) => g ? `<path transform="translate(${(x + size * .38).toFixed(1)} ${(cy + size * (.36 + .07 - .74)).toFixed(1)}) scale(${(size * .037).toFixed(3)})" d="${SIGN[g][0]}" fill="none" stroke="${c}" stroke-width="2.2" stroke-linecap="round" stroke-linejoin="round"/>` : ''
// The nickname and the sign after it; with a = 'middle' or 'end' both together.
const nameLine = (x, cy, n, g, size, a, w = 600) => { const name = width(n, size) + ((n.match(/[MmNo]/g) || []).length) * size * .12; const all = name + signWidth(g, size); const x0 = a === 'middle' ? x - all / 2 : a === 'end' ? x - all : x; return T(x0, cy, n, size, { w }) + sign(x0 + name, cy, g, size) }
const svg = (w, h, body, o = {}) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="${o.x || 0} ${o.y || 0} ${w} ${h}" width="${w}" height="${h}" font-family="${FONT}">${body}</svg>`
const dialog = (w, h, body) => svg(w, h, R(0, 0, w, h, 20, C.card) + body)
const textBtn = (cx, cy, s) => T(cx, cy, s, 14, { w: 500, c: C.blue, a: 'middle' })
const solid = (x, y, w, h, s, size = 15) => R(x, y, w, h, 12, C.blue) + T(x + w / 2, y + h / 2, s, size, { w: 600, c: '#fff', a: 'middle' })
const outline = (x, y, w, h, s, o = {}) => { const c = o.c || C.blue; const iw = o.icon ? 26 : 0; const tw = width(s, 15); return R(x, y, w, h, 12, o.fill || C.card, o.line || C.softline) + (o.icon ? I(o.icon, x + w / 2 - tw / 2 - 4, y + h / 2, 18, c) : '') + T(x + w / 2 + iw / 2, y + h / 2, s, 15, { w: 600, c, a: 'middle' }) }
const round = (cx, cy, r, icon, name, o = {}) => `<circle cx="${cx}" cy="${cy}" r="${r}" fill="${o.red ? '#FFEFEE' : C.soft}"/>` + I(icon, cx, cy, o.size || 26, o.red ? C.red : C.blue) + (name ? T(cx, cy + r + 20, name, o.font || 13, { w: 600, c: o.red ? C.red : C.blue, a: 'middle' }) : '')
const label = (x, cy, s, x2) => T(x, cy, s, 12, { w: 600, c: C.sec }) + L(x + width(s, 12) + 10, cy, x2, cy, C.line)
// A picture of a code, not a code: the pattern carries nothing and cannot be scanned.
function qr(x, y, size, n = 25) {
  const u = size / n; let seed = 7; const rnd = () => (seed = (seed * 16807) % 2147483647) / 2147483647
  const eye = (a, b) => (px, py) => px >= a - 1 && px <= a + 7 && py >= b - 1 && py <= b + 7
  const eyes = [eye(0, 0), eye(n - 7, 0), eye(0, n - 7)]
  let d = ''
  for (let j = 0; j < n; j++) for (let i = 0; i < n; i++) { const on = rnd() < 0.48; if (on && !eyes.some((e) => e(i, j))) d += `M${(x + i * u).toFixed(2)} ${(y + j * u).toFixed(2)}h${u.toFixed(2)}v${u.toFixed(2)}h-${u.toFixed(2)}z` }
  const ring = (a, b) => R(x + (a + .5) * u, y + (b + .5) * u, 6 * u, 6 * u, 0, 'none', '#000', u) + R(x + (a + 2) * u, y + (b + 2) * u, 3 * u, 3 * u, 0, '#000')
  return `<path d="${d}" fill="#000"/>` + ring(0, 0) + ring(n - 7, 0) + ring(0, n - 7)
}
// --- the terminal's home page ----------------------------------------------
const tileT = (x, y, w, h, name, state, o = {}) => R(x, y, w, h, 12, o.fill || 'rgba(255,255,255,.72)', o.line) + T(x + 12, y + h / 2 - 12, name, 16, { w: 500, c: o.c || C.text }) + T(x + 12, y + h / 2 + 15, state, 12, { c: o.sc || C.sec }) + (o.plain ? '' : I('chev', x + w - 17, y + h / 2 - 12, 12, o.c || C.ter, 2.4))
function placeT(x, w, y, title, tiles, o = {}) {
  let s = R(x, y, w, 188, 16, o.play ? C.soft : C.pos, o.play ? C.play : C.line) + T(x + 10, y + 22, title, 12, { w: 600, c: o.play ? C.blue : C.sec })
  s += o.play ? T(x + w - 24, y + 22, o.right, 12, { c: C.sec, a: 'end' }) + I('chev', x + w - 13, y + 22, 11, C.blue) : T(x + w - 24, y + 22, '≡', 13, { c: C.ter, a: 'end' }) + I('chev', x + w - 13, y + 22, 11, C.ter)
  let tx = x + 8; const gap = 8; const weights = tiles.map((t) => t[3] || 1); const unit = (w - 16 - gap * (tiles.length - 1)) / weights.reduce((a, b) => a + b, 0)
  tiles.forEach((t, i) => { const tw = unit * weights[i]; s += tileT(tx, y + 40, tw, 138, t[0], t[1], t[2]); tx += tw + gap })
  return s
}
const PREVIEW = { fill: C.grey, line: C.line, c: C.ter, sc: C.ter }
function machineT(y, remark, name, count, wait, places, more) {
  let s = R(32, y, 1216, 280, 16, C.card, C.line) + T(54, y + 30, `${remark}·`, 20, { c: C.sec }) + T(54 + width(`${remark}·`, 20), y + 30, name, 20, { w: 600 }) + I('chev', 178, y + 31, 14, C.sec) + T(52, y + 60, count, 13, { c: C.sec })
  s += T(1088, y + 30, '新登记预计等待', 12, { c: C.sec, a: 'end' }) + T(1088, y + 50, wait, 15, { w: 500, a: 'end' }) + R(1104, y + 14, 124, 52, 12, C.blue) + I('end', 1133, y + 41, 18, '#fff') + T(1148, y + 40, '结束本轮', 15, { w: 600, c: '#fff' })
  const id = `f${y}`
  s += `<defs><linearGradient id="${id}"><stop offset=".88" stop-color="#fff"/><stop offset=".945" stop-color="#fff" stop-opacity="0"/></linearGradient><mask id="m${id}"><rect x="32" y="${y}" width="1216" height="280" fill="url(#${id})"/></mask></defs><g mask="url(#m${id})">${places.map(([x, w, t, tiles, o]) => placeT(x, w, y + 78, t, tiles, o)).join('')}</g>`
  if (more) s += R(1120, y + 148, 112, 48, 24, C.card, C.line) + T(1170, y + 172, more, 12, { w: 600, c: C.blue, a: 'middle' }) + I('chev', 1220, y + 172, 10)
  return s
}
const HEADER = T(32, 55, '排队登记', 30, { w: 600 }) + T(166, 62, '示例机厅', 14, { w: 500, c: C.sec }) + T(32, 94, '2 台机台 · 当前共 19 份登记', 14, { c: C.sec }) + R(748, 31, 74, 74, 8, C.card, C.hair) + qr(753, 36, 64) + T(835, 59, '使用移动设备扫码', 15, { w: 600 }) + T(835, 80, '加入排队或签到', 12, { c: C.sec }) + L(971, 54, 971, 82, C.line) + T(988, 68, '21:40', 20, { w: 500 }) + L(1053, 54, 1053, 82, C.line) + R(1070.5, 42.5, 177, 51, 12, C.soft, C.softline) + `<path d="M1082 42h114v52h-114a12 12 0 0 1-12-12v-28a12 12 0 0 1 12-12z" fill="${C.blue}"/>` + I('plus', 1100, 68, 18, '#fff') + T(1116, 69, '加入排队', 15, { w: 600, c: '#fff' }) + [60, 68, 76].map((y) => `<circle cx="1222" cy="${y}" r="2.3" fill="${C.blue}"/>`).join('')
const OPEN = '允许他人加入'
const MA = machineT(128, '左侧', '机台 A', '8 个等待位置 · 12 份登记', '约 1 小时 50 分钟', [[48, 200, '游玩位置 A', [['认真的月亮', OPEN]], { play: true, right: '刚刚开始' }], [258, 120, '位置 A1', [['Kai', '单人游玩']]], [388, 144, '位置 A2', [['发光的猫咪', '单人游玩']]], [542, 276, '位置 A3', [['悠闲的音符', OPEN], ['安静的团子', OPEN]]], [828, 340, '位置 A4', [['晚睡的音符', OPEN], ['悠闲的星星', OPEN]]]], '还有 4 个位置')
const MB = machineT(420, '右侧', '机台 B', '4 个等待位置 · 7 份登记', '约 1 小时 10 分钟', [[48, 276, '游玩位置 B', [['晚睡的企鹅', OPEN], ['悠闲的汽水', OPEN]], { play: true, right: '刚刚开始' }], [334, 252, '位置 B1', [['幸运的汽水', OPEN, {}, 1.22], ['Mika', OPEN]]], [596, 228, '位置 B2', [['Yuki', OPEN], ['Rin', OPEN, PREVIEW]]], [834, 144, '位置 B3', [['幸运的橘子', '单人游玩']]], [988, 144, '位置 B4', [['幸运的星星', '单人游玩']]]])
const home = () => svg(1280, 720, R(0, 0, 1280, 720, 0, C.page) + HEADER + MA + MB)
// --- the terminal's steps ---------------------------------------------------
const people = (x, y) => R(x, y, 42, 42, 10, C.soft) + `<g fill="${C.blue}"><circle cx="${x + 15.5}" cy="${y + 16}" r="4"/><circle cx="${x + 26.5}" cy="${y + 16}" r="4"/><path d="M${x + 8} ${y + 29}c0-4 4-5.500 7.500-5.500s7.500 1.500 7.500 5.500z"/><path d="M${x + 24.500} ${y + 29}c0-2.200-.8-3.800-2-4.900 1.200-.4 2.600-.6 4-.6 3.500 0 7.500 1.500 7.500 5.500z"/></g>`
const preference = () => svg(875, 450, R(385, 70, 875, 450, 0, C.page) + T(396, 101, '选择本次游玩偏好', 26, { w: 600 }) + T(396, 135, '这项选择会显示在登记中，并用于安排每一轮的游玩组合。', 14, { c: C.sec }) + `<clipPath id="pf"><rect x="396.500" y="161.500" width="851" height="159" rx="16"/></clipPath>` + R(396.5, 161.5, 851, 159, 16, C.card) + `<rect x="396" y="241" width="852" height="80" fill="#F5F9FF" clip-path="url(#pf)"/>` + R(396.5, 161.5, 851, 159, 16, 'none', C.line) + L(412, 241, 1248, 241) + `<circle cx="423" cy="201" r="10" fill="#fff" stroke="#A7A7AC" stroke-width="2"/><circle cx="423" cy="281" r="10" fill="#fff" stroke="${C.blue}" stroke-width="2"/><circle cx="423" cy="281" r="5" fill="${C.blue}"/>` + T(448, 191, '单人游玩', 17, { w: 500 }) + T(448, 217, '这份登记将独自占用一个等待位置。', 13, { c: C.sec }) + T(448, 271, OPEN, 17, { w: 500 }) + R(558, 261, 38, 20, 10, C.soft) + T(577, 271, '推荐', 11, { w: 600, c: C.blue, a: 'middle' }) + T(448, 297, '与其他允许他人加入的登记组成共同游玩，通常可以缩短等待时间；每轮最多两人。', 13, { c: C.sec }) + label(396, 346, '其他方式', 1248) + R(396.5, 364.5, 851, 79, 16, C.card, C.line) + people(412, 383) + T(468, 394, '与朋友共同游玩', 17, { w: 500 }) + T(468, 420, '与朋友组成固定组合，不会延后其他登记应当取得的游玩机会。', 13, { c: C.sec }) + I('chev', 1220, 404, 16, C.faint) + solid(1087, 462, 161, 48, '完成并加入排队'), { x: 385, y: 70 })
// --- the terminal's dialogs --------------------------------------------------
const lines = (x, cy, list, size, lh, o) => list.map((l, i) => T(x, cy + i * lh, l, size, o)).join('')
const chip = (x, cy, s, o = {}) => R(x, cy - 13, width(s, 11) + 18 + (o.more || 0), 26, 13, o.fill || '#F2F2F4') + T(x + 9, cy, s, 11, { c: o.c || C.sec })
const preview = () => dialog(518, 536, T(24, 35, 'Rin', 22, { w: 600 }) + lines(24, 69, ['这份登记在 左侧·机台 A 排队。右侧·机台 B 能够更早安排这份登记', '游玩，因此在此显示预览。'], 14, 20, { c: C.sec }) + R(24.5, 114.5, 229, 126, 12, C.pos, C.line) + T(38, 135, '目前排队', 12, { w: 600, c: C.sec }) + T(38, 161, '位置 A7', 17, { w: 500 }) + T(38, 184, '左侧·机台 A', 12, { c: C.sec }) + T(38, 203, '最快约 1 小时 30 分钟后游玩', 12, { c: C.sec }) + R(266.5, 114.5, 227, 126, 12, '#F4F9FF', '#9CC3F5') + T(280, 135, '可能转至', 12, { w: 600, c: C.blue }) + T(280, 161, '位置 B2', 17, { w: 500 }) + T(280, 184, '右侧·机台 B', 12, { c: C.sec }) + T(280, 203, '约 30 分钟后游玩', 12, { c: C.sec }) + T(280, 222, '预计与“Yuki”共同游玩', 12, { c: C.sec }) + label(24, 267, '自动转至', 494) + T(24, 296, '最早 21:52 之后，这份登记可能自动转至位置 B2。', 14, { w: 500, c: C.blue }) + R(24, 316, 470, 6, 3, C.hair) + R(24, 316, 22, 6, 3, C.blue) + T(24, 339, '21:40 开始显示预览', 12, { c: C.sec }) + T(494, 339, '21:52', 12, { c: C.sec, a: 'end' }) + lines(24, 367, ['这份登记不会排到 右侧·机台 B 上比它更早开始等待的登记前面。预览不会改', '变真实的等待顺序；等待顺序变化后，预览可能移至其他位置或消失。'], 12, 19, { c: C.sec }) + outline(24, 410, 470, 52, '查看这份登记') + textBtn(259, 496, '关闭'))
function drag() {
  const t = (x, w, o, n, p, s = '') => R(x + .5, 246.5, w - 1, 107, 12, C.card, C.line) + T(x + 10, 281, o, 11, { c: C.sec }) + T(x + 10, 301, n, 13, { w: 500 }) + T(x + 10, 321, p, 11, { c: C.sec }) + T(x + w - 22, 301, '≡', 15, { c: C.ter }) + s
  return svg(1240, 294, `<defs><filter id="lift" x="-20%" y="-20%" width="140%" height="150%"><feDropShadow dx="0" dy="3" stdDeviation="4" flood-color="#007AFF" flood-opacity=".28"/></filter></defs>` + R(20, 118, 1240, 294, 0, C.page) + R(32.5, 128.5, 1215, 279, 16, C.card, C.line) + T(54, 158, '左侧·', 20, { c: C.sec }) + T(112, 158, '机台 A', 20, { w: 600 }) + I('chev', 188, 159, 14, C.sec) + T(52, 188, '8 个等待位置 · 12 份登记 · 正在调整', 13, { c: C.sec }) + R(1128.5, 142.5, 99, 51, 12, C.soft, C.softline) + T(1178, 169, '结束调整', 15, { w: 600, c: C.blue, a: 'middle' }) + R(48.500, 246.500, 125, 107, 12, C.grey, C.line) + T(58, 282, '游玩位置', 11, { c: C.sec }) + T(58, 302, '认真的月亮', 13, { c: C.sec }) + T(58, 322, OPEN, 11, { c: C.sec }) + T(140, 302, '锁定', 11, { c: C.sec }) + t(182, 118, '顺序 1', 'Rin', '单人游玩') + t(308, 126, '顺序 2', '小雨', OPEN) + t(576, 126, '顺序 4', '安静的团子', OPEN) + t(710, 126, '顺序 5', '晚睡的音符', OPEN) + t(844, 126, '顺序 6', '迷路的企鹅', '单人游玩') + t(978, 126, '顺序 7', '认真的云朵', '单人游玩') + `<clipPath id="dc"><rect x="1112" y="240" width="120" height="120"/></clipPath><g clip-path="url(#dc)">${t(1112, 140, '顺序 8', '悠闲的星星', OPEN)}</g>` + `<g filter="url(#lift)">${R(460, 246, 126, 108, 12, C.soft, '#7DB8FF')}</g>` + T(470, 281, '顺序 3', 11, { c: C.sec }) + T(470, 301, 'Mika', 13, { w: 500 }) + T(470, 321, OPEN, 11, { c: C.sec }) + R(543, 280, 40, 40, 10, C.play) + T(556, 300, '≡', 16, { c: C.blue, w: 600 }), { x: 20, y: 118 })
}
const AV = ['#2F6B9A', '#3B7D5C', '#8B5E83', '#A05A4A', '#58677C', '#8A6A24']
const profiles = [['Mika', '排队中·位置 B1', '♀'], ['Rin', '排队中·位置 A7', ''], ['Yuki', '排队中·位置 B2', '♀'], ['Kai', '排队中·位置 A1', '♂'], ['小雨', '单人游玩', '♀'], ['阿澈', OPEN, '♂'], ['南枝', '每次询问', ''], ['Noa', OPEN, '♀'], ['星野', '单人游玩', '♂'], ['北川', OPEN, '♂'], ['Luna', OPEN, '♀'], ['时雨', '每次询问', '']]
const library = () => svg(1280, 560, R(0, 0, 1280, 560, 0, C.page) + I('back', 51, 44, 20, C.blue, 2.2) + T(68, 45, '返回', 14, { w: 500, c: C.blue }) + T(1247, 44, '21:41', 15, { w: 500, a: 'end' }) + I('library', 49, 108, 30, C.text) + T(76, 108, '玩家资料库', 30, { w: 600 }) + R(32.5, 142.5, 800, 43, 12, C.card, C.line) + I('search', 56, 164, 18, C.sec) + T(76, 165, '搜索昵称、QQ 号或玩家编号', 14, { c: '#AEAEB2' }) + R(846, 142, 220, 44, 12, '#E8E8ED') + R(849, 145, 107, 38, 10, C.card) + T(902.5, 164, '推荐排序', 14, { w: 600, a: 'middle' }) + T(1011, 164, '首字母排序', 14, { c: C.sec, a: 'middle' }) + R(1080.5, 142.5, 167, 43, 12, C.card, C.softline) + I('plus', 1106, 164, 16) + T(1122, 164, '创建玩家资料', 14, { w: 600, c: C.blue }) + profiles.map(([n, l, g], i) => { const x = 32 + (i % 4) * 307; const y = 206 + Math.floor(i / 4) * 88; return R(x + .5, y + .5, 294, 75, 14, C.card, C.line) + `<circle cx="${x + 36}" cy="${y + 38}" r="22" fill="${AV[i % 6]}"/>` + T(x + 36, y + 38, [...n][0], 18, { w: 600, c: '#fff', a: 'middle' }) + nameLine(x + 70, y + 27, n, g, 16) + T(x + 70, y + 51, l, 12, { c: C.sec }) }).join(''))
ICON.refresh = 'M20 11A8 8 0 0 0 5.6 7.2L3.500 9.500M4 4.500v5h5M4 13a8 8 0 0 0 14.400 3.800l2.100-2.300M20 19.500v-5h-5'
const groups = () => svg(1280, 792, R(0, 0, 1280, 792, 0, C.page) + HEADER.replace('19 份登记', '12 份登记').replace('2 台机台', '4 台机台') + machineT(128, '左侧', '机台 A', '3 个等待位置 · 5 份登记', '约 51 分钟', [[48, 200, '游玩位置 A', [['小雨', '单人游玩']], { play: true, right: '已游玩 6 分钟' }], [258, 276, '位置 A1', [['Rin', OPEN], ['Kai', OPEN]]], [544, 144, '位置 A2', [['Mika', OPEN]]], [698, 144, '位置 A3', [['南枝', '单人游玩']]]]) + machineT(420, '右侧', '机台 B', '1 个等待位置 · 3 份登记', '约 23 分钟', [[48, 276, '游玩位置 B', [['阿澈', OPEN], ['Noa', OPEN]], { play: true, right: '已游玩 4 分钟' }], [334, 144, '位置 B1', [['星野', '单人游玩']]]]) + groupBar(716))
const groupBar = (y) => R(32, y, 1216, 60, 14, '#E8E8ED') + R(36, y + 4, 602, 52, 11, C.card) + T(337, y + 22, '1F', 15, { w: 600, a: 'middle' }) + T(337, y + 42, '机台 A、B · 8 份登记', 12, { c: C.sec, a: 'middle' }) + T(943, y + 22, '2F', 15, { w: 600, c: C.sec, a: 'middle' }) + T(943, y + 42, '机台 C、D · 4 份登记', 12, { c: C.sec, a: 'middle' })
const menuList = (x, y, rows) => R(x + .5, y + .5, 448, rows.length * 54.5 - 1, 14, C.card, C.line) + rows.map(([name, icon], i) => (i ? L(x + 1, y + i * 54.5, x + 448, y + i * 54.5) : '') + (icon ? I(icon, x + 27, y + 27 + i * 54.5, 18, C.text) : '') + T(x + (icon ? 46 : 18), y + 27 + i * 54.5, name, 15, { w: 600 }) + I('chev', x + 420, y + 27 + i * 54.5, 13, C.ter)).join('')
const more = () => dialog(977, 521, T(26, 42, '更多', 22, { w: 600 }) + L(26, 81, 951, 81) +
  T(26, 112, '终端状态', 12, { w: 600, c: C.sec }) + R(26.5, 131.5, 448, 100, 14, C.card, C.line) + T(44, 156, '电量', 12, { c: C.sec }) + T(186, 156, '86%，正在充电。', 14, { w: 500, c: '#248A4B' }) + L(27, 181.5, 474, 181.5) + T(44, 207, '与服务端同步', 12, { c: C.sec }) + T(186, 207, '已于 21:40 同步。', 14, { w: 500, c: '#248A4B' }) + I('chev', 446, 207, 13, C.ter) +
  T(26, 262, '队列管理', 12, { w: 600, c: C.sec }) + menuList(26, 280, [['批量创建临时登记'], ['调整等待顺序'], ['关闭登记排队'], ['报告机台停止使用']]) +
  T(502, 112, '记录与资料', 12, { w: 600, c: C.sec }) + menuList(502, 131, [['操作日志', 'log'], ['玩家资料库', 'library']]) +
  T(502, 269, '设置与系统', 12, { w: 600, c: C.sec }) + menuList(502, 287, [['设置'], ['机厅与系统']]) + outline(502.5, 440.5, 448, 56, '取消'))

// --- the notices of 1.1.1 ----------------------------------------------------------
const appBadge = (y) => `<circle cx="36" cy="${y + 38}" r="16" fill="#4B5C92"/><path d="M40.5 ${y + 43.8}A8 8 0 1 1 43.8 ${y + 40.5}" fill="none" stroke="#fff" stroke-width="2.5"/><circle cx="38" cy="${y + 39.5}" r="2.6" fill="#fff"/><circle cx="43.4" cy="${y + 44.6}" r="1.5" fill="#fff"/>`
const noticeStatus = () => svg(490, 220, R(0, 0, 490, 220, 22, '#E7E6EF') + appBadge(0) + T(64, 38, 'maimai Q', 14, { c: '#4A4A55' }) + T(64, 78, '约 24 分钟后游玩·位置 A2', 19) + R(64, 104, 394, 5, 2.5, '#B4B2BD') + R(64, 104, 249, 5, 2.5, '#4B5C92') + T(64, 144, '左侧·机台 A·约 22:03 游玩', 16, { c: '#4A4A55' }) + T(64, 186, '查看排队状态', 15, { w: 500, c: '#4B5C92' }) + T(190, 186, '延后游玩', 15, { w: 500, c: '#4B5C92' }))
const noticeTurn = () => { const one = (y, t, a, b) => R(0, y, 490, 146, 22, '#E7E6EF') + appBadge(y) + T(64, y + 38, 'maimai Q · 轮到游玩', 14, { c: '#4A4A55' }) + T(64, y + 70, t, 18, { w: 500 }) + T(64, y + 97, a, 14.5, { c: '#4A4A55' }) + T(64, y + 118, b, 14.5, { c: '#4A4A55' }); return svg(490, 306, one(0, '即将轮到这份登记', '这份登记当前在位置 A1，约 6 分钟后游玩。', '请回到 左侧·机台 A 附近。') + one(160, '现在轮到本人游玩', '这份登记已进入游玩位置 A，与“小雨”共同游玩。', '请前往 左侧·机台 A。')) }


// --- 1.1.4: the terminal's 加入排队 in two pages, the phone's confirm page with the machines ----
const joinTop = () => I('back',42,33,20)+T(62,33,'返回',15,{c:C.blue})+I('plus',46,87,27,C.text)+T(70,87,'加入排队',26,{w:600})+T(1247,87,'21:41',15,{a:'end'})
const joinCards = [['小雨', '♀', '单人游玩'], ['阿澈', '♂', OPEN], ['南枝', '', '每次询问'], ['Noa', '♀', OPEN], ['星野', '♂', '单人游玩'], ['北川', '♂', '需要补全玩家资料'],
  ['Luna', '♀', OPEN], ['时雨', '', '每次询问'], ['认真的小星星', '♀', OPEN], ['早睡早起的猫', '♂', '单人游玩'], ['白桃', '♀', OPEN], ['Leo', '♂', OPEN],
  ['七七', '♀', OPEN], ['晴天', '', '单人游玩'], ['Momo', '♀', OPEN], ['米粒', '♀', '每次询问'], ['阿星', '♂', OPEN], ['柚子', '', '每次询问'],
  ['Sora', '♂', OPEN], ['三三', '', OPEN], ['Coco', '♀', OPEN], ['Toto', '♀', '单人游玩'], ['阿瑶', '♂', '每次询问'], ['Zero', '', OPEN]]
const joinCard = (x, y, [n, g, l], i) => R(x, y, 209, 76, 16, C.card) + `<circle cx="${x + 37}" cy="${y + 38}" r="23" fill="${AV[i % 6]}"/>` + T(x + 37, y + 38, [...n][0], 18, { w: 600, c: '#fff', a: 'middle' }) +
  nameLine(x + 72, y + 27, n, g, 17) + T(x + 72, y + 50, l, 12, { c: l === '需要补全玩家资料' ? C.orange : C.sec })
const scanPanel = R(32, 84, 320, 544, 20, C.card) + T(56, 125, '使用移动设备扫码', 21, { w: 600 }) + R(72.5, 158.5, 239, 239, 14, C.card, C.hair) + qr(80, 166, 224, 29) +
  lines(56, 431, ['扫码后，在移动设备上选择机台和玩家资', '料，无需在终端上输入。'], 14, 22, { c: '#3A3A3C' }) +
  lines(56, 485, ['加入以后，可以在移动设备上查看队列；登', '录玩家账户后，还可以更改游玩偏好、延后', '游玩或退出排队。'], 14, 22, { c: '#3A3A3C' }) +
  T(56, 561, '已有线上登记的玩家扫码后直接完成签到。', 14, { c: '#3A3A3C' }) + T(56, 597, '放大二维码', 15, { w: 600, c: C.blue }) + I('chev', 137, 597, 14)
const joinProfiles = () => svg(1280, 720, R(0, 0, 1280, 720, 0, C.page) + joinTop() + '<g transform="translate(0 35)">' + scanPanel +
  R(376.5, 84.5, 580, 47, 14, C.card, C.line) + I('search', 400, 108, 18, C.sec) + T(418, 109, '搜索昵称、QQ 号或玩家编号', 15, { c: '#AEAEB2' }) +
  R(969.5, 84.5, 120, 47, 14, C.card, C.line) + T(985, 108, '玩家资料库', 15, { w: 600, c: C.blue }) + I('chev', 1071, 108, 14) +
  R(1102, 84, 146, 48, 14, C.soft) + I('plus', 1125, 108, 16) + T(1142, 108, '创建玩家资料', 15, { w: 600, c: C.blue }) +
  T(376, 157, '按推荐排序', 13, { w: 600, c: C.sec }) + joinCards.slice(0,20).map((p, i) => joinCard(376 + (i % 4) * 221, 177 + Math.floor(i / 4) * 88, p, i)).join('') + '</g>' + textBtn(1174,682,'创建临时登记'))
const tileJ = (x, w, name, wait, on, fast) => (on ? R(x + 1, 117, w - 2, 101, 16, '#F5F9FF', C.blue, 2) : R(x + .5, 116.5, w - 1, 102, 16, C.card, C.hair)) + T(x + 16, 142, name, 16, { w: 600 }) +
  (on ? `<circle cx="${x + w - 27}" cy="140" r="11" fill="${C.blue}"/>` + I('check', x + w - 27, 140, 14, '#fff', 2.6) : `<circle cx="${x + w - 27}" cy="140" r="10" fill="#fff" stroke="${C.faint}" stroke-width="1.5"/>`) +
  T(x + 16, 171, '新登记预计等待', 12, { c: C.ter }) + T(x + 16, 194, wait, 19, { w: 600, c: fast ? '#248A4B' : C.text })
const sumText = (x, y, parts) => `<text x="${x}" y="${(y + 14 * .36).toFixed(1)}" font-size="14" fill="${C.sec}">${parts.map(([t, b]) => b ? `<tspan font-weight="600" fill="${C.text}">${esc(t)}</tspan>` : esc(t)).join('')}</text>`
const machineOptions =
  T(376, 95, '机台', 15, { w: 600 }) + T(416, 95, '已选择上次加入的机台', 13, { c: C.ter }) +
  tileJ(376, 430, '左侧·机台 A', '约 1 小时 30 分钟', false) + tileJ(818, 430, '右侧·机台 B', '约 1 小时', true) +
  R(376.5, 232.5, 871, 79, 16, C.card, C.line) + R(392.5, 262.5, 19, 19, 6, '#fff', '#A7A7AC') + T(426, 262, '允许系统在当前机台和 左侧·机台 A 之间安排登记', 16, { w: 600 }) +
  T(426, 287, '开启后，这份登记将在符合条件时自动转至能够更早安排游玩的机台。', 13, { c: C.sec }) + `<circle cx="1210" cy="271" r="11" fill="#fff" stroke="${C.blue}" stroke-width="1.5"/>` + T(1210, 271, '?', 13, { w: 600, c: C.blue, a: 'middle' })
const joinConfirm = () => svg(1280, 720, R(0, 0, 1280, 720, 0, C.page) + joinTop() + '<g transform="translate(0 40)">' +
  R(32, 84, 320, 264, 20, C.card) + `<circle cx="192" cy="154" r="44" fill="${AV[0]}"/>` + T(192, 154, 'M', 34, { w: 600, c: '#fff', a: 'middle' }) +
  nameLine(192, 231, 'Mika', '♀', 24, 'middle') + T(192, 263, '玩家编号 123456·QQ 10001000', 13, { c: C.sec, a: 'middle' }) +
  R(108, 288, 56, 40, 10, C.soft) + T(136, 308, '编辑', 15, { w: 600, c: C.blue, a: 'middle' }) + T(181, 308, '绑定玩家账户', 15, { w: 600, c: C.blue }) +
  R(32, 362, 320, 101, 20, C.card) + T(50, 391, '默认游玩偏好', 14, { c: C.sec }) + T(334, 391, OPEN, 14, { w: 600, a: 'end' }) + L(50, 412, 334, 412, '#EEEEF0') +
  T(50, 436, '上次加入', 14, { c: C.sec }) + T(334, 436, '右侧·机台 B·昨天', 14, { w: 600, a: 'end' }) +
  machineOptions +
  T(376, 345, '本次游玩偏好', 15, { w: 600 }) + R(376.5, 365.5, 871, 65, 16, C.card, C.hair) + T(392, 389, `本次将使用“${OPEN}”。`, 14) +
  T(392, 410, '这是玩家资料中的默认游玩偏好；加入排队以后，可以在登记菜单中更改游玩偏好。', 12, { c: C.sec }) +
  '</g>' + sumText(376, 668, [['“Mika”将加入 '], ['右侧·机台 B', 1], ['，新登记预计等待 '], ['约 1 小时', 1], ['。']]) + solid(1056, 640, 192, 56, '完成并加入排队', 16))
const arrange = () => svg(920,268,R(352,68,920,268,0,C.page)+machineOptions,{x:352,y:68})
export const drawings = {
  't-join-profiles': joinProfiles(), 't-join-confirm': joinConfirm(), 't-more': more(), 't-groups': groups(),
  't-arrange': arrange(), 't-library': library(), 't-home': home(), 't-preference': preference(),
  't-preview': preview(), 't-drag': drag(), 'app-notice': noticeStatus(), 'app-turn': noticeTurn()
}
export { C, T, R, L, I, sign, qr, svg, round, AV, tileT }
