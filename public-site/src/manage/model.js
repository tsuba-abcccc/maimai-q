// The data of the management interface as the web management console holds it: the overview,
// the logs, the command results, parsed exactly as the management app parses them
// (ManagementApi.kt parseOverview and the rest), with the app's field names in camelCase, so that
// the pages can follow the app's code line by line. Fields added by
// docs/plans/management-additions-api-2026-12.md are optional and read the same way.
import { normalizeLogSubjects } from '../queue/queueSnapshot.js'

export const DEFAULT_MACHINE_GROUP_ID = '00000000000000000000000000000001'
export const DEFAULT_MACHINE_GROUP_NAME = '分组 1'
export const DEFAULT_MACHINE_CAPACITY = 2
export const DEFAULT_SOLO_ROUND_MINUTES = 12
export const DEFAULT_SHARED_ROUND_MINUTES = 15
export const MIN_PLANNED_ROUND_MINUTES = 1
export const MAX_PLANNED_ROUND_MINUTES = 120
export const MAX_MACHINE_TYPE_CHARACTERS = 24
export const MAX_MACHINE_SERVER_CHARACTERS = 24
export const MAX_GAME_VERSION_CHARACTERS = 40
export const MAX_MACHINE_REMARK_CHARACTERS = 8
/** The terminal's ONLINE_REGISTRATION_CHECK_IN_MINUTES (queue-core QueueModels.kt). */
export const ONLINE_REGISTRATION_CHECK_IN_MINUTES = 45

export const MACHINE_IDS = [...'ABCDEFGHIJ']
export const GAME_TYPES = ['MAIMAI_DX', 'CHUNITHM', 'ONGEKI', 'DANCE_CUBE', 'TAIKO_NO_TATSUJIN', 'OTHER']
export const SERVERS = ['CHINA', 'INTERNATIONAL', 'JAPAN', 'DABING', 'RINNET', 'OTHER', 'HIDDEN']
const SERVER_GAME_TYPES = new Set(['MAIMAI_DX', 'CHUNITHM', 'ONGEKI'])

/** The terminal's DEFAULT_MACHINE_REMARKS (LocalQueueRuleSettings.kt). */
export function defaultMachineRemark(machineId) {
  const known = { A: '左侧', B: '右侧', C: '中间左侧', D: '中间右侧' }
  if (known[machineId]) return known[machineId]
  const index = MACHINE_IDS.indexOf(machineId)
  return `第 ${index >= 0 ? index + 1 : 1} 台`
}

/** Every queue action of the terminal's management protocol (ManagementQueueAction). */
export const QUEUE_ACTIONS = [
  'ADD_TEMPORARY_REGISTRATION', 'ADD_PROFILE_REGISTRATION', 'FINISH_ROUND', 'END_ROUND_ONLY',
  'REMOVE_CURRENT_ROUND_AND_START_NEXT', 'ENTER_PLAYING_POSITION', 'RESTART_PLAYING_TIMER',
  'RESTART_PENDING_CHECK_IN_TIMERS', 'RESTART_MACHINE_TIMERS', 'RETURN_PLAYING_TO_WAITING_FRONT',
  'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND', 'ADVANCE_TO_WAITING_POSITION', 'DEFER_ONE_ROUND',
  'CANCEL_DEFER_ONE_ROUND', 'SKIP_ONE_TURN', 'CANCEL_SKIP_ONE_TURN', 'TEMPORARILY_LEAVE',
  'CANCEL_TEMPORARY_LEAVE', 'CHANGE_PREFERENCE', 'CREATE_FIXED_PAIR', 'CREATE_FIXED_PAIR_WITH_REGISTRATION',
  'RELEASE_FIXED_PAIR', 'RENAME_REGISTRATION', 'CLAIM_WITH_PLAYER_PROFILE', 'MARK_NO_SHOW', 'CHECK_IN',
  'REMOVE_REGISTRATIONS', 'MOVE_WAITING_POSITION', 'REPLACE_WAITING_POSITIONS', 'REPLACE_REGISTRATION_ORDER',
  'TRANSFER_REGISTRATIONS', 'SET_PAIRED_MACHINE_QUEUEING',
  // 批量创建临时登记 (contract 五).
  'BATCH_CREATE_TEMPORARY_REGISTRATIONS'
]

/** Actions on the whole machine: the server refuses registration IDs for these. */
/**
 * Why an addition is grey while the terminal has not been updated to carry it out (功能审查后的
 * 调整; the capability flags of the overview).
 */
export const TERMINAL_NOT_UPDATED = '现场终端尚未更新，暂不能使用这项操作。'

export const MACHINE_ONLY_ACTIONS = new Set([
  'FINISH_ROUND', 'END_ROUND_ONLY', 'REMOVE_CURRENT_ROUND_AND_START_NEXT', 'ENTER_PLAYING_POSITION',
  'RESTART_PLAYING_TIMER', 'RESTART_PENDING_CHECK_IN_TIMERS', 'RESTART_MACHINE_TIMERS'
])

