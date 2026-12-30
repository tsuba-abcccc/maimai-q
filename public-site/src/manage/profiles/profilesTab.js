// 玩家资料库 of the web management console, a port of ManagementProfilesTab.kt (plan
// docs/plans/management-redesign-2026-12.md, 三 玩家资料库; mockups m_profiles, m_profile_page, C4,
// C5): one row a profile with a search at the top; a profile opens on a full page laid out as the
// player app's 玩家资料, and every row of it opens its own page that saves only that change. Each
// change goes to the terminal (track), except 修改密码 and 在所有设备上退出登录, which the server
// does itself (direct).
import * as api from '../api.js'
import { back, state, track } from '../store.js'
import { VENUE_ZONE } from '../logs/rollback.js'

/** Field names of the page { kind: 'profileField', profileId, field }. */
export const PROFILE_FIELD_NICKNAME = 'nickname'
export const PROFILE_FIELD_QQ = 'qq'
export const PROFILE_FIELD_PREFERENCE = 'preference'
export const PROFILE_FIELD_PASSWORD = 'password'

export const PROFILE_EDIT_OPERATION = '编辑玩家资料'
export const PROFILE_EDITED = '玩家资料已修改。'

/** The terminal's CURRENT_PLAYER_PROFILE_SETUP_VERSION. */
const CURRENT_PLAYER_PROFILE_SETUP_VERSION = 1

export const QQ_TAKEN = '这个 QQ 已绑定另一份玩家资料。'
export const QQ_ONLY_IN_PLAYER_ACCOUNT = '这份资料已绑定玩家账户，QQ 号只能由玩家在移动设备上登录玩家账户后修改。'
const QQ_FORMAT = 'QQ 号应为 5 至 12 位数字。'

/**
 * [profiles] in the order the list was read with ([order], ids), as the terminal's
 * playerProfilesInOpenedOrder: nothing moves under a finger. What has been added since comes
 * first, the last changed of it at the top; what is gone is left out.
 */
export function profilesInOpenedOrder(profiles, order) {
  const places = new Map(order.map((id, index) => [id, index]))
  const known = profiles.filter((profile) => places.has(profile.id))
  const added = profiles.filter((profile) => !places.has(profile.id))
  return [
    ...added.sort((a, b) => b.updatedAtMillis - a.updatedAtMillis),
    ...known.sort((a, b) => places.get(a.id) - places.get(b.id))
  ]
}

/** The profiles' ids, the last changed first (按最近更新排序). */
export function profileIdsByUpdate(profiles) {
  return [...profiles].sort((a, b) => b.updatedAtMillis - a.updatedAtMillis).map((profile) => profile.id)
}

/** The terminal's isValidQqNumber: empty, or 5 to 12 digits. */
function isValidQqNumber(value) {
  const normalized = String(value ?? '').trim()
  return !normalized || (normalized.length >= 5 && normalized.length <= 12 && /^[0-9]+$/.test(normalized))
}

/**
 * What is wrong with [qq], in the terminal's words (profile setup's contactProblem); null when it
 * can be saved. [required]: an empty number is refused (a new profile, or one that had a number).
 * [others] are the other profiles, to catch a number another holds before the terminal does.
 */
export function qqProblem(qq, others, required) {
  const number = String(qq ?? '').trim()
  if (!number) return required ? '请输入 QQ 号。' : null
  if (number.length < 5 || number.length > 12 || !/^[0-9]+$/.test(number)) return QQ_FORMAT
  if (others.some((profile) => profile.qqNumber?.trim() === number)) return QQ_TAKEN
  return null
}

/**
 * Why the terminal would not give [profile] the QQ number [requestedQq] (null clears it), by its
 * rules for editing a profile (ManagementTerminalCommands.kt managementQqChangeRejection); null
 * when it would. Checked before sending, so that a profile bound meanwhile is not sent a number.
 */
export function qqChangeRejection(profile, requestedQq, profiles) {
  if (requestedQq != null && !isValidQqNumber(requestedQq)) return QQ_FORMAT
  if (profile?.webAccountBound) return QQ_ONLY_IN_PLAYER_ACCOUNT
  // A profile that has a QQ number cannot have it cleared, as the terminal's editor requires one.
  if (requestedQq == null && profile?.qqNumber?.trim()) return '请输入 QQ 号。'
  if (requestedQq != null && profiles.some((other) => other.id !== profile?.id && other.qqNumber?.trim() === requestedQq)) return QQ_TAKEN
  return null
}

/**
 * The terminal's needsCompletionBeforeUse: a valid QQ number and the current setup version. The QQ
 * number is only judged when the console may read it (profileReadPrivate).
 */
export function needsCompletion(profile, readsContact) {
  return (readsContact && !isValidQqNumber(profile.qqNumber)) || profile.setupVersion < CURRENT_PLAYER_PROFILE_SETUP_VERSION
}

