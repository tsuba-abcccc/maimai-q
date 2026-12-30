// The management interface of the venue server, as the web management console uses it
// (docs/plans/management-additions-api-2026-12.md). Mirrors the management app's ManagementApi.kt
// (android/app/src/main/java/com/abcccc/maimaiqueue/ManagementApi.kt): the same requests and
// fields, so that both clients send the same commands. Differences of the web console:
//
// - It signs in with a cookie session (contract chapter 三): the server sets an HttpOnly cookie,
//   the page never sees or keeps the management token. Every request other than GET carries the
//   session's check value in X-CSRF-Token, kept in memory only and read again from
//   GET /session after a reload.
// - The server is the page's own origin (/api/…), unless VITE_QUEUE_MANAGEMENT_API_URL names a
//   root for a split deployment. No server address is written into the code.
import { MACHINE_ONLY_ACTIONS, parseCommandResult, parseCommandList, parseLogs, parseOverview, parsePlayerQueueActions, terminalSettingsMachineJson, businessHoursJson } from './model.js'

const API_ROOT = (import.meta.env.VITE_QUEUE_MANAGEMENT_API_URL || '').trim().replace(/\/+$/, '')
const MANAGEMENT = `${API_ROOT}/api/queue-management`
const TIMEOUT_MS = 15000

/** A refusal of the server: its own sentence in [message], the HTTP [status], its [code]. */
export class ManageApiError extends Error {
  constructor(status, message, code = null, data = null) {
    super(message)
    this.status = status
    this.code = code
    this.data = data
  }
}

/** The request did not reach the server, or no answer came back (no network, server down, timeout). */
export class ManageNetworkError extends Error {
  constructor(kind) {
    super(kind === 'timeout' ? '连接服务端超时。' : '无法连接服务端。')
    this.kind = kind
  }
}

let venueId = null
let contextSerial = 0
const contextControllers = new Set()

function abortContextRequests() {
  for (const controller of contextControllers) controller.abort()
  contextControllers.clear()
}

export function setVenue(id) {
  venueId = id
  contextSerial += 1
  abortContextRequests()
}

let csrfToken = ''
let unauthorizedHandler = null
/** 查看测试数据 (1.4.0): the test sync every request names; null for the venue's own data. */
let testSessionId = null
let testEndedHandler = null
/** The header that names the test a request belongs to (ManagementApi.kt's MANAGEMENT_TEST_SESSION_HEADER). */
const TEST_SESSION_HEADER = 'X-Queue-Test-Session'
/** The server's code for a request of a test that has ended. */
export const TEST_SESSION_ENDED = 'TEST_SESSION_ENDED'

export function setCsrfToken(token) {
  csrfToken = token || ''
}

/** Called with the server's sentence and code when a request finds the session ended (401). */
export function onUnauthorized(handler) {
  unauthorizedHandler = handler
}

/** The test sync the requests name from now on (查看测试数据); null for the venue's data. */
export function setTestSession(sessionId) {
  testSessionId = sessionId || null
  contextSerial += 1
  abortContextRequests()
}

/**
 * Called with the test named when the server says it has ended. Called after the request's own
 * caller has heard of the refusal, so that an operation names itself in the banner first.
 */
export function onTestEnded(handler) {
  testEndedHandler = handler
}

export function requestId() {
  if (globalThis.crypto?.randomUUID) return globalThis.crypto.randomUUID()
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (character) => {
    const random = Math.random() * 16 | 0
    return (character === 'x' ? random : (random & 0x3) | 0x8).toString(16)
  })
}