/** The terminal's result sentence of an action (managementQueueActionDetail). */
export function queueActionDetail(action, machineId) {
  switch (action) {
    case 'ADD_TEMPORARY_REGISTRATION': return `已在 机台 ${machineId} 创建临时登记。`
    case 'ADD_PROFILE_REGISTRATION': return `已在 机台 ${machineId} 使用玩家资料创建登记。`
    case 'FINISH_ROUND': return '本轮已结束，下一轮已开始。'
    case 'END_ROUND_ONLY': return `游玩位置 ${machineId} 已空出，本轮玩家的登记已回到队尾。`
    case 'REMOVE_CURRENT_ROUND_AND_START_NEXT': return '本轮玩家的登记已移除，下一轮已开始。'
    case 'ENTER_PLAYING_POSITION': return '等待位置中的登记已进入游玩位置。'
    case 'RESTART_PLAYING_TIMER': return '已重新开始游玩计时。'
    case 'RESTART_PENDING_CHECK_IN_TIMERS': return '已重新开始待签到计时。'
    case 'RESTART_MACHINE_TIMERS': return '已重新开始全部计时。'
    case 'RETURN_PLAYING_TO_WAITING_FRONT': return '游玩位置中的登记已撤回至等待顺序。'
    case 'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND': return '等待中的登记已补入至游玩位置。'
    case 'ADVANCE_TO_WAITING_POSITION': return '指定等待位置中的登记已进入游玩位置。'
    case 'DEFER_ONE_ROUND': return '登记将暂缓一次。'
    case 'CANCEL_DEFER_ONE_ROUND': return '已取消暂缓一次。'
    case 'SKIP_ONE_TURN': return '登记将轮空一次。'
    case 'CANCEL_SKIP_ONE_TURN': return '已取消轮空一次。'
    case 'TEMPORARILY_LEAVE': return '已设为暂时离开。'
    case 'CANCEL_TEMPORARY_LEAVE': return '已取消暂时离开。'
    case 'CHANGE_PREFERENCE': return '已更改本次游玩偏好。'
    case 'CREATE_FIXED_PAIR': return '已将两份登记组成固定组合。'
    case 'CREATE_FIXED_PAIR_WITH_REGISTRATION': return '已创建朋友登记并组成固定组合。'
    case 'RELEASE_FIXED_PAIR': return '已解除固定组合。'
    case 'RENAME_REGISTRATION': return '登记昵称已修改。'
    case 'CLAIM_WITH_PLAYER_PROFILE': return '已将临时登记与玩家资料关联。'
    case 'MARK_NO_SHOW': return '已记录未到场。'
    case 'CHECK_IN': return '管理端已为这份线上登记完成签到。'
    case 'REMOVE_REGISTRATIONS': return '已移除所选登记。'
    case 'MOVE_WAITING_POSITION':
    case 'REPLACE_WAITING_POSITIONS':
    case 'REPLACE_REGISTRATION_ORDER': return '已调整等待顺序。'
    case 'TRANSFER_REGISTRATIONS': return '已将所选登记转至其他机台。'
    case 'SET_PAIRED_MACHINE_QUEUEING': return '已更改本次游玩偏好。'
    default: return '队列已更新。'
  }
}

// --- small readers (JSONObject.optionalString and the rest) -----------------------------------

function isObject(value) {
  return value !== null && typeof value === 'object' && !Array.isArray(value)
}

/** A trimmed string, or null for a missing, null or empty value. */
export function optionalString(source, name) {
  if (!isObject(source) || source[name] === undefined || source[name] === null) return null
  const text = String(source[name]).trim()
  return text ? text : null
}

/** A positive number, or null for a missing, null, zero or negative value. */
export function optionalLong(source, name) {
  if (!isObject(source) || source[name] === undefined || source[name] === null) return null
  const number = Number(source[name])
  return Number.isFinite(number) && number > 0 ? number : null
}

function optInt(source, name, fallback) {
  const number = Number(source?.[name])
  return source?.[name] !== undefined && source?.[name] !== null && Number.isFinite(number) ? Math.trunc(number) : fallback
}

function optBoolean(source, name, fallback) {
  const value = source?.[name]
  return typeof value === 'boolean' ? value : fallback
}

function optString(source, name, fallback) {
  const value = source?.[name]
  return value === undefined || value === null ? fallback : String(value)
}

function clamp(value, low, high) {
  return Math.min(Math.max(value, low), high)
}

// --- business hours (BusinessHours.kt) ---------------------------------------------------------

export const DAYS_OF_WEEK = ['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY']
const MINUTES_PER_DAY = 24 * 60

function normalizedDaily(daily) {
  return {
    openingMinutes: clamp(daily.openingMinutes, 0, MINUTES_PER_DAY - 1),
    closingMinutes: clamp(daily.closingMinutes, 0, MINUTES_PER_DAY - 1)
  }
}

export function defaultBusinessHours() {
  const defaultHours = { openingMinutes: 10 * 60, closingMinutes: 22 * 60 }
  return {
    enabled: false,
    useWeeklySchedule: false,
    defaultHours,
    weeklyHours: Object.fromEntries(DAYS_OF_WEEK.map((day) => [day, { ...defaultHours }]))
  }
}

/** toBusinessHoursSettingsOrNull: null when [source] has no enabled. */
export function parseBusinessHours(source) {
  if (!isObject(source) || source.enabled === undefined || source.enabled === null) return null
  const readDaily = (daily, fallback) => (isObject(daily)
    ? normalizedDaily({
      openingMinutes: optInt(daily, 'opening_minutes', fallback.openingMinutes),
      closingMinutes: optInt(daily, 'closing_minutes', fallback.closingMinutes)
    })
    : fallback)
  const defaultHours = readDaily(source.default_hours, { openingMinutes: 600, closingMinutes: 1320 })
  const weekly = isObject(source.weekly_hours) ? source.weekly_hours : null
  return {
    enabled: optBoolean(source, 'enabled', false),
    useWeeklySchedule: optBoolean(source, 'use_weekly_schedule', false),
    defaultHours,
    weeklyHours: Object.fromEntries(DAYS_OF_WEEK.map((day) => [day, readDaily(weekly?.[day], defaultHours)]))
  }
}

/** The hours of [day] (MONDAY …), as BusinessHoursSettings.hoursFor. */
export function businessHoursFor(settings, day) {
  return settings.useWeeklySchedule ? (settings.weeklyHours[day] || settings.defaultHours) : settings.defaultHours
}

