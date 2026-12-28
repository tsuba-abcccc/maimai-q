// The helpers of 创建登记 and 批量创建临时登记 (the top-level management* functions of
// ManagementCreateRegistration.kt and ManagementBatchCreate.kt, the prefix dropped, with the
// batch counts of ManagementAdditionsApi.kt), and the terminal's 推荐排序 of the profiles
// (PlayerProfiles.kt filterAndSortPlayerProfiles, RecommendedOrder.kt) that 第 1 步 uses.
import * as api from '../api.js'
import { ManageApiError } from '../api.js'
import { createRegistrationReason, positionName, positionNameOf, stopReasonLabel } from './queueTab.js'

/** Registrations a machine holds at most (the terminal's limit). */
export const MACHINE_REGISTRATION_LIMIT = 20

/** The terminal's CURRENT_PLAYER_PROFILE_SETUP_VERSION. */
const CURRENT_PLAYER_PROFILE_SETUP_VERSION = 1

// --- 创建登记 ----------------------------------------------------------------------------------

/** Why [machine] cannot take a new registration (as its row says), or null. */
export function createMachineReason(machine) {
  if (!machine.operational) return `机台已停止使用：${stopReasonLabel(machine.stopReason, machine.stopReasonDetail)}。`
  if (machine.registrationCount >= MACHINE_REGISTRATION_LIMIT) return '机台已有 20 份登记，暂不能创建新的登记。'
  return null
}

/** Whether [name] is used by a registration of the venue already. */
export function createNameTaken(overview, name) {
  const wanted = name.trim().toLowerCase()
  return Boolean(wanted) && overview.machines.some((machine) =>
    [...machine.playing, ...machine.waiting].some((registration) => registration.displayId.trim().toLowerCase() === wanted))
}

/**
 * Why 创建登记 cannot be sent, or empty: [profile] null for a temporary registration named
 * [name]; the chosen machine is checked as its row is. Asked as the page draws and again at the
 * tap, with the newest queue.
 */
export function createBlockedReason(overview, profile, name, machineId, preference) {
  const general = createRegistrationReason(overview)
  if (general) return general
  const machine = overview.machines.find((item) => item.id === machineId) || null
  if (profile && profilePlaces(overview)[profile.id] !== undefined) return '这名玩家已经有一份有效登记，不能重复加入。'
  if (!profile && !name.trim()) return '请先填写本次排队使用的昵称。'
  if (!profile && createNameTaken(overview, name)) return '这个昵称已有一份有效登记。'
  if (!machine) return '请先选择机台。'
  return createMachineReason(machine) ?? (preference ? '' : '请先选择本次游玩偏好。')
}

/** Where each profile that has a registration stands, an object profile id → 位置 A2 or 游玩位置 A. */
export function profilePlaces(overview) {
  const places = {}
  overview.machines.forEach((machine) => {
    machine.playing.forEach((registration) => {
      if (registration.profileId) places[registration.profileId] = positionNameOf(machine, null)
    })
    machine.waitingPositions.forEach((position) => {
      position.registrations.forEach((registration) => {
        if (registration.profileId) places[registration.profileId] = positionName(overview, machine, position.index)
      })
    })
  })
  return places
}

/**
 * The profile [profileId] has a registration in [now] and its use has been counted since
 * [before]: the terminal saves the registration and the profile's use together before it answers.
 */
export function profileRegistered(before, now, profileId) {
  const registered = now.machines.some((machine) =>
    [...machine.playing, ...machine.waiting].some((registration) => registration.profileId === profileId))
  const old = before.profiles.find((profile) => profile.id === profileId)
  const current = now.profiles.find((profile) => profile.id === profileId)
  if (!current) return false
  const counted = !old || current.usageCount !== old.usageCount || current.lastUsedAtMillis !== old.lastUsedAtMillis ||
    current.profileRevision !== old.profileRevision
  return registered && counted
}

