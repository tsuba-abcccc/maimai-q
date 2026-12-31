// The covers of the articles: one picture per article, 331 × 190, each showing only the one thing the
// article is about, at a size that can be read on the card. Drawn with the same parts as the screens.
import { C, T, R, L, I, qr, round, AV, width } from './drawings.mjs'

const W = 331, H = 190
const cover = (body) => `<svg xmlns="http://www.w3.org/2000/svg" viewBox="0 0 ${W} ${H}" width="${W}" height="${H}" font-family="-apple-system,BlinkMacSystemFont,'PingFang SC','Segoe UI','Noto Sans SC',sans-serif">${R(0, 0, W, H, 0, C.pos)}${body}</svg>`
const card = (x, y, w, h, o = {}) => R(x + .5, y + .5, w - 1, h - 1, o.r || 14, o.fill || C.card, o.line || C.line)
const mid = (x, cy, s, size, o = {}) => T(x, cy, s, size, { ...o, a: 'middle' })
const reg = (x, y, w, name, state, o = {}) => R(x + .5, y + .5, w - 1, 55, 12, o.fill || C.card, o.line || C.line) + T(x + 12, y + 21, name, 14, { w: 500, c: o.c }) + T(x + 12, y + 40, state, 11, { c: o.sc || C.sec })
const place = (x, y, w, title, tiles, o = {}) => R(x + .5, y + .5, w - 1, 95, 16, o.play ? C.soft : C.card, o.play ? C.play : C.line) + T(x + 12, y + 18, title, 11, { w: 600, c: o.play ? C.blue : C.sec }) + tiles.map((t, i) => { const tw = (w - 16 - 8 * (tiles.length - 1)) / tiles.length; return reg(x + 8 + i * (tw + 8), y + 32, tw, t[0], t[1], { fill: o.play ? '#fff' : C.pos, line: 'none', ...t[2] }) }).join('')
const arrow = (cx, cy, c = C.ter) => `<path d="M${cx - 9} ${cy}h17M${cx + 2} ${cy - 6}l6 6-6 6" fill="none" stroke="${c}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>`
const disc = (cx, cy, r, name, fill) => `<circle cx="${cx}" cy="${cy}" r="${r}" fill="${fill}"/>` + mid(cx, cy, name, r * .8, { w: 600, c: '#fff' })
const button = (x, y, w, s) => R(x, y, w, 40, 12, C.blue) + mid(x + w / 2, y + 20, s, 14, { w: 600, c: '#fff' })
const pill = (x, cy, s, c, bg) => R(x, cy - 10, width(s, 11) + 16, 20, 10, bg) + T(x + 8, cy, s, 11, { w: 600, c })
const ops = (x, y, gap) => ['pref', 'transfer', 'postpone'].map((n, i) => round(x + i * gap, y, 20, n, '', { size: 19 })).join('') + round(x + 3 * gap, y, 20, 'leave', '', { red: true, size: 19 })
const code = (x, y, size) => card(x, y, size, size, { r: 12 }) + qr(x + 12, y + 12, size - 24)
const OPEN = '允许他人加入'