/** BusinessHoursSettings.toVenueSettingsJson. */
export function businessHoursJson(settings) {
  const daily = (hours) => {
    const normalized = normalizedDaily(hours)
    return { opening_minutes: normalized.openingMinutes, closing_minutes: normalized.closingMinutes }
  }
  return {
    enabled: settings.enabled,
    use_weekly_schedule: settings.useWeeklySchedule,
    default_hours: daily(settings.defaultHours),
    weekly_hours: Object.fromEntries(DAYS_OF_WEEK.map((day) => [day, daily(businessHoursFor(settings, day))]))
  }
}

const CLOSING_WARNING_MINUTES = 30
const CLOSING_GRACE_MINUTES = 20

/** JavaScript's day (0 Sunday) as DayOfWeek. */
function dayName(date) {
  return DAYS_OF_WEEK[(date.getDay() + 6) % 7]
}

function atMinutes(date, minutes) {
  const result = new Date(date.getFullYear(), date.getMonth(), date.getDate(), 0, 0, 0, 0)
  result.setMinutes(minutes)
  return result
}

/**
 * evaluateBusinessHours of the terminal, in the browser's time zone (the app uses the device's):
 * {enabled, outsideBusinessHours, closingSoon, closingGracePeriod, activeClosingAtMillis,
 * registrationClosesAtMillis, mostRecentClosingAtMillis}.
 */
export function evaluateBusinessHours(settings, nowMillis) {
  const disabled = {
    enabled: false, outsideBusinessHours: false, closingSoon: false, closingGracePeriod: false,
    activeClosingAtMillis: null, registrationClosesAtMillis: null, mostRecentClosingAtMillis: null
  }
  if (!settings?.enabled) return disabled
  const now = new Date(nowMillis)
  const intervals = []
  for (let offset = -8; offset <= 0; offset += 1) {
    const day = new Date(now.getFullYear(), now.getMonth(), now.getDate() + offset)
    const hours = normalizedDaily(businessHoursFor(settings, dayName(day)))
    const opening = atMinutes(day, hours.openingMinutes)
    // A closing at or before the opening is on the next day (the terminal's businessInterval).
    const closing = hours.closingMinutes > hours.openingMinutes
      ? atMinutes(day, hours.closingMinutes)
      : atMinutes(new Date(day.getFullYear(), day.getMonth(), day.getDate() + 1), hours.closingMinutes)
    intervals.push({ opening: opening.getTime(), closing: closing.getTime() })
  }
  const active = [...intervals].reverse().find((interval) => nowMillis >= interval.opening && nowMillis < interval.closing)
  const pastClosings = intervals.map((interval) => interval.closing).filter((closing) => closing <= nowMillis)
  const mostRecentClosing = pastClosings.length ? Math.max(...pastClosings) : null
  const graceEnd = mostRecentClosing !== null ? mostRecentClosing + CLOSING_GRACE_MINUTES * 60000 : null
  const closingGracePeriod = !active && graceEnd !== null && nowMillis < graceEnd
  return {
    enabled: true,
    outsideBusinessHours: !active,
    closingSoon: Boolean(active) && nowMillis >= active.closing - CLOSING_WARNING_MINUTES * 60000,
    closingGracePeriod,
    activeClosingAtMillis: active ? active.closing : null,
    registrationClosesAtMillis: closingGracePeriod ? graceEnd : null,
    mostRecentClosingAtMillis: mostRecentClosing
  }
}

// --- machines ----------------------------------------------------------------------------------

/** parseMachineConfiguration of ManagementApi.kt. */
export function parseMachineConfiguration(source) {
  const gameType = GAME_TYPES.includes(source.game_type) ? source.game_type : 'MAIMAI_DX'
  const server = SERVERS.includes(source.server) ? source.server : 'HIDDEN'
  return {
    remark: optString(source, 'remark', ''),
    gameType,
    customGameType: optionalString(source, 'custom_game_type') || '',
    server,
    customServer: optionalString(source, 'custom_server') || '',
    gameVersion: optionalString(source, 'game_version') || '',
    showGameVersion: optBoolean(source, 'game_version_visible', false),
    capacity: clamp(optInt(source, 'capacity', DEFAULT_MACHINE_CAPACITY), 1, 2),
    soloRoundMinutes: optInt(source, 'solo_round_minutes', DEFAULT_SOLO_ROUND_MINUTES),
    sharedRoundMinutes: optInt(source, 'shared_round_minutes', DEFAULT_SHARED_ROUND_MINUTES)
  }
}

function limitCodePoints(value, maximum) {
  const characters = [...value]
  return characters.length <= maximum ? value : characters.slice(0, maximum).join('')
}

/** The terminal's normalizeMachineConfiguration: what it would store for [configuration]. */
export function normalizeMachineConfiguration(machineId, configuration) {
  const gameType = configuration.gameType
  const customGameType = gameType === 'OTHER'
    ? (limitCodePoints(configuration.customGameType.trim(), MAX_MACHINE_TYPE_CHARACTERS) || '其他')
    : ''
  const requestedServer = SERVER_GAME_TYPES.has(gameType) ? configuration.server : 'HIDDEN'
  const customServer = limitCodePoints(configuration.customServer.trim(), MAX_MACHINE_SERVER_CHARACTERS)
  const server = requestedServer === 'OTHER' && !customServer ? 'HIDDEN' : requestedServer
  const gameVersion = limitCodePoints(configuration.gameVersion.trim(), MAX_GAME_VERSION_CHARACTERS)
  const remark = configuration.remark.trim()
  return {
    ...configuration,
    remark: remark ? limitCodePoints(remark, MAX_MACHINE_REMARK_CHARACTERS) : defaultMachineRemark(machineId),
    customGameType,
    server,
    customServer: server === 'OTHER' ? customServer : '',
    gameVersion,
    showGameVersion: configuration.showGameVersion && Boolean(gameVersion),
    capacity: configuration.capacity === 1 || configuration.capacity === 2 ? configuration.capacity : DEFAULT_MACHINE_CAPACITY,
    soloRoundMinutes: clamp(configuration.soloRoundMinutes, MIN_PLANNED_ROUND_MINUTES, MAX_PLANNED_ROUND_MINUTES),
    sharedRoundMinutes: clamp(configuration.sharedRoundMinutes, MIN_PLANNED_ROUND_MINUTES, MAX_PLANNED_ROUND_MINUTES)
  }
}