/**
 * Saves the play preference chosen as the profile's default, sending only that field; the server
 * confirms it against the profile as it holds it after the registration was created (a step of
 * store.sendChain).
 */
export function saveDefaultStep(profileId, preference) {
  return {
    change: '保存为默认游玩偏好',
    success: '玩家资料已修改。',
    shows: null,
    send: (queue) => {
      const profile = queue.profiles.find((item) => item.id === profileId)
      if (!profile) throw new ManageApiError(404, '玩家资料已不存在。')
      return api.updateProfile(profile.id, { defaultPreference: preference })
    }
  }
}

/** The terminal's isValidQqNumber: empty, or 5 to 12 digits. */
function isValidQqNumber(value) {
  const normalized = (value || '').trim()
  return !normalized || (normalized.length >= 5 && normalized.length <= 12 && /^[0-9]+$/.test(normalized))
}

/** As the profile library: no valid QQ number where it can be read, or an older setup version. */
export function profileNeedsCompletion(profile, readsContact) {
  return (readsContact && !isValidQqNumber(profile.qqNumber)) || profile.setupVersion < CURRENT_PLAYER_PROFILE_SETUP_VERSION
}

/** Who registered on site a short while ago (the terminal's recentRegistrations): no online ones. */
export function recentRegistrations(overview) {
  const profiles = new Map(overview.profiles.map((profile) => [profile.id, profile]))
  const recent = []
  overview.machines.forEach((machine) => {
    ;[...machine.playing, ...machine.waiting].forEach((registration) => {
      if (registration.pendingCheckIn) return
      const profile = registration.profileId ? profiles.get(registration.profileId) : null
      if (!profile || registration.createdAtMillis === null || registration.createdAtMillis === undefined) return
      recent.push({ profile, registeredAtMillis: registration.createdAtMillis })
    })
  })
  return recent
}

// --- 推荐排序 (PlayerProfiles.kt, RecommendedOrder.kt) -----------------------------------------
//
// A management profile stands in for the terminal's PlayerProfile (managementRecommendationProfile):
// the overview has neither the recent usage times nor the creation time, so the order works from
// the last use alone, and the last change stands in for the creation time.

const MILLIS_PER_MINUTE = 60000
const MILLIS_PER_HOUR = 3600000
/** A business day runs from 5 in the morning. */
const BUSINESS_DAY_STARTS_AT_HOUR = 5
const HISTORY_DAYS = 120
const HISTORY_HALF_LIFE_DAYS = 21
const SAME_WEEKDAY = 1
const SAME_KIND_OF_DAY = 0.4
const OTHER_KIND_OF_DAY = 0.15
const USUAL_CHANCE = 0.06
const USUAL_CHANCE_DAYS = 1
const ANY_TIME_SHARE = 0.2
const ANY_TIME_STARTS_AT_HOUR = 10.5
const ANY_TIME_HOURS = 12
const USUAL_TIME_WIDTH = 1.6
const NARROWEST_TIME_WIDTH = 0.8
const WIDEST_TIME_WIDTH = 3
const DAYS_FOR_OWN_WIDTH = 4
const HERE_TODAY = 0.3
const HERE_TODAY_HALF_LIFE_HOURS = 2
const JUST_CREATED = 1.2
const JUST_CREATED_HALF_LIFE_HOURS = 6
const LONG_GONE = 0.0001
const COMPANION = 2
const COMPANION_MINUTES = 20
const COMPANION_MIN_DAYS = 2
const COMPANION_MIN_SHARE = 0.4
const COMPANION_HALF_LIFE_MINUTES = 15
const COMPANION_RECENT_MINUTES = 30
const MAX_RECENT_PLAYER_USAGE_EVENTS = 16
const SQRT_TWO_PI = Math.sqrt(2 * Math.PI)

const nicknameCollator = new Intl.Collator('zh-CN', { sensitivity: 'base' })

function createdAt(profile) {
  return profile.updatedAtMillis || 0
}