async function request(url, { method = 'GET', body, session = false, venue = false } = {}) {
  const controller = new AbortController()
  const followsContext = !session
  if (followsContext) contextControllers.add(controller)
  const timer = setTimeout(() => controller.abort(), TIMEOUT_MS)
  const headers = { Accept: 'application/json' }
  if (body !== undefined) headers['Content-Type'] = 'application/json; charset=utf-8'
  if (method !== 'GET' && csrfToken) headers['X-CSRF-Token'] = csrfToken
  // The sign-in and the notification settings are the venue's, test or not ([session], [venue]).
  const serial = contextSerial
  if (!session && !venue && venueId) headers['X-Queue-Venue-ID'] = venueId
  const named = session || venue ? null : testSessionId
  if (named) headers[TEST_SESSION_HEADER] = named
  let response
  try {
    response = await fetch(url, {
      method,
      headers,
      body: body === undefined ? undefined : JSON.stringify(body),
      credentials: 'include',
      cache: 'no-store',
      signal: controller.signal
    })
  } catch (error) {
    if (error?.name === 'AbortError' && !session && contextSerial !== serial) {
      throw new ManageApiError(409, '机厅已切换。', 'CONTEXT_CHANGED')
    }
    throw new ManageNetworkError(error?.name === 'AbortError' ? 'timeout' : 'network')
  } finally {
    clearTimeout(timer)
    if (followsContext) contextControllers.delete(controller)
  }
  const text = await response.text().catch(() => '')
  let data = {}
  if (text) {
    try {
      data = JSON.parse(text)
    } catch {
      data = {}
    }
  }
  if (!session && contextSerial !== serial) throw new ManageApiError(409, '机厅已切换。', 'CONTEXT_CHANGED')
  if (!response.ok) {
    const message = (typeof data.error === 'string' && data.error.trim()) ||
      `服务端返回错误（HTTP ${response.status}），请稍后重试。`
    const error = new ManageApiError(response.status, message, data.code || null, data)
    // An ended session anywhere but at the sign-in itself sends the page back to 登录.
    if (response.status === 401 && !session && unauthorizedHandler) unauthorizedHandler(message, error.code)
    // Never answered from the venue's data instead: the page goes back to it itself.
    if (error.code === TEST_SESSION_ENDED && named && testEndedHandler) {
      const handler = testEndedHandler
      setTimeout(() => handler(named), 0)
    }
    throw error
  }
  return data
}

function query(parameters) {
  const parts = Object.entries(parameters)
    .filter(([, value]) => value !== undefined && value !== null && value !== '')
    .map(([key, value]) => `${encodeURIComponent(key)}=${encodeURIComponent(value)}`)
  return parts.length ? `?${parts.join('&')}` : ''
}

// --- session (contract 三) ---------------------------------------------------------------------

/** {csrf_token, expires_at, remember} while signed in; a ManageApiError 401 otherwise. */
export function readSession() {
  return request(`${MANAGEMENT}/session`, { session: true })
}

export function signIn(token, remember) {
  return request(`${MANAGEMENT}/session`, { method: 'POST', body: { token, remember: Boolean(remember) }, session: true })
}

export function signOut() {
  return request(`${MANAGEMENT}/session`, { method: 'DELETE', session: true })
}

// Instance-level routes use explicit path IDs. Never attach the queue opened behind the page.
export async function directory() {
  const data = await request(`${MANAGEMENT}/venues`, { venue: true })
  if (!data.instance?.instance_id || !Array.isArray(data.venues) ||
    !data.venues.every((v) => v.id && v.code && ['ACTIVE','DISABLED'].includes(v.status))) {
    throw new ManageApiError(502, '无法读取机厅列表，请检查服务端版本。')
  }
  return data
}

export function venueRequest(path, method = 'GET', body) {
  if (testSessionId) throw new ManageApiError(409, '请先返回正式数据。')
  return request(`${MANAGEMENT}/${path}`, { method, body, venue: true })
}

export function venueUsage(profileId) {
  return request(`${MANAGEMENT}/profiles/${encodeURIComponent(profileId)}/venue-usage`)
}

// --- reading ----------------------------------------------------------------------------------

/** The overview, parsed as ManagementApi.parseOverview parses it; [raw] is the JSON as received. */
export async function fetchOverviewRaw() {
  return request(`${MANAGEMENT}/overview`)
}