/** MachineConfiguration.toTerminalSettingsJson. */
export function machineConfigurationJson(configuration) {
  return {
    game_type: configuration.gameType,
    custom_game_type: configuration.customGameType.trim() || null,
    server: configuration.server,
    custom_server: configuration.customServer.trim() || null,
    game_version: configuration.gameVersion.trim() || null,
    game_version_visible: configuration.showGameVersion,
    capacity: clamp(configuration.capacity, 1, 2),
    solo_round_minutes: configuration.soloRoundMinutes,
    shared_round_minutes: configuration.sharedRoundMinutes
  }
}

/**
 * ManagementMachine.toTerminalSettingsJson: tidied as the terminal tidies its own, so that a changed
 * game type is never refused by the server.
 */
export function terminalSettingsMachineJson(machine) {
  const tidied = MACHINE_IDS.includes(machine.id)
    ? normalizeMachineConfiguration(machine.id, machine.configuration)
    : machine.configuration
  return {
    stable_id: machine.stableId ?? null,
    group_id: machine.groupId,
    remark: machine.configuration.remark.trim(),
    configuration: machineConfigurationJson(tidied)
  }
}

function parsePairedMachineQueueConfiguration(source) {
  if (!isObject(source) || typeof source.enabled !== 'boolean' || !Array.isArray(source.pairs)) return null
  const pairs = []
  for (const pair of source.pairs) {
    if (!Array.isArray(pair) || pair.length !== 2 || typeof pair[0] !== 'string' || typeof pair[1] !== 'string') return null
    pairs.push([pair[0], pair[1]])
  }
  return { enabled: source.enabled, pairs }
}

function parseRegistrations(source, position, waitingPosition) {
  if (!Array.isArray(source)) return []
  return source.filter(isObject).map((registration) => ({
    registrationId: optString(registration, 'registration_id', ''),
    displayId: optString(registration, 'display_id', '未命名登记'),
    profileId: optionalString(registration, 'profile_id'),
    qqNumber: optionalString(registration, 'qq_number'),
    preference: optString(registration, 'preference', 'SOLO'),
    position,
    waitingPosition,
    pendingCheckIn: optBoolean(registration, 'online_registration_pending_check_in', false),
    deferredOnce: optBoolean(registration, 'deferred_once', false),
    temporarilyAway: optBoolean(registration, 'temporarily_away', false),
    fixedPair: optBoolean(registration, 'fixed_pair', false),
    fixedPairId: optionalString(registration, 'fixed_pair_id'),
    temporaryAwaySkippedTurns: clamp(optInt(registration, 'temporary_away_skipped_turns', 0), 0, 3),
    alsoQueuesAtPairedMachine: optBoolean(registration, 'also_queues_at_paired_machine', false),
    skipsPairedMachineThisRound: optBoolean(registration, 'skips_paired_machine_this_round', false),
    skipsOneTurn: optBoolean(registration, 'skips_one_turn', false),
    deferOneRoundUsed: optBoolean(registration, 'defer_one_round_used', false),
    onlineRegistrationNotPlayed: optBoolean(registration, 'online_registration_not_played', false),
    registrationType: optString(registration, 'registration_type', 'TEMPORARY'),
    createdAtMillis: optionalLong(registration, 'created_at'),
    onlineCheckInStartedAtMillis: optionalLong(registration, 'online_check_in_started_at'),
    allowsPassing: optBoolean(registration, 'allows_passing', false),
    noShowCount: Math.max(0, optInt(registration, 'no_show_count', 0)),
    lastNoShowActionWasDefer: optBoolean(registration, 'last_no_show_action_was_defer', false),
    nextGroup: Object.prototype.hasOwnProperty.call(registration, 'next_group') ? registration.next_group === true : null,
    pairedArrangementAnnounced: optBoolean(registration, 'paired_arrangement_announced', false),
    pairedArrangementNotBeforeMillis: optionalLong(registration, 'paired_arrangement_not_before'),
    lastPlayedAtMillis: optionalLong(registration, 'last_played_at'),
    lastPlayedKnown: Object.prototype.hasOwnProperty.call(registration, 'last_played_at'),
    passingOver: Array.isArray(registration.passing_over)
      ? registration.passing_over.map((id) => (typeof id === 'string' ? id : '')).filter((id) => id.trim())
      : []
  }))
}

/** paired_waiting_positions as the server stores it (parsePairedWaitingPositions). */
export function parsePairedWaitingPositions(positions) {
  if (!Array.isArray(positions)) return null
  return positions.filter(isObject).map((position) => {
    const entries = Array.isArray(position.registrations)
      ? position.registrations.filter(isObject)
        .map((entry) => ({ registrationId: optString(entry, 'registration_id', ''), pairedPlacePreview: optBoolean(entry, 'paired_place_preview', false) }))
        .filter((entry) => entry.registrationId.trim())
      : []
    const minutes = position.estimated_wait_minutes === null || position.estimated_wait_minutes === undefined
      ? null : optInt(position, 'estimated_wait_minutes', 0)
    return {
      entries,
      estimatedWaitMinutes: minutes,
      estimatedWaitUncertain: minutes !== null && optBoolean(position, 'estimated_wait_uncertain', false),
      commonPlayPreviewId: isObject(position.common_play_preview)
        ? (optionalString(position.common_play_preview, 'registration_id'))
        : null
    }
  })
}