/** The business day as a number, and the hour within it: 1 in the morning is hour 25 of the day before (browser's time zone). */
function visitTime(atMillis) {
  const shifted = new Date(atMillis - BUSINESS_DAY_STARTS_AT_HOUR * MILLIS_PER_HOUR)
  const day = Math.round(Date.UTC(shifted.getFullYear(), shifted.getMonth(), shifted.getDate()) / 86400000)
  const seconds = shifted.getHours() * 3600 + shifted.getMinutes() * 60 + shifted.getSeconds()
  return { day, hour: BUSINESS_DAY_STARTS_AT_HOUR + seconds / 3600, atMillis }
}

function businessDay(atMillis) {
  return visitTime(atMillis).day
}

/** The days the profile was used, each with its first time, the oldest first (normalizeRecentUsageTimestamps). */
function visits(profile, nowMillis) {
  const times = []
  const last = profile.lastUsedAtMillis
  if (last !== null && last !== undefined) {
    const capped = Math.min(last, nowMillis)
    if (capped > 0) times.push(capped)
  }
  times.sort((first, second) => first - second)
  const days = new Set()
  const distinct = times.filter((time) => {
    const day = businessDay(time)
    if (days.has(day)) return false
    days.add(day)
    return true
  })
  return distinct.slice(-MAX_RECENT_PLAYER_USAGE_EVENTS).map(visitTime)
}

function halved(elapsed, halfLife) {
  return 0.5 ** (elapsed / halfLife)
}

function floorMod(value, divisor) {
  return ((value % divisor) + divisor) % divisor
}

function dayWeight(today, day) {
  const weekday = floorMod(today + 3, 7)
  const other = floorMod(day + 3, 7)
  let kind = OTHER_KIND_OF_DAY
  if (weekday === other) kind = SAME_WEEKDAY
  else if ((weekday >= 5) === (other >= 5)) kind = SAME_KIND_OF_DAY
  return kind * halved(today - day, HISTORY_HALF_LIFE_DAYS)
}

function usualTimeWidth(recent, weights, totalWeight) {
  if (recent.length < DAYS_FOR_OWN_WIDTH) return USUAL_TIME_WIDTH
  const mean = recent.reduce((sum, visit, index) => sum + weights[index] * visit.hour, 0) / totalWeight
  const variance = recent.reduce((sum, visit, index) => sum + weights[index] * (visit.hour - mean) ** 2, 0) / totalWeight
  return Math.min(Math.max(0.6 * Math.sqrt(variance) + 0.5, NARROWEST_TIME_WIDTH), WIDEST_TIME_WIDTH)
}

/** The share of a normal distribution below [x] (Abramowitz and Stegun 7.1.26). */
function normalDistribution(x) {
  const z = Math.abs(x) / Math.sqrt(2)
  const t = 1 / (1 + 0.3275911 * z)
  const polynomial = t * (0.254829592 + t * (-0.284496736 + t * (1.421413741 + t * (-1.453152027 + t * 1.061405429))))
  const erf = 1 - polynomial * Math.exp(-z * z)
  return x >= 0 ? 0.5 * (1 + erf) : 0.5 * (1 - erf)
}

/** On how large a share of this player's days somebody who registered just now came along. */
function companionShare(profileId, recent, companions, nowMillis) {
  if (recent.length < COMPANION_MIN_DAYS) return 0
  let best = null
  companions.filter((companion) => companion.profileId !== profileId).forEach((companion) => {
    const together = recent.filter((visit) =>
      companion.visits.some((other) => Math.abs(other.atMillis - visit.atMillis) <= COMPANION_MINUTES * MILLIS_PER_MINUTE)).length
    const share = together / recent.length
    let value = 0
    if (together >= COMPANION_MIN_DAYS && share >= COMPANION_MIN_SHARE) {
      const minutes = (nowMillis - companion.registeredAtMillis) / MILLIS_PER_MINUTE
      value = share * halved(minutes, COMPANION_HALF_LIFE_MINUTES)
    }
    best = best === null ? value : Math.max(best, value)
  })
  return best ?? 0
}