export async function fetchOverview() {
  return parseOverview(await fetchOverviewRaw())
}

/**
 * A page of 操作日志. [queueId] the current queue, or [date] (YYYY-MM-DD, the venue's day) for
 * every queue of that day (contract 八); [source] a log source or ALL; [registrationId] only the
 * entries of one registration (a registration's 查看日志).
 */
export async function fetchLogs({ queueId, date = null, before = null, limit = 50, source = null, machine = null, group = null, registrationId = null } = {}) {
  const parameters = {
    queue_id: date ? undefined : queueId,
    date: date || undefined,
    limit: Math.min(Math.max(limit, 1), 100),
    source: source && source !== 'ALL' ? source : undefined,
    // 机台 and 类别 (log categories 一, 1.4.0).
    machine: machine && machine !== 'ALL' ? machine : undefined,
    group: group && group !== 'ALL' ? group : undefined,
    registration_id: registrationId?.trim() || undefined,
    before: before ?? undefined
  }
  return parseLogs(await request(`${MANAGEMENT}/logs${query(parameters)}`))
}

/**
 * One entry of 操作日志 with the queue right after it (GET /logs/<event_id>, the visual log): the
 * entry's layout as the server sends it, null where it has none (an entry of an older terminal).
 */
export async function fetchLogLayout(eventId) {
  const data = await request(`${MANAGEMENT}/logs/${encodeURIComponent(eventId)}`)
  return data?.log?.layout ?? null
}

export async function fetchCommand(commandId) {
  return parseCommandResult(await request(`${MANAGEMENT}/commands/${encodeURIComponent(commandId)}`))
}

/** 等待执行的操作 (contract 二): {waiting, recent, serverTime}. */
export async function listCommands(recentSeconds = 600) {
  return parseCommandList(await request(`${MANAGEMENT}/commands${query({ recent_seconds: recentSeconds })}`))
}

/** Withdraws a command the terminal has not taken yet; refusals are ManageApiErrors with a code. */
export async function cancelCommand(commandId) {
  return request(`${MANAGEMENT}/commands/${encodeURIComponent(commandId)}/cancel`, { method: 'POST', body: {} })
}

/** The public version list of the venue server (/api/versions). */
export function fetchVersions() {
  return request(`${API_ROOT}/api/versions`)
}

// --- queue operations (ManagementApi.kt) -------------------------------------------------------

export async function checkIn({ registrationId, expectedQueueId, expectedMachineId, expectedPosition, expectedPendingCheckIn, expectedMachineConfigurationRevision, reason = '' }) {
  return parseCommandResult(await request(`${MANAGEMENT}/commands`, {
    method: 'POST',
    body: {
      request_id: requestId(),
      operation: 'CHECK_IN',
      registration_id: registrationId,
      expected_queue_id: expectedQueueId,
      expected_machine_id: expectedMachineId,
      expected_position: expectedPosition,
      expected_pending_check_in: expectedPendingCheckIn,
      expected_machine_configuration_revision: expectedMachineConfigurationRevision,
      reason: reason.trim() || '管理端立即签到'
    }
  }))
}

export async function createRegistration({ profileId, expectedQueueId, machineId, machineStableId = null, preference = null, expectedMachineConfigurationRevision, reason = '' }) {
  const body = {
    request_id: requestId(),
    profile_id: profileId,
    expected_queue_id: expectedQueueId,
    expected_machine_id: machineId,
    expected_machine_configuration_revision: expectedMachineConfigurationRevision,
    reason: reason.trim() || '管理端创建登记'
  }
  if (machineStableId) body.expected_machine_stable_id = machineStableId
  if (preference) body.preference = preference
  return parseCommandResult(await request(`${MANAGEMENT}/registrations`, { method: 'POST', body }))
}