/**
 * A position's common_play_preview: the app keeps it as text (an object's JSON, or an ID), which
 * managementCommonPlayPreviewId reads; here the object or the ID as the server sends it.
 */
function commonPlayPreviewValue(position) {
  const value = position.common_play_preview
  if (value === undefined || value === null) return null
  if (isObject(value)) return value
  const text = String(value).trim()
  return text || null
}

function parseMachines(source) {
  if (!Array.isArray(source)) return []
  return source.filter(isObject).map((machine) => {
    const machineId = optString(machine, 'id', '')
    const playing = parseRegistrations(machine.playing, 'PLAYING', null)
    const waitingPositions = []
    const positions = Array.isArray(machine.waiting_positions) ? machine.waiting_positions : []
    positions.forEach((position, positionIndex) => {
      if (!isObject(position)) return
      const queuePosition = optInt(position, 'index', positionIndex + 1)
      const registrations = parseRegistrations(position.registrations, 'WAITING', queuePosition)
      if (!registrations.length) return
      const minutes = optInt(position, 'estimated_wait_minutes', -1)
      waitingPositions.push({
        index: queuePosition,
        registrations,
        estimatedWaitMinutes: minutes >= 0 ? minutes : null,
        commonPlayPreview: commonPlayPreviewValue(position),
        estimatedWaitUncertain: optBoolean(position, 'estimated_wait_uncertain', false)
      })
    })
    const configuration = isObject(machine.configuration)
      ? parseMachineConfiguration(machine.configuration)
      : { ...parseMachineConfiguration({}), remark: optString(machine, 'remark', optString(machine, 'name', `机台 ${machineId}`)) }
    const waiting = waitingPositions.flatMap((position) => position.registrations)
    return {
      id: machineId,
      name: optString(machine, 'name', `机台 ${machineId}`),
      stableId: optionalString(machine, 'stable_id'),
      groupId: optString(machine, 'group_id', DEFAULT_MACHINE_GROUP_ID),
      capacity: isObject(machine.configuration) ? clamp(optInt(machine.configuration, 'capacity', 2), 1, 2) : 2,
      operational: optBoolean(machine, 'operational', false),
      stopReason: optionalString(machine, 'stop_reason'),
      stopReasonDetail: optionalString(machine, 'stop_reason_detail'),
      configuration,
      registrationCount: optInt(machine, 'registration_count', playing.length + waiting.length),
      playingStartedAtMillis: optionalLong(machine, 'playing_started_at'),
      playing,
      waitingPositions,
      waiting,
      pairedMachineId: optionalString(machine, 'paired_machine_id'),
      // 0 is a wait too (现在可以游玩).
      newRegistrationWaitMinutes: machine.new_registration_estimated_wait_minutes === null || machine.new_registration_estimated_wait_minutes === undefined
        ? null : Math.max(0, optInt(machine, 'new_registration_estimated_wait_minutes', 0)),
      pairedWaitingPositions: parsePairedWaitingPositions(machine.paired_waiting_positions)
    }
  })
}

function parseProfiles(source) {
  if (!Array.isArray(source)) return []
  return source.filter(isObject).map((profile) => ({
    id: optString(profile, 'profile_id', ''),
    publicPlayerId: optionalString(profile, 'public_player_id'),
    nickname: optString(profile, 'nickname', '未命名玩家'),
    gender: optString(profile, 'gender', 'UNDISCLOSED'),
    defaultPreference: optString(profile, 'default_preference', 'ASK_EVERY_TIME'),
    qqNumber: optionalString(profile, 'qq_number'),
    qqVisibility: optString(profile, 'qq_visibility', 'TERMINAL_ONLY'),
    webAccountBound: optBoolean(profile, 'web_account_bound', false),
    // Devices the bound account is signed in on; null from a server that does not say.
    accountSessionCount: Number.isInteger(profile?.account_session_count) && profile.account_session_count >= 0 ? profile.account_session_count : null,
    terminalEditingAllowed: optBoolean(profile, 'terminal_editing_allowed', true),
    venueVisitVisibility: ['PRIVATE', 'FREQUENT', 'FULL'].includes(optString(profile, 'venue_visit_visibility', ''))
      ? optString(profile, 'venue_visit_visibility', '')
      : (optBoolean(profile, 'visited_venues_public', true) ? 'FULL' : 'PRIVATE'),
    visitedVenuesPublic: optBoolean(profile, 'visited_venues_public', true),
    profileRevision: optInt(profile, 'profile_revision', 1),
    updatedAtMillis: optInt(profile, 'updated_at', 0),
    avatarUrl: optionalString(profile, 'avatar_url'),
    usageCount: optInt(profile, 'usage_count', 0),
    lastUsedAtMillis: optionalLong(profile, 'last_used_at'),
    setupVersion: optInt(profile, 'setup_version', 0),
    // Sent by servers that count them (contract 五, 在所有设备上退出登录); null otherwise.
    accountSessionCount: profile.account_session_count === undefined || profile.account_session_count === null
      ? null : optInt(profile, 'account_session_count', 0),
    // Devices that keep this profile without an account (1.4.0, 在此设备上记住这份资料); null from
    // a server before it, and for a bound profile.
    memoryDeviceCount: profile.memory_device_count === undefined || profile.memory_device_count === null
      ? null : optInt(profile, 'memory_device_count', 0),
    // In 不允许操作的玩家 (玩家操作现场队列, 1.4.0); null from a server before it.
    playerQueueActionsBlocked: typeof profile.player_queue_actions_blocked === 'boolean' ? profile.player_queue_actions_blocked : null
  }))
}