function recommendedOrderScore(profile, nowMillis, companions) {
  const now = visitTime(nowMillis)
  const used = visits(profile, nowMillis)
  const lastUsed = profile.lastUsedAtMillis !== null && profile.lastUsedAtMillis !== undefined
    ? Math.min(profile.lastUsedAtMillis, nowMillis)
    : used[used.length - 1]?.atMillis ?? null
  if (lastUsed === null) {
    const hours = Math.max(0, nowMillis - createdAt(profile)) / MILLIS_PER_HOUR
    return JUST_CREATED * halved(hours, JUST_CREATED_HALF_LIFE_HOURS)
  }
  if (businessDay(lastUsed) === now.day) {
    const hours = (nowMillis - lastUsed) / MILLIS_PER_HOUR
    return HERE_TODAY * halved(hours, HERE_TODAY_HALF_LIFE_HOURS)
  }
  const recent = used.filter((visit) => now.day - visit.day <= HISTORY_DAYS)
  if (!recent.length) return LONG_GONE
  // Older days are not kept: before the first of these nothing is known.
  const firstDay = used.length >= MAX_RECENT_PLAYER_USAGE_EVENTS
    ? recent[0].day
    : Math.max(businessDay(Math.min(Math.max(createdAt(profile), 0), nowMillis)), now.day - HISTORY_DAYS, recent[0].day - 7)
  const weights = recent.map((visit) => dayWeight(now.day, visit.day))
  const totalWeight = weights.reduce((sum, weight) => sum + weight, 0)
  let daysLikeToday = 0
  for (let day = firstDay; day < now.day; day += 1) daysLikeToday += dayWeight(now.day, day)
  const chanceToday = Math.min(0.95, (totalWeight + USUAL_CHANCE_DAYS * USUAL_CHANCE) / (daysLikeToday + USUAL_CHANCE_DAYS))
  const width = usualTimeWidth(recent, weights, totalWeight)
  let density = 0
  let passed = 0
  recent.forEach((visit, index) => {
    const distance = (now.hour - visit.hour) / width
    density += weights[index] * Math.exp(-distance * distance / 2) / (SQRT_TWO_PI * width)
    passed += weights[index] * normalDistribution(distance)
  })
  const anyTimePassed = Math.min(Math.max((now.hour - ANY_TIME_STARTS_AT_HOUR) / ANY_TIME_HOURS, 0), 1)
  density = (1 - ANY_TIME_SHARE) * density / totalWeight + ANY_TIME_SHARE / ANY_TIME_HOURS
  passed = (1 - ANY_TIME_SHARE) * passed / totalWeight + ANY_TIME_SHARE * anyTimePassed
  // Not here yet today: the chance that is left, at this time of it.
  const chanceNow = chanceToday * density / Math.max(0.05, 1 - chanceToday * passed)
  return chanceNow + COMPANION * companionShare(profile.id, recent, companions, nowMillis)
}

/** The scores of [profiles] at one moment (recommendedOrderScores): a Map id → score. */
function recommendedOrderScores(profiles, nowMillis, recent) {
  const companions = recent
    .filter((item) => nowMillis - item.registeredAtMillis >= 0 && nowMillis - item.registeredAtMillis <= COMPANION_RECENT_MINUTES * MILLIS_PER_MINUTE)
    .map((item) => ({ profileId: item.profile.id, registeredAtMillis: item.registeredAtMillis, visits: visits(item.profile, nowMillis) }))
  return new Map(profiles.map((profile) => [profile.id, recommendedOrderScore(profile, nowMillis, companions)]))
}

/** The profiles a search finds, in the order they were in (matchingPlayerProfiles). */
export function matchingProfiles(profiles, query) {
  const normalized = query.trim()
  if (!normalized) return profiles
  const lower = normalized.toLowerCase()
  return profiles.filter((profile) =>
    profile.nickname.toLowerCase().includes(lower) ||
    (profile.qqNumber || '').trim().includes(normalized) ||
    (profile.publicPlayerId || '').includes(normalized))
}