/**
 * A terminal queue action (ManagementApi.terminalQueueAction). [request] as
 * ManagementTerminalActionRequest: {action, machine, registrationIds, profileId, friendProfileId,
 * displayId, preference, targetMachine, sourcePositionIndex, destinationPositionIndex,
 * desiredWaitingPositions, desiredRegistrationOrder, noShowResolution,
 * startNextWhenPlayingBecomesEmpty (default true), advanceWhenPlayingEmpty, count, reason,
 * alsoQueuesAtPairedMachine}. Actions on the whole machine (结束本轮 …) send no registration IDs:
 * the server refuses them there.
 */
export async function terminalQueueAction(overview, requestOptions) {
  const machineOnly = MACHINE_ONLY_ACTIONS.has(requestOptions.action)
  const machine = requestOptions.machine
  if (!machine.stableId) throw new ManageApiError(409, '无法确认目标机台，请刷新后重试。')
  const body = {
    request_id: requestId(),
    expected_queue_id: overview.queueId,
    expected_queue_revision: overview.queueRevision,
    expected_machine_configuration_revision: overview.machineConfigurationRevision,
    expected_management_policy_revision: overview.terminalPolicy.revision,
    action: requestOptions.action,
    machine_id: machine.id,
    expected_machine_stable_id: machine.stableId,
    expected_playing_registration_ids: machine.playing.map((registration) => registration.registrationId),
    expected_waiting_positions: machine.waitingPositions.map((position) => position.registrations.map((registration) => registration.registrationId)),
    registration_ids: machineOnly ? [] : (requestOptions.registrationIds || [])
  }
  if (requestOptions.profileId) body.profile_id = requestOptions.profileId
  if (requestOptions.friendProfileId) body.friend_profile_id = requestOptions.friendProfileId
  if (requestOptions.displayId?.trim()) body.display_id = requestOptions.displayId.trim()
  if (requestOptions.preference) body.preference = requestOptions.preference
  if (requestOptions.targetMachine) {
    if (!requestOptions.targetMachine.stableId) throw new ManageApiError(409, '无法确认要转入的机台，请刷新后重试。')
    body.target_machine_id = requestOptions.targetMachine.id
    body.expected_target_machine_stable_id = requestOptions.targetMachine.stableId
  }
  if (requestOptions.sourcePositionIndex != null) body.source_position_index = requestOptions.sourcePositionIndex
  if (requestOptions.destinationPositionIndex != null) body.destination_position_index = requestOptions.destinationPositionIndex
  if (requestOptions.desiredWaitingPositions) body.desired_waiting_positions = requestOptions.desiredWaitingPositions
  if (requestOptions.desiredRegistrationOrder) body.desired_registration_order = requestOptions.desiredRegistrationOrder
  if (requestOptions.noShowResolution) body.no_show_resolution = requestOptions.noShowResolution
  if (requestOptions.alsoQueuesAtPairedMachine != null) body.also_queues_at_paired_machine = requestOptions.alsoQueuesAtPairedMachine
  // 批量创建临时登记 (contract 五): how many, 1 to what the machine can still take.
  if (requestOptions.count != null) body.count = requestOptions.count
  body.start_next_when_playing_becomes_empty = requestOptions.startNextWhenPlayingBecomesEmpty !== false
  body.advance_when_playing_empty = requestOptions.advanceWhenPlayingEmpty === true
  body.reason = (requestOptions.reason || '').trim() || '管理端执行现场终端队列操作'
  return parseCommandResult(await request(`${MANAGEMENT}/terminal-actions`, { method: 'POST', body }))
}

/**
 * 批量创建临时登记 (C6, contract 五): [count] temporary registrations on [machine] at once, numbered
 * as the terminal numbers them (ManagementApi.batchCreateTemporaryRegistrations).
 */
export const BATCH_CREATE_ACTION = 'BATCH_CREATE_TEMPORARY_REGISTRATIONS'