const bell = (cx, cy) => `<path d="M${cx - 9} ${cy + 6}h18c-2-2-3-4-3-9a6 6 0 0 0-12 0c0 5-1 7-3 9zM${cx - 2.5} ${cy + 10}a2.6 2.6 0 0 0 5 0" fill="none" stroke="${C.blue}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>`
export const covers = {
  'theme-color': card(38, 27, 255, 136) + T(60, 58, '主题色', 17, { w: 600 }) + [C.blue, '#13856f', '#8557c3', '#c15a34'].map((c,i) => R(60+i*55, 90, 40, 40, 20, c)).join(''),
  'web-reminders': ['即将轮到', '签到时限将到'].map((t,i) => card(37, 27+i*72, 257, 62) + bell(70, 57+i*72) + T(98, 58+i*72, t, 16, { w: 600 })).join(''),
  'web-registration': card(40, 22, 251, 146) + T(60, 51, '我的登记', 16, { w: 600 }) + ops(79, 106, 58),
  'claim-registration': reg(22, 67, 124, '临时登记', '位置 2') + arrow(165, 95, C.blue) + reg(185, 67, 124, 'Mika', '位置 2', { fill: C.soft }),
  'check-in-after-skip': card(42, 35, 247, 120) + T(63, 65, '第一次轮空', 16, { w: 600 }) + T(63, 120, '移至队尾，仍可签到', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'profile-confirm': code(26, 41, 108) + arrow(156, 95, C.blue) + card(180, 41, 126, 108) + mid(243, 69, '编辑资料', 15) + button(194, 92, 98, '确认'),
  'on-site-confirm': card(42, 35, 247, 120) + T(63, 65, '使用移动设备操作队列', 16, { w: 600 }) + T(63, 120, '已在现场确认', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'restore-queue': card(35, 19, 261, 152) + ['结束本轮', '移除登记', '移除登记'].map((t,i) => T(56, 53+i*42, '19:0'+i, 13, { c:C.sec }) + T(119, 53+i*42, t, 15, { c:i ? C.sec : C.blue })).join('') + arrow(254, 53, C.blue),
  'immediate-check-in': card(42, 35, 247, 120) + T(63, 65, '创建线上登记', 16, { w: 600 }) + T(63, 120, '扫码签到', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'web-scanner': code(34, 35, 120) + I('scan', 231, 79, 34, C.blue) + mid(231, 125, '扫码', 16, { w: 600 }),
  'check-in-result': card(42, 35, 247, 120) + T(63, 65, '扫码签到', 16, { w: 600 }) + T(63, 120, '等待现场终端处理', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'create-profile-code': card(41, 28, 249, 134) + mid(165, 53, '创建玩家资料', 15, { w:600 }) + qr(129, 73, 72),
  'test-session': card(42, 35, 247, 120) + T(63, 65, '现场正在测试', 16, { w: 600 }) + T(63, 120, '操作不会保留', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'same-name': ['102036', '208145'].map((n,i) => reg(30+i*143, 67, 128, 'Mika', n)).join(''),
  'wide-screen': card(20, 20, 291, 150) + [0,1].map(i => place(31+140*i, 47, 129, '机台 '+(i+1), [[i?'Rin':'Mika','单人游玩']])).join(''),
  'delete-profile': card(42, 35, 247, 120) + T(63, 65, '删除玩家资料', 16, { w: 600 }) + T(63, 120, '同时删除绑定的账户', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'find-profile': card(40, 18, 251, 154) + T(62, 47, '搜索昵称', 13, { c:C.sec }) + ['Mika','Mika07'].map((n,i) => T(62, 89+43*i,n,17,{w:600,c:i?C.sec:C.blue})).join(''),
  'edit-profile': card(42, 35, 247, 120) + T(63, 65, '玩家资料库', 16, { w: 600 }) + T(63, 120, '查看资料详情', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'sign-in-again': card(42, 35, 247, 120) + T(63, 65, '登录已失效', 16, { w: 600 }) + T(63, 120, '请重新登录', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'latest-results': card(42, 35, 247, 120) + T(63, 65, '我的排队', 16, { w: 600 }) + T(63, 120, '刷新最新状态', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'my-registration': place(48, 47, 235, '位置 1', [['Mika','单人游玩']]),
  'complete-qq': card(42, 35, 247, 120) + T(63, 65, '玩家资料', 16, { w: 600 }) + T(63, 120, '请在现场终端补全 QQ 号', 14, { c: C.blue }) + L(63, 92, 268, 92, C.line),
  'waiting-order': [34, 181].map((x, i) => reg(x, 32, 116, i ? 'Rin' : 'Mika', '第 1 位', { fill: C.soft }) + reg(x, 101, 116, i ? 'Mika' : 'Rin', '第 2 位')).join('') + arrow(165, 95, C.blue),
  'multi-venue': card(22, 38, 120, 112) + T(82, 68, '机厅 A', 16, { w: 600, a: 'middle' }) + T(82, 96, '队列与日志', 11, { c: C.sec, a: 'middle' }) + T(82, 120, '机厅 ID  ABC12345', 9.5, { c: C.ter, a: 'middle' }) +
    card(189, 38, 120, 112) + T(249, 68, '机厅 B', 16, { w: 600, a: 'middle' }) + T(249, 96, '队列与日志', 11, { c: C.sec, a: 'middle' }) + T(249, 120, '机厅 ID  EFG67890', 9.5, { c: C.ter, a: 'middle' }) +
    R(139, 78, 53, 32, 10, C.soft) + T(165.5, 94, '服务端', 11, { w: 600, c: C.blue, a: 'middle' }) + `<path d="M142 94h-10M189 94h10" stroke="${C.blue}" stroke-width="2" stroke-linecap="round"/>`,
  notifications: card(36, 30, 259, 62) + R(48, 43, 36, 36, 12, C.soft) + bell(66, 61) + T(98, 51, '即将轮到这份登记', 14, { w: 600 }) + T(98, 72, '约 6 分钟后游玩', 11.5, { c: C.sec }) + card(36, 100, 259, 62) + R(48, 113, 36, 36, 12, C.soft) + bell(66, 131) + T(98, 121, '现在轮到本人游玩', 14, { w: 600 }) + T(98, 142, '请前往 左侧·机台 A', 11.5, { c: C.sec }),
  'recommended-order': ['Mika', 'Rin', 'Kai'].map((n, i) => card(54, 26 + i * 47, 223, 42) + disc(80, 47 + i * 47, 13, n[0], AV[i]) + T(104, 47 + i * 47, n, 14, { w: 600 }) + mid(254, 47 + i * 47, String(i + 1), 13, { w: 600, c: i ? C.ter : C.blue })).join(''),
  'synced-settings': card(28, 46, 112, 98) + R(62, 64, 44, 32, 5, 'none', C.blue, 2) + mid(84, 121, '现场终端', 13, { w: 600 }) + `<path d="M152 88h27M172 82l7 6-7 6M179 106h-27M159 100l-7 6 7 6" fill="none" stroke="${C.blue}" stroke-width="2" stroke-linecap="round" stroke-linejoin="round"/>` + card(191, 46, 112, 98) + R(227, 62, 40, 15, 4, 'none', C.blue, 2) + R(227, 81, 40, 15, 4, 'none', C.blue, 2) + mid(247, 121, '服务端', 13, { w: 600 }),
  'mobile-app': card(82, 22, 168, 190, { r: 24 }) + T(98, 51, '我的排队', 10.5, { w: 600, c: C.sec }) + T(98, 72, 'Mika', 16, { w: 600 }) + T(98, 97, '约 24 分钟后游玩', 14, { w: 600, c: C.blue }) + T(98, 118, `位置 A2 · ${OPEN}`, 11, { c: C.sec }) + L(82, 134, 250, 134) + ops(109, 162, 38),
  // 1.1.4: the profile first, then the machine already selected (the one joined last).
  'join-two-pages': card(18, 61, 136, 68) + disc(46, 95, 17, 'M', AV[0]) + T(72, 88, 'Mika', 15, { w: 600 }) + T(72, 108, OPEN, 10.5, { c: C.sec }) +
    arrow(172, 95, C.blue) +
    R(189, 38, 118, 114, 14, '#F5F9FF', C.blue, 2) + T(201, 62, '右侧·机台 B', 13, { w: 600 }) + `<circle cx="290" cy="61" r="9" fill="${C.blue}"/>` + I('check', 290, 61, 11, '#fff', 2.6) +
    T(201, 88, '新登记预计等待', 10, { c: C.ter }) + T(201, 108, '约 23 分钟', 15, { w: 600 }) + T(201, 132, '上次加入的机台', 10, { c: C.blue }),
  'scan-to-join': code(36, 43, 104) + arrow(172, 95, C.blue) + reg(204, 67, 100, 'Mika', OPEN, { fill: '#EAF8EF', line: '#8CCBA3' }),
  'scan-check-in': reg(22, 67, 122, 'Mika', '线上登记·待签到', { fill: C.tealbg, line: '#A9D9CF', sc: C.teal }) + `<circle cx="166" cy="95" r="17" fill="${C.teal}"/>` + I('check', 166, 95, 18, '#fff', 2.6) + reg(188, 67, 122, 'Mika', OPEN),
  'player-account': card(62, 30, 207, 130) + disc(105, 78, 24, 'M', '#5A677D') + T(142, 68, 'Mika', 17, { w: 600 }) + T(142, 90, '玩家编号 123456', 11.5, { c: C.sec }) + L(62, 118, 269, 118) + T(80, 139, '玩家账户', 12.5) + pill(205, 139, '已登录', C.blue, C.soft),
  versions: card(36, 28, 260, 134) + [['现场终端', '1.1.0'], ['移动端', '1.1.0'], ['网页端', '1.1.0']].map(([n, v], i) => { const cy = 50 + i * 45; return (i ? L(50, cy - 22, 282, cy - 22) : '') + T(52, cy, n, 13.5, { w: 600 }) + T(134, cy, v, 12, { c: C.sec }) + pill(190, cy, '已是最新版本', '#248A4B', '#EAF8EF') }).join(''),
  'registration-menu': card(18, 38, 295, 114, { r: 18 }) + [['pref', '更改偏好'], ['transfer', '转至'], ['postpone', '延后']].map(([n, s], i) => round(57 + i * 72, 85, 25, n, s, { size: 24, font: 12 })).join('') + round(273, 85, 25, 'leave', '退出', { size: 24, font: 12, red: true }),
  'registration-log': card(30, 24, 271, 142) + [['将暂缓一次', '21:44'], ['游玩偏好已更改', '21:44'], ['登记已创建', '21:43']].map(([s, t], i) => { const cy = 48 + i * 47; return (i < 2 ? L(54, cy + 8, 54, cy + 40, C.line) : '') + `<circle cx="54" cy="${cy}" r="5" fill="${i ? C.line : C.blue}"/>` + T(74, cy, s, 14, { w: i ? 400 : 600 }) + T(284, cy, t, 12, { c: C.ter, a: 'end' }) }).join(''),
  'terminal-update': card(48, 30, 235, 130) + T(66, 56, '应用详情', 16, { w: 600 }) + T(66, 84, '发现新版本 1.1.0。', 13, { c: C.sec }) + button(66, 106, 199, '下载更新'),
  'paired-machines': place(22, 47, 122, '位置 A7', [['Rin', OPEN]]) + arrow(166, 95, C.blue) + place(188, 47, 122, '位置 B2', [['Rin', '预览', { fill: C.grey, c: C.ter, sc: C.ter }]]),
  'solo-pass': place(16, 47, 200, '第 1 轮', [['A', OPEN], ['C', OPEN]], { play: true }) + place(226, 47, 90, '第 2 轮', [['B', '单人游玩']]),
  postpone: ['暂缓一次', '轮空一次', '暂时离开'].map((s, i) => card(22 + i * 98, 41, 92, 108) + round(68 + i * 98, 80, 22, 'postpone', '', { size: 21 }) + mid(68 + i * 98, 124, s, 14, { w: 600 })).join(''),
  'wait-estimate': card(48, 32, 235, 126) + T(68, 60, '位置 A2', 13, { w: 600, c: C.sec }) + T(68, 91, '约 24 分钟后游玩', 20, { w: 600, c: C.blue }) + R(68, 124, 195, 6, 3, C.hair) + R(68, 124, 124, 6, 3, C.blue),
  'fixed-pair': R(36.5, 47.5, 258, 95, 16, C.card, C.line) + T(48, 65, '位置 B1', 11, { w: 600, c: C.sec }) + reg(44, 79, 96, 'Rin', '固定组合', { fill: C.pos, line: 'none' }) + reg(191, 79, 96, 'Mika', '固定组合', { fill: C.pos, line: 'none' }) + `<circle cx="165.500" cy="107" r="18" fill="${C.soft}"/>` + I('pair', 165.5, 107, 18),
  'profile-library': [['Mika', OPEN], ['Rin', '单人游玩'], ['Kai', '每次询问'], ['Noa', OPEN]].map(([n, s], i) => { const x = 22 + (i % 2) * 148, y = 30 + Math.floor(i / 2) * 68; return card(x, y, 139, 60) + disc(x + 30, y + 30, 18, n[0], AV[i]) + T(x + 57, y + 21, n, 14, { w: 600 }) + T(x + 57, y + 41, s, 10.5, { c: C.sec }) }).join(''),
  redesign: card(18, 24, 295, 142) + T(34, 48, '左侧·', 14, { c: C.sec }) + T(75, 48, '机台 A', 14, { w: 600 }) + R(233, 34, 66, 28, 9, C.blue) + mid(266, 48, '结束本轮', 11.5, { w: 600, c: '#fff' }) + [[30, 88, '游玩位置 A', ['小雨'], true], [124, 118, '位置 A1', ['Rin', 'Kai']], [248, 54, '位置 A2', ['Mika']]].map(([x, w, t, n, play]) => R(x + .5, 74.5, w - 1, 79, 12, play ? C.soft : C.pos, play ? C.play : C.line) + T(x + 9, 89, t, 10, { w: 600, c: play ? C.blue : C.sec }) + n.map((s, i) => { const tw = (w - 12 - 6 * (n.length - 1)) / n.length, tx = x + 6 + i * (tw + 6); return R(tx, 102, tw, 44, 9, '#fff') + T(tx + 8, 124, s, 12.5, { w: 500 }) }).join('')).join(''),
  'scan-create': code(36, 43, 104) + arrow(172, 95, C.blue) + card(204, 52, 100, 86) + disc(254, 84, 18, 'M', AV[0]) + mid(254, 120, '玩家账户', 13, { w: 600 }),
  avatar: [['M', AV[0]], ['雨', AV[2]], ['K', AV[1]]].map(([n, f], i) => disc(78 + i * 88, 88, 34, n, f)).join('') + `<circle cx="104" cy="114" r="13" fill="${C.blue}" stroke="#fff" stroke-width="3"/>` + I('plus', 104, 114, 14, '#fff', 2.4) + ['Mika', '小雨', 'Kai'].map((n, i) => mid(78 + i * 88, 146, n, 13, { w: 500 })).join(''),
  management: card(72, 22, 188, 190, { r: 24 }) + T(90, 49, 'maimai Q 管理端', 15, { w: 600 }) + R(84, 68, 164, 50, 12, C.soft) + T(96, 84, '游玩位置 A', 10.5, { w: 600, c: C.blue }) + T(96, 103, '小雨', 14, { w: 500 }) + R(84, 126, 164, 50, 12, C.pos) + T(96, 142, '位置 A1', 10.5, { w: 600, c: C.sec }) + T(96, 161, 'Rin', 14, { w: 500 }),
  'web-account': card(48, 26, 235, 138, { fill: '#F0F5FE', line: '#A8C8F5' }) + T(66, 49, '我的排队', 11, { w: 600, c: C.sec }) + T(66, 72, 'Mika', 17, { w: 600 }) + pill(212, 72, '已登录', C.blue, '#E3EDFC') + L(48, 92, 283, 92, '#CFE0F8') + ops(90, 128, 50),
  'player-number': card(62, 40, 207, 110) + disc(104, 95, 24, 'M', AV[0]) + T(142, 76, 'Mika', 15, { w: 600 }) + T(142, 98, '玩家编号', 11, { c: C.sec }) + T(142, 121, '123456', 19, { w: 600, c: C.blue }),
  local: R(60, 30, 211, 130, 14, C.text) + R(67, 37, 197, 116, 8, C.page) + T(80, 56, '排队登记', 13, { w: 600 }) + R(207, 46, 46, 20, 7, C.blue) + mid(230, 56, '加入', 10.5, { w: 600, c: '#fff' }) + R(80, 76, 84, 64, 10, C.soft) + T(89, 90, '游玩位置 A', 10, { w: 600, c: C.blue }) + R(86, 102, 72, 32, 8, '#fff') + T(94, 118, '小雨', 12, { w: 500 }) + R(170, 76, 84, 64, 10, C.card) + T(179, 90, '位置 A1', 10, { w: 600, c: C.sec }) + R(176, 102, 72, 32, 8, C.pos) + T(184, 118, 'Rin', 12, { w: 500 }),
  // 1.2.0: the website's 我的排队 card, and the buttons that name what they change.
  'website-redraw': '<g transform="translate(0 8)">' + R(24.5, 26.5, 282, 70, 14, C.soft, '#B9D7FF') + T(40, 45, '我的排队', 10.5, { w: 500, c: C.blue }) + T(40, 68, 'Mika', 16, { w: 600 }) + T(286, 50, '约 9 分钟后游玩', 14, { w: 600, c: C.blue, a: 'end' }) + T(286, 70, '右侧·机台 B·位置 B1', 11, { c: C.sec, a: 'end' }) +
    round(64, 128, 20, 'pref', '', { size: 19 }) + round(136, 128, 20, 'transfer', '', { size: 19 }) + round(208, 128, 20, 'postpone', '', { size: 19 }) + round(280, 128, 20, 'leave', '', { red: true, size: 19 }) + '</g>',
  // 1.2.0: the website on the home screen, and a push of the queue.
  'home-screen-push': R(34, 50, 70, 70, 16, C.blue) + `<circle cx="66" cy="83" r="21" fill="none" stroke="#fff" stroke-opacity=".9" stroke-width="7" stroke-dasharray="6 3"/><circle cx="66" cy="83" r="7" fill="#FFD34D"/><circle cx="88" cy="105" r="5" fill="#fff"/>` + mid(69, 138, 'maimai Q', 12, { w: 600 }) +
    card(124, 58, 186, 68) + T(138, 77, 'maimai Q', 10.5, { w: 600, c: C.sec }) + T(138, 98, '现在轮到本人游玩', 14, { w: 600 }) + T(138, 116, '右侧·机台 B·游玩位置 B', 11, { c: C.sec }),
  // 1.2.0: the player app offers a newer version.
  'app-update': card(48, 30, 235, 130) + T(66, 58, '发现新版本 1.2.1', 16, { w: 600 }) + T(66, 84, '登记不受影响。', 12.5, { c: C.sec }) + button(66, 104, 199, '下载更新'),
  // 1.4.0: 结束本轮 on a player's phone (the round phone of a player's operation on the terminal).
  'operate-queue': card(48, 26, 235, 138) + T(66, 52, '游玩位置 A', 14, { w: 600 }) + T(66, 74, '已游玩 24 分钟', 11.5, { c: C.sec }) +
    `<circle cx="257" cy="56" r="14" fill="#248A4B"/>` + R(251.5, 46.5, 11, 19, 2.4, '#fff') + R(253.5, 49.5, 7, 12, .8, '#248A4B') +
    R(66, 96, 199, 46, 12, C.blue) + I('end', 132, 119, 17, '#fff') + T(148, 119, '结束本轮', 14.5, { w: 600, c: '#fff' }),
  // 1.4.0: the terminal shows a code, the player confirms on the phone.
  'scan-confirm': code(36, 43, 104) + arrow(172, 95, C.blue) + card(204, 52, 100, 86) + `<circle cx="254" cy="84" r="17" fill="${C.blue}"/>` + I('check', 254, 84, 18, '#fff', 2.6) + mid(254, 120, '确认', 13, { w: 600 }),
  // 1.4.0: a profile without an account, kept on this device.
  'remembered-profile': card(48, 30, 235, 130) + disc(86, 68, 21, '北', AV[1]) + T(118, 59, '北川', 15, { w: 600 }) + T(118, 79, '玩家编号 451907', 11, { c: C.sec }) +
    R(66, 106, 199, 38, 11, C.blue) + mid(165.5, 125, '在此设备上记住这份资料', 12.5, { w: 600, c: '#fff' }),
  // 1.4.0: an entry of the operation log opened: the positions just after it.
  'operation-log': [[33, '游玩位置 B', 'Noa', '允许他人加入', 'play'], [81, '位置 B1', 'Yuki', '单人游玩'], [129, '位置 B2', '北川', '未到场 1 次', 'noshow']].map(([y, label, name, state, k]) =>
    R(36.5, y + .5, 258, 39, 10, k === 'play' ? C.soft : C.pos, k === 'play' ? C.softline : C.line) + T(46, y + 20, label, 10.5, { w: 600, c: k === 'play' ? C.blue : C.sec }) +
    R(122, y + 3, 168, 34, 8, k === 'noshow' ? '#FFEFEE' : '#fff') + T(130, y + 13.5, name, 12, { w: 500 }) + T(130, y + 28, state, 9.5, { w: k === 'noshow' ? 500 : 400, c: k === 'noshow' ? '#C9342C' : C.sec })).join(''),
  // 1.4.0: the website's home page: the big scan button, 加入排队 and 操作日志 under it.
  'web-home': R(30, 40, 271, 52, 14, C.blue) + I('scan', 92, 66, 19, '#fff') + T(108, 66, '扫描终端上的二维码', 15, { w: 600, c: '#fff' }) +
    R(30.5, 102.5, 130, 43, 12, '#E8F7F4', '#BFE6DF') + I('plus', 71, 124, 14, '#087F73', 2.2) + T(82, 124, '加入排队', 13, { w: 600, c: '#087F73' }) +
    R(170, 102, 131, 44, 12, C.soft) + I('log', 212, 124, 14, C.blue) + T(223, 124, '操作日志', 13, { w: 600, c: C.blue }),
  // 1.4.0: 调整等待顺序 by single registration in the management app; a fixed pair moves as one row.
  'management-reorder': card(48, 16, 235, 158) + [[30, '1', 'Rin'], [76, '2、3', 'Mika·Kai'], [122, '4', 'Noa']].map(([y, n, name], i) =>
    R(60.5, y + .5, 210, 37, 10, '#fff', i === 1 ? C.blue : C.line, i === 1 ? 1.5 : 1) + T(72, y + 19, n, 12, { w: 600, c: i === 1 ? C.blue : C.ter }) + T(108, y + 19, name, 13.5, { w: 500 }) + T(256, y + 19, '≡', 15, { c: C.ter, a: 'end' })).join(''),
  groups: R(22, 56, 287, 78, 18, '#E8E8ED') + R(27, 61, 136, 68, 14, C.card) + mid(95, 84, '1F', 18, { w: 600 }) + mid(95, 110, '机台 A、B', 12, { c: C.sec }) + mid(236, 84, '2F', 18, { w: 600, c: C.sec }) + mid(236, 110, '机台 C、D', 12, { c: C.sec })
}
for (const name of Object.keys(covers)) covers[name] = cover(covers[name])