function searchMatchRank(profile, query) {
  const nickname = profile.nickname.toLowerCase()
  const lower = query.toLowerCase()
  const identifiers = [(profile.qqNumber || '').trim(), profile.publicPlayerId].filter(Boolean)
  if (nickname === lower || identifiers.some((id) => id === query)) return 0
  if (nickname.startsWith(lower) || identifiers.some((id) => id.startsWith(query))) return 1
  if (nickname.includes(lower)) return 2
  return 3
}

/**
 * The terminal's 推荐排序 of [profiles] that match [query] (filterAndSortPlayerProfiles with
 * ProfileSortMode.RECOMMENDED): those that [unavailable] marks (queueing) last, then by the chance
 * that the player registers within the next hour, the last use, the creation, the nickname.
 */
export function sortProfilesRecommended(profiles, query, nowMillis, recent, unavailable) {
  const normalized = query.trim()
  const filtered = matchingProfiles(profiles, normalized)
  const scores = recommendedOrderScores(filtered, nowMillis, recent)
  const notChoosable = new Set(filtered.filter(unavailable).map((profile) => profile.id))
  const byNickname = (first, second) => nicknameCollator.compare(first.nickname, second.nickname) ||
    (first.id < second.id ? -1 : first.id > second.id ? 1 : 0)
  const byMode = (first, second) =>
    (notChoosable.has(first.id) ? 1 : 0) - (notChoosable.has(second.id) ? 1 : 0) ||
    scores.get(second.id) - scores.get(first.id) ||
    (second.lastUsedAtMillis ?? Number.MIN_SAFE_INTEGER) - (first.lastUsedAtMillis ?? Number.MIN_SAFE_INTEGER) ||
    createdAt(second) - createdAt(first) ||
    byNickname(first, second)
  const comparator = normalized
    ? (first, second) => searchMatchRank(first, normalized) - searchMatchRank(second, normalized) || byMode(first, second)
    : byMode
  return [...filtered].sort(comparator)
}

/**
 * [profiles] in the order the page was opened with ([order], ids; playerProfilesInOpenedOrder):
 * nothing moves under a finger while the page is open. What has been added since comes first,
 * the newest of it at the top.
 */
export function profilesInOpenedOrder(profiles, order) {
  const places = new Map(order.map((id, index) => [id, index]))
  const known = profiles.filter((profile) => places.has(profile.id)).sort((first, second) => places.get(first.id) - places.get(second.id))
  const added = profiles.filter((profile) => !places.has(profile.id)).sort((first, second) => createdAt(second) - createdAt(first))
  return [...added, ...known]
}

// --- 批量创建临时登记 (ManagementBatchCreate.kt, ManagementAdditionsApi.kt) ---------------------

/** How many temporary registrations [machine] can still take. */
export function batchRemaining(machine) {
  return Math.max(0, MACHINE_REGISTRATION_LIMIT - machine.registrationCount)
}

/** The count the page starts with, as the terminal's: two, or fewer where fewer fit. */
export function batchDefaultCount(machine) {
  return Math.min(2, batchRemaining(machine))
}

/** Whether [count] registrations can be created on [machine] at once (1 to what it can take). */
export function batchCountAllowed(machine, count) {
  return machine.operational && count >= 1 && count <= batchRemaining(machine)
}

/** 当前没有登记，可以直接开始。 or 当前 N 份登记，还可以创建 M 份; why it cannot take any where it cannot. */
export function batchMachineLine(machine) {
  const reason = createMachineReason(machine)
  if (reason) return reason
  return machine.registrationCount === 0
    ? '当前没有登记，可以直接开始。'
    : `当前 ${machine.registrationCount} 份登记，还可以创建 ${batchRemaining(machine)} 份`
}