export function batchCreateTemporaryRegistrations(overview, machine, count) {
  return terminalQueueAction(overview, {
    action: BATCH_CREATE_ACTION,
    machine,
    registrationIds: [],
    count,
    startNextWhenPlayingBecomesEmpty: true,
    advanceWhenPlayingEmpty: false,
    reason: '管理端批量创建临时登记'
  })
}

/** A registration's own operation (ManagementApi.queueAction, /queue-commands). */
export async function queueAction({ profileId = null, operation, queueId, registration, machine, preference = null, targetMachine = null, machineConfigurationRevision, allowsPassing = null }) {
  const body = {
    request_id: requestId(),
    operation,
    expected_queue_id: queueId,
    expected_registration_id: registration.registrationId,
    expected_machine_id: machine.id,
    expected_position: registration.position,
    expected_fixed_pair_id: registration.fixedPairId ?? null,
    expected_absence_status: registration.deferredOnce ? 'DEFER_ONE_ROUND'
      : registration.skipsOneTurn ? 'SKIP_ONE_TURN'
        : registration.temporarilyAway ? 'TEMPORARILY_AWAY' : 'NONE',
    expected_temporary_away_skipped_turns: registration.temporaryAwaySkippedTurns,
    expected_pending_check_in: registration.pendingCheckIn,
    expected_machine_configuration_revision: machineConfigurationRevision
  }
  if (profileId) body.profile_id = profileId
  if (machine.stableId) body.expected_machine_stable_id = machine.stableId
  if (targetMachine?.stableId) body.expected_target_machine_stable_id = targetMachine.stableId
  if (targetMachine) body.target_machine_id = targetMachine.id
  if (preference) body.preference = preference
  if (allowsPassing != null) body.allows_passing = allowsPassing
  return parseCommandResult(await request(`${MANAGEMENT}/queue-commands`, { method: 'POST', body }))
}

export async function reorderQueue({ queueId, machine, expectedOrder, desiredOrder, machineConfigurationRevision }) {
  const body = {
    request_id: requestId(),
    expected_queue_id: queueId,
    machine_id: machine.id,
    expected_machine_configuration_revision: machineConfigurationRevision,
    expected_registration_order: expectedOrder,
    registration_order: desiredOrder,
    reason: '管理端调整等待顺序'
  }
  if (machine.stableId) body.expected_machine_stable_id = machine.stableId
  return parseCommandResult(await request(`${MANAGEMENT}/queue-reorders`, { method: 'POST', body }))
}

// --- player profiles ---------------------------------------------------------------------------

/**
 * Sends only the fields given: the server keeps every other field as it holds it now (the app's
 * updateProfile). [qqNumber] is sent only when it changed. A QQ number cannot be cleared: where
 * the profile has one, the server (400) and the terminal refuse an empty one with “请输入 QQ 号。”
 * (contract, 服务端实现时的调整 4).
 */
export async function updateProfile(profileId, { nickname, gender, defaultPreference, qqVisibility, terminalEditingAllowed, venueVisitVisibility, visitedVenuesPublic, qqNumber } = {}) {
  const body = { request_id: requestId() }
  if (nickname != null) body.nickname = nickname.trim()
  if (gender != null) body.gender = gender
  if (defaultPreference != null) body.default_preference = defaultPreference
  if (qqVisibility != null) body.qq_visibility = qqVisibility
  if (terminalEditingAllowed != null) body.terminal_editing_allowed = terminalEditingAllowed
  if (venueVisitVisibility != null) body.venue_visit_visibility = venueVisitVisibility
  if (visitedVenuesPublic != null) body.visited_venues_public = visitedVenuesPublic
  if (qqNumber != null) body.qq_number = qqNumber.trim()
  return parseCommandResult(await request(`${MANAGEMENT}/profiles/${encodeURIComponent(profileId)}`, { method: 'PATCH', body }))
}