/** The terminal's report (contract 四); null from a server that does not send it. */
function parseTerminalStatus(source) {
  if (!isObject(source)) return null
  const offline = Array.isArray(source.today_offline) ? source.today_offline.filter(isObject)
    .map((span) => ({ from: optionalLong(span, 'from'), until: optionalLong(span, 'until') }))
    .filter((span) => span.from !== null) : []
  const battery = source.battery_percent === null || source.battery_percent === undefined
    ? null : Math.min(100, Math.max(0, optInt(source, 'battery_percent', 0)))
  return {
    online: optBoolean(source, 'online', false),
    lastContactAtMillis: optionalLong(source, 'last_contact_at'),
    lastSuccessfulSyncAtMillis: optionalLong(source, 'last_successful_sync_at'),
    batteryPercent: battery,
    charging: source.charging === true ? true : source.charging === false ? false : null,
    appVersion: optionalString(source, 'app_version'),
    appBuild: source.app_build === null || source.app_build === undefined ? null : optInt(source, 'app_build', 0),
    deviceModel: optionalString(source, 'device_model'),
    androidVersion: optionalString(source, 'android_version'),
    lastSyncError: optionalString(source, 'last_sync_error'),
    sizeLevel: source.size_level === null || source.size_level === undefined ? null : optInt(source, 'size_level', 0),
    // How many sizes the terminal offers (size_level_count), where a server forwards it; null otherwise.
    sizeLevels: source.size_level_count === null || source.size_level_count === undefined ? null : optInt(source, 'size_level_count', 0),
    terminalName: optionalString(source, 'terminal_name'),
    venueName: optionalString(source, 'venue_name'),
    todayOfflineCount: optInt(source, 'today_offline_count', 0),
    todayOfflineMinutes: optInt(source, 'today_offline_minutes', 0),
    todayOffline: offline
  }
}

