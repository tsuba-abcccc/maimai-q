// The pictures of 在手机上使用 (phone/): the website's 机厅与系统 with the 移动端 row open
// (QueueVenuePage.vue, ui.css .q-rows … .q-r-more), the player app's first screen
// (FirstUseScreens.kt WelcomeScreen), and three of iPhone's own: the share list, the sheet that
// adds the page and the home screen. iPhone's are drawn plainly, without words iOS may change
// between versions: only 添加到主屏幕 and 添加 are written out, as the website's own page says them
// (QueueInstallPage.vue). The icons are the product's files: the website's (public-site/public/
// favicon.svg, also its apple-touch-icon) and the logo (docs/branding/maimai-q-logo.svg).
import { readFileSync } from 'node:fs'
import { fileURLToPath } from 'node:url'
import { C, T, R, L, I, svg, width } from './drawings.mjs'

const W = 390
const Q = { muted: '#6E6E73', tert: '#8E8E93', line: '#E5E5EA', blueLine: '#B9D7FF', success: '#248A4B', successBg: '#EAF8EF', grey: '#F5F5F7', sheet: '#F2F2F7', bar: '#E1E1E6' }
const mid = (x, cy, s, size, o = {}) => T(x, cy, s, size, { ...o, a: 'middle' })
const inner = (path) => readFileSync(fileURLToPath(new URL(`../${path}`, import.meta.url)), 'utf8').replace(/^[\s\S]*?<svg[^>]*>/, '').replace(/<\/svg>\s*$/, '')
const WEB_ICON = inner('public-site/public/favicon.svg')
const LOGO = inner('docs/branding/maimai-q-logo.svg')
// A 1000-grid picture placed at x, y in a square of size s; the website's icon is cut to its own
// rounded corners, as the home screen shows it.
const place = (body, x, y, s) => `<svg x="${x}" y="${y}" width="${s}" height="${s}" viewBox="0 0 1000 1000">${body}</svg>`
const chevDown = (cx, cy, up) => `<path d="M${cx - 5} ${up ? cy + 2.5 : cy - 2.5}l5 ${up ? -5 : 5} 5 ${up ? 5 : -5}" fill="none" stroke="${Q.tert}" stroke-width="1.8" stroke-linecap="round" stroke-linejoin="round"/>`

// --- the website: 机厅与系统, 移动端 open ------------------------------------------------------
// .q-rows .q-r: 10 padding, a 13px name and a 14px value, a 1px line: 42 high. .q-r-more: 2 above,
// lines of 13px with 3 padding (25 each), the button 10 below them, 12 under it.
const tag = (right, cy, s, grey) => { const w = width(s, 11) + 12; return { x: right - w, svg: R(right - w, cy - 9, w, 18, 6, grey ? Q.grey : Q.successBg) + mid(right - w / 2, cy, s, 11, { w: 600, c: grey ? Q.muted : Q.success }) } }
const infoRow = (y, name, value) => T(30, y + 21, name, 13, { c: Q.muted }) + T(360, y + 21, value, 14, { w: 500, a: 'end' }) + (y === 238 ? '' : L(17, y + 42, 373, y + 42, Q.line))
function versionRow(y, name, version, o = {}) {
  const t = tag(342, y + 21, o.tag || '已是最新版本', o.grey)
  return T(16, y + 21, name, 13, { c: Q.muted }) + t.svg + (version ? T(t.x - 8, y + 21, version, 14, { w: 500, a: 'end' }) : '') + chevDown(366, y + 21, o.open) + (y === 238 ? '' : L(17, y + 42, 373, y + 42, Q.line))
}
import { version, installed } from './versions.mjs'
const venue = () => {
  const y = (n) => n + 42 // below 机厅 ID
  let s = I('back', 25, 24, 18, C.blue, 2) + T(40, 24, '返回', 15, { w: 500, c: C.blue }) + T(16, 64, '机厅与系统', 22, { w: 600 }) +
    T(16, 100, '机厅信息', 12, { w: 600, c: Q.muted }) +
    R(16.5,112,357,168,14,C.card,Q.line) + T(30,133,'当前机厅',13,{c:Q.muted}) + T(338,133,'示例机厅',14,{a:'end'}) + chevDown(353,133) + L(17,154,373,154,Q.line) + infoRow(154, '机台', '2 台') + infoRow(196, '现场终端', '在线·最后上报 21:05') + infoRow(238, '机厅 ID', 'KJ7M2QXD') +
    T(16, y(258), '版本信息', 12, { w: 600, c: Q.muted }) + T(16, y(279), '项目最新版本查询于 12/31 20:10。', 12, { c: Q.muted }) +
    versionRow(y(292), '现场终端', installed('terminal')) + versionRow(y(334), '移动端', installed('player'), { open: true })
  s += T(16, y(391), '当前版本', 13, { c: Q.muted }) + T(374, y(391), installed('player'), 13, { w: 500, a: 'end' }) +
    T(16, y(416), '项目最新版本', 13, { c: Q.muted }) + T(374, y(416), installed('player'), 13, { w: 500, a: 'end' }) +
    R(16.5, y(438.5), 357, 49, 12, C.card, Q.blueLine) + mid(195, y(463), '下载安卓移动端', 15, { w: 600, c: C.blue }) + L(16, y(500), 374, y(500), Q.line)
  s += versionRow(y(500), '服务端', version) + versionRow(y(542), '网页端', version) +
    T(16, y(608), '点按各项可查看详情，移动端安装包也可在其中下载。', 12, { c: Q.muted })
  return svg(W, 678, R(0, 0, W, 678, 0, C.card) + s)
}