export async function deleteProfile(profileId, { expectedProfileRevision, expectedUpdatedAtMillis, reason = '' }) {
  return parseCommandResult(await request(`${MANAGEMENT}/profiles/${encodeURIComponent(profileId)}`, {
    method: 'DELETE',
    body: {
      request_id: requestId(),
      expected_profile_revision: expectedProfileRevision,
      expected_updated_at: expectedUpdatedAtMillis,
      reason: reason.trim() || '管理端删除玩家资料',
      confirm: true
    }
  }))
}

/** 修改密码: the server's own sentence, or 玩家账户密码已修改。 */
export async function updatePassword(profileId, password, confirmation) {
  const data = await request(`${MANAGEMENT}/profiles/${encodeURIComponent(profileId)}/password`, {
    method: 'POST',
    body: { new_password: password, new_password_confirmation: confirmation }
  })
  return (typeof data.detail === 'string' && data.detail.trim()) || '玩家账户密码已修改。'
}

/** 创建玩家资料 (contract 五): the server makes the profile ID; a command to follow. */
export async function createProfile({ nickname, gender, defaultPreference, qqNumber = null, qqVisibility = null }) {
  const body = { request_id: requestId(), nickname: nickname.trim(), gender, default_preference: defaultPreference }
  // The visibility is sent only with a QQ number (createPlayerProfile).
  if (qqNumber?.trim()) {
    body.qq_number = qqNumber.trim()
    if (qqVisibility) body.qq_visibility = qqVisibility
  }
  return parseCommandResult(await request(`${MANAGEMENT}/profiles`, { method: 'POST', body }))
}

/** 解除玩家账户绑定 (contract 五): a command to follow. */
export async function unbindAccount(profileId) {
  return parseCommandResult(await request(`${MANAGEMENT}/profiles/${encodeURIComponent(profileId)}/unbind-account`, {
    method: 'POST',
    body: { request_id: requestId() }
  }))
}

/**
 * 在所有设备上退出登录 (contract 五): done by the server at once ({ok, revoked_count}); returns the
 * number of sessions it ended, or null where it does not say (ManagementApi.signOutEverywhere).
 */
export async function signOutEverywhere(profileId) {
  const answer = await request(`${MANAGEMENT}/profiles/${encodeURIComponent(profileId)}/sign-out-everywhere`, {
    method: 'POST',
    body: { request_id: requestId() }
  })
  const key = ['count', 'revoked_count', 'signed_out', 'session_count'].find((name) => answer[name] !== undefined && answer[name] !== null)
  const count = key === undefined ? NaN : Number(answer[key])
  return Number.isInteger(count) && count >= 0 ? count : null
}

/**
 * 在所有设备上取消记住 (1.4.0): done by the server at once ({ok, ended_count}); returns the number
 * of devices, or null where it does not say (ManagementApi.forgetProfileEverywhere).
 */
export async function forgetProfileEverywhere(profileId) {
  const answer = await request(`${MANAGEMENT}/profiles/${encodeURIComponent(profileId)}/forget-everywhere`, {
    method: 'POST',
    body: { request_id: requestId() }
  })
  const count = Number(answer.ended_count)
  return Number.isInteger(count) && count >= 0 ? count : null
}

// --- settings ----------------------------------------------------------------------------------

export async function updateTerminalPolicy({ expectedQueueId, expectedPolicyRevision, managementAppBound, allowOnlineRegistration, allowDeferOneRound, allowTemporaryLeave, oneBotSyncEnabled, reason = '' }) {
  return parseCommandResult(await request(`${MANAGEMENT}/terminal-policy`, {
    method: 'PATCH',
    body: {
      request_id: requestId(),
      expected_queue_id: expectedQueueId,
      expected_policy_revision: expectedPolicyRevision,
      management_app_bound: managementAppBound,
      allow_online_registration: allowOnlineRegistration,
      allow_defer_one_round: allowDeferOneRound,
      allow_temporary_leave: allowTemporaryLeave,
      onebot_sync_enabled: oneBotSyncEnabled,
      reason: reason.trim() || '管理端更新接管的设置'
    }
  }))
}