/** parseOverview of ManagementApi.kt, with the additions of the contract. */
export function parseOverview(source) {
  const data = isObject(source) ? source : {}
  const venue = isObject(data.venue) ? data.venue : {}
  const terminal = isObject(data.terminal) ? data.terminal : {}
  const queue = isObject(data.queue) ? data.queue : {}
  const capabilities = isObject(data.capabilities) ? data.capabilities : {}
  const queueRules = isObject(queue.queue_rules)
    ? Object.fromEntries(Object.entries(queue.queue_rules).map(([key, value]) => [key, value === true]))
    : {}
  const policy = isObject(queue.terminal_policy) ? queue.terminal_policy : {}
  const settings = isObject(queue.terminal_settings) ? queue.terminal_settings : {}
  const groups = Array.isArray(settings.machine_groups)
    ? settings.machine_groups.map((group, index) => {
      if (!isObject(group)) return null
      const id = optionalString(group, 'id')
      return id ? { id, name: optString(group, 'name', `分组 ${index + 1}`) } : null
    }).filter(Boolean)
    : []
  const rollback = isObject(data.rollback) ? data.rollback : isObject(queue.rollback) ? queue.rollback : null
  const policyValue = (name, ruleName) => optBoolean(policy, name, queueRules[ruleName] ?? true)
  return {
    // 查看测试数据 (1.4.0): sessionId the test to name, ready once its terminal uploaded a queue,
    // viewing whether this answer comes from it (ManagementTestSession).
    testSession: isObject(data.test_session) ? {
      thisTerminal: optBoolean(data.test_session, 'this_terminal', false),
      sessionId: optionalString(data.test_session, 'session_id'),
      ready: optBoolean(data.test_session, 'ready', false),
      viewing: optBoolean(data.test_session, 'viewing', false)
    } : null,
    venueName: optionalString(venue, 'name') || '未命名机厅',
    venueCode: optionalString(venue, 'code'),
    terminalName: optionalString(terminal, 'name'),
    terminalOnline: optBoolean(terminal, 'online', false),
    terminalLastSeenAtMillis: optionalLong(terminal, 'last_seen_at'),
    queueId: optString(queue, 'queue_id', ''),
    queueRevision: optInt(queue, 'revision', 0),
    machineConfigurationRevision: optInt(queue, 'machine_configuration_revision', 1),
    receivedAtMillis: optInt(queue, 'received_at', 0),
    handledCommandIds: Array.isArray(queue.handled_command_ids)
      ? new Set(queue.handled_command_ids.map((id) => String(id ?? '').trim().toLowerCase()).filter(Boolean))
      : null,
    registrationOpen: optBoolean(queue, 'registration_open', true),
    queueRules,
    terminalPolicy: {
      supported: optBoolean(policy, 'supported', false),
      managementAppBound: optBoolean(policy, 'management_app_bound', false),
      revision: Math.max(0, optInt(policy, 'revision', 0)),
      allowOnlineRegistration: policyValue('allow_online_registration', 'allow_online_registration'),
      allowDeferOneRound: policyValue('allow_defer_one_round', 'allow_defer_one_round'),
      allowTemporaryLeave: policyValue('allow_temporary_leave', 'allow_temporary_leave'),
      oneBotSyncEnabled: optBoolean(policy, 'onebot_sync_enabled', false)
    },
    terminalSettings: {
      supported: optBoolean(settings, 'supported', false),
      revision: Math.max(0, optInt(settings, 'revision', 0)),
      showCommonPlayPreview: optBoolean(settings, 'show_common_play_preview', true),
      registrationControlOpen: optBoolean(queue, 'registration_open', true),
      businessHours: parseBusinessHours(settings.business_hours) || defaultBusinessHours(),
      machineGroups: groups.length ? groups : [{ id: DEFAULT_MACHINE_GROUP_ID, name: DEFAULT_MACHINE_GROUP_NAME }],
      defaultMachineGroupId: optString(settings, 'default_machine_group_id', DEFAULT_MACHINE_GROUP_ID),
      pairedMachineQueue: parsePairedMachineQueueConfiguration(settings.paired_machine_queue_settings)
    },
    machines: parseMachines(queue.machines),
    profiles: parseProfiles(data.profiles),
    capabilities: {
      queueReadAll: optBoolean(capabilities, 'QUEUE_READ_ALL', true),
      queueEditAll: optBoolean(capabilities, 'QUEUE_EDIT_ALL', true),
      queueReorder: optBoolean(capabilities, 'QUEUE_REORDER', true),
      registrationControl: optBoolean(capabilities, 'REGISTRATION_CONTROL', false),
      machineStatusEdit: optBoolean(capabilities, 'MACHINE_STATUS_EDIT', false),
      machineConfigurationEdit: optBoolean(capabilities, 'MACHINE_CONFIGURATION_EDIT', false),
      businessHoursEdit: optBoolean(capabilities, 'BUSINESS_HOURS_EDIT', false),
      commonPlayPreviewEdit: optBoolean(capabilities, 'COMMON_PLAY_PREVIEW_EDIT', false),
      pairedMachineQueueEdit: optBoolean(capabilities, 'PAIRED_MACHINE_QUEUE_EDIT', false),
      allowsPassingEdit: optBoolean(capabilities, 'ALLOWS_PASSING_EDIT', false),
      fixedPairPassingEdit: optBoolean(capabilities, 'FIXED_PAIR_PASSING_EDIT', false),
      profileReadPrivate: optBoolean(capabilities, 'PROFILE_READ_PRIVATE', true),
      profileEditAll: optBoolean(capabilities, 'PROFILE_EDIT_ALL', true),
      profileDelete: optBoolean(capabilities, 'PROFILE_DELETE', false),
      profileResetPassword: optBoolean(capabilities, 'PROFILE_RESET_PASSWORD', true),
      terminalPolicyEdit: optBoolean(capabilities, 'TERMINAL_POLICY_EDIT', true),
      auditRead: optBoolean(capabilities, 'AUDIT_READ', true),
      // The additions, true only where the terminal's last upload shows it can carry them out
      // (contract, 服务端实现时的调整 2); false from older servers. See TERMINAL_NOT_UPDATED.
      commandQueue: optBoolean(capabilities, 'COMMAND_QUEUE', false),
      venueNamesEdit: optBoolean(capabilities, 'VENUE_NAMES_EDIT', false),
      terminalSizeEdit: optBoolean(capabilities, 'TERMINAL_SIZE_EDIT', false),
      terminalUpdateCheck: optBoolean(capabilities, 'TERMINAL_UPDATE_CHECK', false),
      profileCreate: optBoolean(capabilities, 'PROFILE_CREATE', false),
      profileQqEdit: optBoolean(capabilities, 'PROFILE_QQ_EDIT', false),
      playerAccountUnbind: optBoolean(capabilities, 'PLAYER_ACCOUNT_UNBIND', false),
      batchTemporaryRegistrations: optBoolean(capabilities, 'BATCH_TEMPORARY_REGISTRATIONS', false),
      queueRollback: optBoolean(capabilities, 'QUEUE_ROLLBACK', false),
      playerAccountSignOut: optBoolean(capabilities, 'PLAYER_ACCOUNT_SIGN_OUT', false),
      // The rest as the server names them, for capabilities added later.
      raw: { ...capabilities }
    },
    // Additions (docs/plans/management-additions-api-2026-12.md); absent from older servers.
    pendingCommandCount: Math.max(0, optInt(data, 'pending_command_count', 0)),
    terminalStatus: parseTerminalStatus(data.terminal_status),
    rollback: rollback ? {
      queueId: optionalString(rollback, 'queue_id'),
      availableSinceMillis: optionalLong(rollback, 'available_since'),
      latestEventId: optionalString(rollback, 'latest_event_id')
    } : null,
    logDates: Array.isArray(data.log_dates)
      ? [...new Set(data.log_dates.filter((date) => typeof date === 'string').map((date) => date.trim())
        .filter((date) => /^\d{4}-\d{2}-\d{2}$/.test(date) && !Number.isNaN(Date.parse(`${date}T00:00:00Z`))))]
      : [],
    // 玩家操作现场队列 (1.4.0, contract 二.4): the row of 设置; null from a server before it.
    playerQueueActions: isObject(data.player_queue_actions) ? {
      enabled: optBoolean(data.player_queue_actions, 'enabled', false),
      validity: playerQueueActionValidity(data.player_queue_actions.validity),
      terminalSupported: optBoolean(data.player_queue_actions, 'terminal_supported', false)
    } : null
  }
}

// --- 玩家操作现场队列 (1.4.0; docs/plans/remote-player-operations-contract-2026-12.md 一, 二) -----

/** 有效时间, in the order of the settings page. */
export const PLAYER_QUEUE_ACTION_VALIDITIES = ['HOURS_1', 'HOURS_2', 'HOURS_3', 'HOURS_5', 'TODAY', 'UNLIMITED']

function playerQueueActionValidity(value) {
  const text = typeof value === 'string' ? value.trim().toUpperCase() : ''
  return PLAYER_QUEUE_ACTION_VALIDITIES.includes(text) ? text : 'HOURS_2'
}