export function genderWord(gender) {
  if (gender === 'MALE') return '男'
  if (gender === 'FEMALE') return '女'
  return '不愿透露'
}

export function preferenceWord(preference) {
  if (preference === 'SOLO') return '单人游玩'
  if (preference === 'OPEN_TO_JOIN') return '允许他人加入'
  return '每次询问'
}

export function qqVisibilityWord(visibility) {
  if (visibility === 'PUBLIC_WEBSITE') return '在所有设备上显示'
  if (visibility === 'TERMINAL_ONLY') return '仅现场终端显示'
  return null
}

/** At most [count] characters of [text], counting an emoji as one. */
export function cutCodePoints(text, count) {
  const points = Array.from(String(text ?? ''))
  return points.length <= count ? String(text ?? '') : points.slice(0, count).join('')
}

/**
 * Sends the fields of [changes] that differ from [current], and only those: the server keeps the
 * rest as it holds them, so a value the player changed since the last refresh is never put back.
 * [onDone] runs when the terminal has done it.
 */
export function submitProfile(current, changes, onDone = null) {
  const differs = (key) => key in changes && changes[key] !== current[key]
  const nickname = 'nickname' in changes && changes.nickname.trim() !== current.nickname.trim() ? changes.nickname.trim() : null
  const fields = {
    nickname,
    gender: differs('gender') ? changes.gender : null,
    defaultPreference: differs('defaultPreference') ? changes.defaultPreference : null,
    qqVisibility: differs('qqVisibility') ? changes.qqVisibility : null,
    terminalEditingAllowed: differs('terminalEditingAllowed') ? changes.terminalEditingAllowed : null,
    venueVisitVisibility: differs('venueVisitVisibility') ? changes.venueVisitVisibility : null
  }
  // Nothing to send (the server refuses an empty change): the page simply closes.
  if (Object.values(fields).every((value) => value === null)) {
    onDone?.()
    return
  }
  track(
    { operation: PROFILE_EDIT_OPERATION, subject: current.nickname, success: PROFILE_EDITED },
    [current.id],
    onDone,
    () => api.updateProfile(current.id, fields)
  )
}

/** After a deletion: the pages of that profile close; anything opened over them meanwhile stays. */
export function closeProfilePages(profileId) {
  for (;;) {
    const last = state.pages[state.pages.length - 1]
    if (!last) return
    const ofProfile = (last.kind === 'profile' || last.kind === 'profileField') && last.profileId === profileId
    if (!ofProfile) return
    back()
  }
}

/** Whether [page] is the page on top (pages are equal by their fields, as the app's data classes). */
export function isTopPage(page) {
  const last = state.pages[state.pages.length - 1]
  return Boolean(last && page && JSON.stringify(last) === JSON.stringify(page))
}

/** The profile [profileId] of the overview, or null when it is gone. */
export function findProfile(profileId) {
  return state.overview?.profiles?.find((profile) => profile.id === profileId) || null
}

/**
 * When a profile last joined the queue (docs/plans/log-categories-titles-2026-12.md 五, 1.4.0), as
 * the app's lastJoinedQueueLine: 刚刚, N 分钟前, N 小时前, 昨天, N 天前, then the date, counted
 * in the venue's time zone. lastUsedAtMillis is set each time the profile creates a registration.
 */
export function lastJoinedQueueLine(lastUsedAtMillis, nowMillis = Date.now()) {
  if (!lastUsedAtMillis || lastUsedAtMillis <= 0) return '尚未加入排队'
  return `上次加入排队：${lastJoinedAgoText(lastUsedAtMillis, nowMillis)}`
}

export function lastJoinedAgoText(timeMillis, nowMillis = Date.now()) {
  const minutes = Math.floor(Math.max(0, nowMillis - timeMillis) / 60_000)
  if (minutes < 1) return '刚刚'
  if (minutes < 60) return `${minutes} 分钟前`
  if (minutes < 24 * 60) return `${Math.floor(minutes / 60)} 小时前`
  const then = venueDay(timeMillis)
  const today = venueDay(nowMillis)
  const days = Math.round((Date.UTC(today.year, today.month - 1, today.day) - Date.UTC(then.year, then.month - 1, then.day)) / 86_400_000)
  if (days <= 1) return '昨天'
  if (days < 30) return `${days} 天前`
  if (then.year === today.year) return `${then.month} 月 ${then.day} 日`
  return `${then.year} 年 ${then.month} 月 ${then.day} 日`
}

function venueDay(millis) {
  const parts = new Intl.DateTimeFormat('en-CA', { timeZone: VENUE_ZONE, year: 'numeric', month: 'numeric', day: 'numeric' })
    .formatToParts(new Date(millis))
  const part = (type) => Number(parts.find((item) => item.type === type)?.value)
  return { year: part('year'), month: part('month'), day: part('day') }
}