export async function updateRegistrationAvailability({ expectedQueueId, expectedQueueRevision, expectedPolicyRevision, expectedMachineConfigurationRevision, expectedRegistrationOpen, registrationOpen, expectedRegistrationIds, confirmClearQueue, reason = '' }) {
  return parseCommandResult(await request(`${MANAGEMENT}/registration-availability`, {
    method: 'PATCH',
    body: {
      request_id: requestId(),
      expected_queue_id: expectedQueueId,
      expected_queue_revision: expectedQueueRevision,
      expected_management_policy_revision: expectedPolicyRevision,
      expected_machine_configuration_revision: expectedMachineConfigurationRevision,
      expected_registration_open: expectedRegistrationOpen,
      registration_open: registrationOpen,
      expected_registration_ids: [...expectedRegistrationIds].sort(),
      confirm_clear_queue: confirmClearQueue,
      reason: reason.trim() || (registrationOpen ? '管理端开启登记排队' : '管理端关闭登记排队')
    }
  }))
}

/**
 * The terminal's settings as a whole (ManagementApi.updateTerminalSettings). [machines] the
 * overview's machines with the configuration to send; [pairedMachineQueue] {enabled, pairs:
 * [[a, b]]} or null to leave the terminal's own.
 */
export async function updateTerminalSettings({ expectedQueueId, expectedSettingsRevision, expectedPolicyRevision, expectedMachineConfigurationRevision, expectedRegistrationOpen, showCommonPlayPreview, businessHours, machineGroups, defaultMachineGroupId, machines, reason = '', pairedMachineQueue = null }) {
  const body = {
    request_id: requestId(),
    expected_queue_id: expectedQueueId,
    expected_settings_revision: expectedSettingsRevision,
    expected_policy_revision: expectedPolicyRevision,
    expected_machine_configuration_revision: expectedMachineConfigurationRevision,
    expected_registration_open: expectedRegistrationOpen,
    show_common_play_preview: showCommonPlayPreview,
    business_hours: businessHoursJson(businessHours),
    machine_groups: machineGroups.map((group) => ({ id: group.id, name: group.name })),
    default_machine_group_id: defaultMachineGroupId,
    machines: Object.fromEntries(machines.map((machine) => [machine.id, terminalSettingsMachineJson(machine)]))
  }
  if (pairedMachineQueue) {
    body.paired_machine_queue_settings = {
      enabled: pairedMachineQueue.enabled,
      pairs: pairedMachineQueue.pairs.map(([first, second]) => [first, second])
    }
  }
  body.reason = reason.trim() || '管理端更新终端设置'
  return parseCommandResult(await request(`${MANAGEMENT}/terminal-settings`, { method: 'PATCH', body }))
}

export async function updateMachineStatus({ expectedQueueId, expectedPolicyRevision, expectedMachineConfigurationRevision, machine, operational, stopReason = null, stopReasonDetail = null, reason = '' }) {
  return parseCommandResult(await request(`${MANAGEMENT}/machine-status`, {
    method: 'PATCH',
    body: {
      request_id: requestId(),
      expected_queue_id: expectedQueueId,
      expected_management_policy_revision: expectedPolicyRevision,
      expected_machine_configuration_revision: expectedMachineConfigurationRevision,
      machine_id: machine.id,
      expected_machine_stable_id: machine.stableId,
      expected_operational: machine.operational,
      operational,
      stop_reason: stopReason ?? null,
      stop_reason_detail: stopReasonDetail ?? null,
      reason: reason.trim() || (operational ? '管理端恢复机台' : '管理端停止机台')
    }
  }))
}

