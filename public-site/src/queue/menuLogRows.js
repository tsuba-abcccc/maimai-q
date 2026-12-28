// The log rows of a registration's menu, as on the terminal and the phone (MenuParts.kt
// menuLogRows; 2026-12-22): at most four rows, newest first, how the registration came always
// last; any row opens the whole log.

import { logOperationIcon } from './queueSnapshot.js'

const JOIN_TITLES = new Set(['加入排队', '线上加入排队', '批量创建临时登记'])
const IMPORTANT_TITLES = new Set([
  '签到', '自动轮空一次', '调整等待顺序', '撤回至等待顺序', '补入至游玩位置', '推进至指定等待位置',
  '组成固定组合', '解除固定组合', '更改固定组合', '认领登记'
])

/**
 * Always shown: how the registration came (加入排队 and its kinds) and the latest 结束本轮. Shown
 * when there is room, newest first: what changed its place, its way of playing or where it goes.
 * Hidden: what the menu already says (states, preference, nickname), timers and counters.
 */
export function menuLogKind(title) {
  const shown = String(title || '')
  if (JOIN_TITLES.has(shown)) return 'JOIN'
  if (shown === '结束本轮' || shown === '仅结束本轮') return 'END'
  if (IMPORTANT_TITLES.has(shown) || shown.startsWith('记录未到场') || shown.startsWith('转至') ||
    shown.startsWith('自动转至') || shown.startsWith('回到')) return 'IMPORTANT'
  return 'HIDDEN'
}

/**
 * [items] is the registration's whole log, newest first, each { title, clock, icon, time }. Returns
 * the rows to show, each { item, gapAbove }: gapAbove where hidden entries lie between it and the
 * row above (a dashed line).
 */
export function menuLogRows(items, maxRows = 4) {
  const kinds = items.map((item) => menuLogKind(item.title))
  let join = -1
  kinds.forEach((kind, index) => { if (kind === 'JOIN') join = index })
  const end = kinds.indexOf('END')
  const fixed = [join, end].filter((index) => index >= 0)
  const room = Math.max(0, maxRows - fixed.length)
  const others = kinds.map((kind, index) => (kind === 'IMPORTANT' ? index : -1)).filter((index) => index >= 0).slice(0, room)
  let chosen = [...fixed, ...others].sort((a, b) => a - b)
  // With none of those kinds (the join entry dropped by the entry limit, say), the newest entry
  // stands in, so that the whole log can still be reached from the menu.
  if (!chosen.length && items.length) chosen = [0]
  return chosen.map((index, n) => ({ item: items[index], gapAbove: n > 0 && index - chosen[n - 1] > 1 }))
}

/**
 * When an entry of the menu's log happened, one time only (maintainer 2026-12-27: “时间和几分钟前不再
 * 堆叠显示，只显示一个”): how long ago within half an hour, the clock time for an older one.
 */
export function menuLogTime(item, now) {
  return menuLogAgo(item.time, now) || item.clock
}

/** 刚刚 or N 分钟前 within half an hour; nothing after that. */
export function menuLogAgo(time, now) {
  if (time === null || time === undefined || Number.isNaN(time)) return ''
  const difference = Math.max(0, now - time)
  if (difference < 60_000) return '刚刚'
  if (difference <= 30 * 60_000) return `${Math.floor(difference / 60_000)} 分钟前`
  return ''
}

const POSTPONE_TITLES = new Set([
  '暂缓一次', '轮空一次', '暂时离开', '取消暂缓一次', '取消轮空一次', '取消暂时离开', '自动轮空一次',
  '自动解除暂缓一次', '更改延后游玩'
])

const TITLE_OPERATIONS = {
  结束本轮: 'END_ROUND',
  仅结束本轮: 'END_ROUND',
  进入游玩位置: 'ENTER_PLAYING',
  签到: 'CHECK_IN',
  转至其他机台: 'TRANSFER',
  更改游玩偏好: 'CHANGE_PREFERENCE',
  更改两台机台之间的安排: 'CHANGE_PREFERENCE',
  组成固定组合: 'FORM_PAIR',
  更改固定组合: 'FORM_PAIR',
  解除固定组合: 'DISSOLVE_PAIR',
  退出排队: 'LEAVE_QUEUE',
  移除登记: 'REMOVE_REGISTRATION',
  移除本轮登记: 'REMOVE_REGISTRATION',
  自动移除登记: 'REMOVE_REGISTRATION',
  撤回至等待顺序: 'RETURN_TO_WAITING',
  补入至游玩位置: 'MOVE_INTO_PLAYING',
  推进至指定等待位置: 'ADVANCE_TO_POSITION',
  加入排队: 'REGISTRATION_ADDED',
  批量创建临时登记: 'REGISTRATION_ADDED',
  线上加入排队: 'ONLINE_REGISTRATION_ADDED'
}

/**
 * The operation an entry written before 1.4.0 names by its title (it kept no operation), as on the
 * terminal (AuditLogVisuals.kt) and the phone (maintainer 2026-12-22: “注意登记日志的icon”).
 */
export function logTitleOperation(title) {
  const text = String(title || '')
  // Entries before 1.4.0 began with the machine: “左侧·机台 A：结束本轮”.
  const bare = (text.includes('：') ? text.slice(text.indexOf('：') + 1) : text).trim()
  if (TITLE_OPERATIONS[bare]) return TITLE_OPERATIONS[bare]
  if (POSTPONE_TITLES.has(bare)) return 'POSTPONE'
  if (/^(转至|自动转至|回到|可能自动转至) /.test(bare)) return 'TRANSFER'
  if (bare.startsWith('记录未到场')) return 'NO_SHOW'
  return null
}

/**
 * The icon's name of a log entry: its operation's, else (an entry written before 1.4.0, or an
 * operation without an icon of its own) the one its title names; null for none.
 */
export function logEntryIconName(entry) {
  const operation = logOperationIcon(entry.operation) || logOperationIcon(logTitleOperation(entry.title))
  return operation ? operation.toLowerCase().replace(/_/g, '-') : null
}