// --- the player app: 第一次使用 -------------------------------------------------------------
// FullPage: the page grey, 16 gutters; the sentence has 20 more on each side, 22 characters a line
// on a phone 390 wide.
const welcome = () => svg(W, 760, R(0, 0, W, 760, 0, Q.grey) +
  place(LOGO, 151, 150, 88) + mid(195, 276, 'maimai Q', 30, { w: 600 }) +
  mid(195, 314, '查看机厅排队，在手机上管理本人的登记，并在排', 14, { c: Q.muted }) + mid(195, 334, '队期间接收提醒。', 14, { c: Q.muted }) +
  R(16, 612, 358, 52, 12, C.blue) + I('scan',103,638,20,'#fff') + mid(209, 638, '扫描现场终端上的二维码', 16, { w: 600, c: '#fff' }) +
  mid(195, 686, '现场终端显示的任意一张二维码都可以用来识别机厅。', 12, { c: Q.muted }) + mid(195, 726, '输入机厅地址', 15, { w: 500, c: C.blue }))

// --- iPhone: the share list, the sheet, the home screen ----------------------------------------
// Rows that iOS words in its own way are grey bars: the picture shows where the one row is.
const bar = (x, cy, w) => R(x, cy - 5, w, 10, 5, Q.bar)
const plusSquare = (cx, cy) => `<g transform="translate(${cx - 11} ${cy - 11}) scale(${22 / 24})" fill="none" stroke="${C.text}" stroke-width="1.7" stroke-linecap="round" stroke-linejoin="round"><path d="M6 3h12a3 3 0 0 1 3 3v12a3 3 0 0 1-3 3H6a3 3 0 0 1-3-3V6a3 3 0 0 1 3-3zM12 8v8M8 12h8"/></g>`
const otherRow = (y, w, last) => bar(32, y + 24, w) + R(344, y + 15, 18, 18, 5, Q.bar) + (last ? '' : L(32, y + 48, 358, y + 48, Q.line))
const share = () => svg(W, 380, `<path d="M0 380V20a20 20 0 0 1 20-20h350a20 20 0 0 1 20 20v360z" fill="${Q.sheet}"/>` + R(177, 7, 36, 5, 2.5, '#C7C7CC') +
  place(WEB_ICON, 20, 26, 48) + T(80, 40, '排队登记 · maimai Q', 15, { w: 600 }) + T(80, 61, 'queue.example.com', 13, { c: Q.muted }) +
  `<circle cx="354" cy="44" r="15" fill="${Q.bar}"/>` + I('close', 354, 44, 13, Q.muted, 2.4) +
  R(16, 96, 358, 96, 12, C.card) + otherRow(96, 64) + otherRow(144, 96, true) +
  R(16, 208, 358, 144, 12, C.card) + otherRow(208, 80) +
  T(32, 280, '添加到主屏幕', 16) + plusSquare(353, 280) + L(32, 304, 358, 304, Q.line) + otherRow(304, 56, true))
const add = () => svg(W, 190, `<path d="M0 190V20a20 20 0 0 1 20-20h350a20 20 0 0 1 20 20v170z" fill="${Q.sheet}"/>` +
  T(20, 34, '取消', 16, { c: C.blue }) + mid(195, 34, '添加到主屏幕', 16, { w: 600 }) + T(370, 34, '添加', 16, { w: 600, c: C.blue, a: 'end' }) +
  R(16, 70, 358, 96, 12, C.card) + place(WEB_ICON, 32, 88, 60) + T(108, 104, 'maimai Q', 16) + L(108, 124, 358, 124, Q.line) +
  `<circle cx="346" cy="104" r="8" fill="#C7C7CC"/>` + I('close', 346, 104, 9, '#fff', 2.6) + T(108, 146, 'queue.example.com', 13, { c: Q.muted }))
// Four columns of 62 on 390: 28.4 between. Other apps are left without names.
const appAt = (col, y, fill) => R(28.4 + col * 90.4, y, 62, 62, 14, fill || 'rgba(255,255,255,.42)') + (fill ? '' : R(28.4 + col * 90.4 + 12, y + 72, 38, 8, 4, 'rgba(255,255,255,.5)'))
const home = () => svg(W, 330, `<defs><linearGradient id="wall" x1="0" y1="0" x2=".7" y2="1"><stop offset="0" stop-color="#6E8FE0"/><stop offset="1" stop-color="#9A7CD6"/></linearGradient></defs>` +
  R(0, 0, W, 330, 0, 'url(#wall)') +
  [0, 1, 2, 3].map((c) => appAt(c, 28)).join('') + appAt(0, 128) + appAt(2, 128) + appAt(3, 128) +
  `<clipPath id="ic"><rect x="118.8" y="128" width="62" height="62" rx="14"/></clipPath><g clip-path="url(#ic)">${place(WEB_ICON, 118.8, 128, 62)}</g>` +
  mid(149.8, 204, 'maimai Q', 12, { w: 500, c: '#fff' }) +
  R(12, 236, 366, 84, 28, 'rgba(255,255,255,.3)') + [0, 1, 2, 3].map((c) => R(28.4 + c * 90.4, 247, 62, 62, 14, 'rgba(255,255,255,.42)')).join(''))

export const drawings = { 'ph-venue': venue(), 'ph-welcome': welcome(), 'ph-share': share(), 'ph-add': add(), 'ph-home': home() }