/** The settings and 不允许操作的玩家 (GET and PUT /api/queue-management/player-queue-actions). */
export function parsePlayerQueueActions(source) {
  const data = isObject(source) ? source : {}
  return {
    enabled: optBoolean(data, 'enabled', false),
    validity: playerQueueActionValidity(data.validity),
    revision: optInt(data, 'revision', 0),
    terminalSupported: optBoolean(data, 'terminal_supported', false),
    blocked: Array.isArray(data.blocked) ? data.blocked.filter(isObject).map((profile) => ({
      id: optString(profile, 'profile_id', ''),
      publicPlayerId: optionalString(profile, 'public_player_id'),
      nickname: optString(profile, 'nickname', '未命名玩家'),
      qqNumber: optionalString(profile, 'qq_number'),
      avatarUrl: optionalString(profile, 'avatar_url') || optionalString(profile, 'avatar'),
      addedAtMillis: optionalLong(profile, 'added_at')
    })).filter((profile) => profile.id) : []
  }
}

/** The fields of a command as serialize_command sends them (parseCommandResult, with the additions). */
export function parseCommandResult(source) {
  const data = isObject(source) ? source : {}
  return {
    commandId: optString(data, 'command_id', ''),
    type: optionalString(data, 'type'),
    status: optString(data, 'status', 'PENDING'),
    detail: optionalString(data, 'result_detail') || optionalString(data, 'error'),
    completedAtMillis: data.completed_at === null || data.completed_at === undefined ? null : Number(data.completed_at),
    resultSource: optionalString(data, 'result_source'),
    // ROLLBACK_PREVIEW and others answer with an object (contract 五).
    resultPayload: isObject(data.result_payload) ? data.result_payload : null
  }
}

/** One command of 等待执行的操作 (contract 二). */
export function parseListedCommand(source) {
  return {
    commandId: optString(source, 'command_id', ''),
    type: optionalString(source, 'type'),
    state: optString(source, 'state', '').toUpperCase(),
    title: optString(source, 'title', ''),
    subject: optString(source, 'subject', ''),
    sourceLabel: optString(source, 'source_label', ''),
    createdAtMillis: optionalLong(source, 'created_at'),
    completedAtMillis: optionalLong(source, 'completed_at'),
    resultDetail: optionalString(source, 'result_detail'),
    cancellable: optBoolean(source, 'cancellable', false),
    sentHere: optBoolean(source, 'sent_here', false)
  }
}

export function parseCommandList(source) {
  const data = isObject(source) ? source : {}
  return {
    waiting: Array.isArray(data.waiting) ? data.waiting.filter(isObject).map(parseListedCommand).filter((item) => item.commandId.trim()) : [],
    recent: Array.isArray(data.recent) ? data.recent.filter(isObject).map(parseListedCommand).filter((item) => item.commandId.trim()) : [],
    serverTimeMillis: optionalLong(data, 'server_time') || Date.now()
  }
}

/** An operation of the visual log (END_ROUND and the like), or null. */
function logOperation(value) {
  const text = typeof value === 'string' ? value.trim().toUpperCase() : ''
  return /^[A-Z][A-Z_]*$/.test(text) ? text : null
}

/** parseLogs of ManagementApi.kt. */
export function parseLogs(source) {
  const data = isObject(source) ? source : {}
  const logs = Array.isArray(data.logs) ? data.logs.filter(isObject).map((log) => ({
    cursor: optInt(log, 'cursor', 0),
    eventId: optString(log, 'event_id', ''),
    occurredAtMillis: optInt(log, 'occurred_at', 0),
    machineId: optionalString(log, 'machine_id'),
    machineName: optionalString(log, 'machine_name'),
    type: optString(log, 'type', ''),
    title: optString(log, 'title', '队列事件'),
    detail: optString(log, 'detail', ''),
    operationSource: optString(log, 'operation_source', 'UNKNOWN'),
    registrationIds: Array.isArray(log.registration_ids) ? log.registration_ids.filter((id) => typeof id === 'string' && id.trim()) : [],
    // Which queue the entry belongs to, where the server says (a day's logs span queues).
    queueId: optionalString(log, 'queue_id'),
    // SETTINGS / PLAYER_PROFILE / SYSTEM for the terminal's own records (contract 八).
    kind: optionalString(log, 'kind'),
    // MANAGEMENT for such a record; null for the public queue log.
    visibility: optionalString(log, 'visibility'),
    // The visual log (1.4.0, docs/plans/log-visualisation-2026-12.md), read as the website reads
    // it (normalizeLogEvent), so that both draw their rows with the same parts: the operation
    // (its icon), the entry that caused this one (it goes under that one), the name tiles, and
    // whether the server keeps the queue right after it. occurredAt is the time those parts read.
    occurredAt: optInt(log, 'occurred_at', 0) || null,
    operation: logOperation(log.operation),
    parentEventId: optionalString(log, 'parent_event_id'),
    subjects: normalizeLogSubjects(log.subjects),
    hasLayout: log.has_layout === true,
    // The player who did it from a phone or a computer (玩家操作现场队列, contract 七): the
    // detail's “由“北川”操作。” opens their profile.
    actorProfileId: optionalString(log, 'actor_profile_id'),
    actorName: optionalString(log, 'actor_name')
  })) : []
  const next = optInt(data, 'next_cursor', 0)
  return { logs, nextCursor: next > 0 ? next : null }
}

/** Every registration of [overview], playing and waiting, machine by machine. */
export function allRegistrations(overview) {
  return overview ? overview.machines.flatMap((machine) => [...machine.playing, ...machine.waiting]) : []
}