/** 机厅与终端名称 (contract 五): either or both, 1–30 characters. */
export async function updateTerminalNames({ venueName = null, terminalName = null }) {
  const body = { request_id: requestId() }
  if (venueName != null) body.venue_name = venueName.trim()
  if (terminalName != null) body.terminal_name = terminalName.trim()
  return parseCommandResult(await request(`${MANAGEMENT}/terminal-names`, { method: 'PATCH', body }))
}

/** 界面大小 (contract 五): 0 to the terminal's number of sizes less one. */
export async function setTerminalSize(sizeLevel) {
  return parseCommandResult(await request(`${MANAGEMENT}/terminal-size`, {
    method: 'PATCH',
    body: { request_id: requestId(), size_level: sizeLevel }
  }))
}

/** 让现场终端检查更新 (contract 五). */
export async function checkTerminalUpdate() {
  return parseCommandResult(await request(`${MANAGEMENT}/terminal-update-check`, {
    method: 'POST',
    body: { request_id: requestId() }
  }))
}

// --- 玩家操作现场队列 (1.4.0; docs/plans/remote-player-operations-contract-2026-12.md 二) ---------
// Kept by the server itself, not the terminal: each call answers at once with the whole object
// (parsePlayerQueueActions), nothing to follow.

const PLAYER_QUEUE_ACTIONS = `${MANAGEMENT}/player-queue-actions`

export async function fetchPlayerQueueActions() {
  return parsePlayerQueueActions(await request(PLAYER_QUEUE_ACTIONS))
}

/** 保存: 409 SETTINGS_CHANGED where the settings changed since [expectedRevision] was read. */
export async function updatePlayerQueueActions({ expectedRevision, enabled, validity }) {
  return parsePlayerQueueActions(await request(PLAYER_QUEUE_ACTIONS, {
    method: 'PUT',
    body: { expected_revision: expectedRevision, enabled, validity }
  }))
}

/** 不允许操作的玩家: adds ([blocked]) or removes the profile; both may be sent again. */
export async function setPlayerQueueActionsBlocked(profileId, blocked) {
  return parsePlayerQueueActions(await request(`${PLAYER_QUEUE_ACTIONS}/blocked/${encodeURIComponent(profileId)}`, {
    method: blocked ? 'PUT' : 'DELETE'
  }))
}

// --- rollback (contract 六) --------------------------------------------------------------------

/** 查看回溯后的变化: a read-only command whose result_payload holds the changes. */
export async function requestRollbackPreview({ queueId, eventId }) {
  return parseCommandResult(await request(`${MANAGEMENT}/rollback-previews`, {
    method: 'POST',
    body: { request_id: requestId(), queue_id: queueId, event_id: eventId }
  }))
}

/** 回溯排队状态, checked by the terminal against [expectedLatestEventId]. */
export async function requestRollback({ queueId, eventId, expectedLatestEventId }) {
  return parseCommandResult(await request(`${MANAGEMENT}/rollbacks`, {
    method: 'POST',
    body: { request_id: requestId(), queue_id: queueId, event_id: eventId, expected_latest_event_id: expectedLatestEventId }
  }))
}

// --- notifications (contract 七) ---------------------------------------------------------------

/** The website's VAPID key (the player account's endpoint, which needs no sign-in). */
export async function fetchPushPublicKey() {
  const data = await request(`${API_ROOT}/api/player-account/push/public-key`, { session: true })
  return typeof data.public_key === 'string' ? data.public_key : ''
}

/** {terminal_offline, command_failed, …} of this session's subscription, as the server sends it. */
export function readPushSubscription() {
  return request(`${MANAGEMENT}/push-subscription`, { venue: true })
}

export function savePushSubscription({ subscription, terminalOffline, commandFailed }) {
  return request(`${MANAGEMENT}/push-subscription`, {
    method: 'PUT',
    body: { subscription, terminal_offline: Boolean(terminalOffline), command_failed: Boolean(commandFailed) },
    venue: true
  })
}

export function deletePushSubscription() {
  return request(`${MANAGEMENT}/push-subscription`, { method: 'DELETE', venue: true })
}
