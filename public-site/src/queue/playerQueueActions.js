// 玩家操作现场队列 on the website (1.4.0; docs/plans/remote-player-operations-2026-12.md 二.4, 三,
// 四, 5.2, 七; contract docs/plans/remote-player-operations-contract-2026-12.md 五, 六; mockups W1–W5
// of tmp/claude-work/ui-review/remote-operations/web): a signed-in player queueing here, who has
// confirmed being on site, may end the round, record a no-show, remove registrations, advance to
// a waiting position and return the playing registrations to the waiting order of other players.
//
// What may be done where follows the terminal's position menu, as the web management console
// ports it (src/manage/queue/positionSheet.js, queueTab.js); this site cannot import the console,
// so the rules and their sentences are ported here word for word. Change them only together with
// the terminal and the console. The request is the console's MANAGEMENT_QUEUE_ACTION
// (src/manage/api.js terminalQueueAction) with the fields of contract 六.
import { ref } from 'vue'
import {
  CONFIRMING_OPERATION_NOTICE,
  UNKNOWN_OPERATION_DETAIL,
  UNKNOWN_OPERATION_TITLE,
  fetchWithTimeout,
  isConnectionLost,
  retryWhileConnectionLost
} from './commandDelivery.js'
import { parseDate } from './queueSnapshot.js'

export { CONFIRMING_OPERATION_NOTICE }

// --- sentences (plan 七, contract 五, 六) --------------------------------------------------------

export const ON_SITE_CONFIRMATION_TITLE = '在现场扫码后可以操作'
export const ON_SITE_CONFIRMATION_TEXT = '扫描现场终端上的二维码后，可以使用移动设备操作队列。'
export const BLOCKED_TEXT = '管理员已停用这个账户使用移动设备操作队列的功能。'
export const TERMINAL_OFFLINE_TEXT = '现场终端离线，暂不能使用移动设备操作队列。'
export const ROUND_JUST_STARTED_TEXT = '这一轮刚刚开始，请稍后再结束本轮。'
export const OWN_REMOVAL_TEXT = '移除你的登记，请使用“退出排队”。'
export const OWN_NO_SHOW_TEXT = '这个位置中有你的登记，不能记录为未到场。'
const UNAVAILABLE_TEXT = '当前不能使用移动设备操作队列，请刷新后查看。'
export const QUEUE_CHANGED_TEXT = '现场队列已经更新，请刷新后重试。'
/** The title of a refusal, as the green banner's counterpart. */
export const NOT_DONE_TITLE = '操作未完成'
/** While a request of this page waits for the terminal (queueCommandChain.js's own sentence). */
export const SUBMITTED_NOTICE = '操作已提交，正在等待现场终端确认。'
/** After ON_SITE_CONFIRMED (contract 五.2). */
export const ON_SITE_CONFIRMED_TITLE = '已在现场确认'
export const ON_SITE_CONFIRMED_TEXT = '现在可以使用移动设备操作队列。'

// After ON_SITE_CONFIRMED the code's page goes back to the queue (MobileRegistrationFlow.vue),
// which then shows the banner above; this tab's storage carries it across the reload. From 1.4.1
// it carries { result, target }: what onSiteConfirmationResult made of the answer (null where the
// server did not say, see onSiteConfirmationOutcome) and the page the scan was opened from.
const ON_SITE_CONFIRMED_KEY = 'maimai-q:on-site-confirmed'
// The scan of 在现场扫码后可以操作 (1.4.1, spec 二.5): set by the scan page just before it opens an
// on-site code, read by the code's page, which then only confirms.
const ON_SITE_CONFIRM_SCAN_KEY = 'maimai-q:on-site-confirm-scan'

function storeJson(key, value) {
  try {
    window.sessionStorage.setItem(key, JSON.stringify(value))
  } catch {
    // Without storage the queue opens without the banner.
  }
}

function takeJson(key) {
  try {
    const text = window.sessionStorage.getItem(key)
    window.sessionStorage.removeItem(key)
    if (text === null) return null
    if (text === '1') return {}
    const value = JSON.parse(text)
    return value && typeof value === 'object' ? value : null
  } catch {
    return null
  }
}

/** [confirmation]: { result, target }; none, as in 1.4.0, for a confirmation that allows. */
export function rememberOnSiteConfirmed(confirmation = null) {
  storeJson(ON_SITE_CONFIRMED_KEY, confirmation || { result: onSiteConfirmationResult({}), target: null })
}

/** { result, target } when the queue was opened just after a confirmation, or null; reading it clears it. */
export function takeOnSiteConfirmed() {
  const value = takeJson(ON_SITE_CONFIRMED_KEY)
  if (!value) return null
  return {
    result: value.result && typeof value.result === 'object' ? value.result : value.result === null ? null : onSiteConfirmationResult({}),
    target: value.target && typeof value.target === 'object' ? value.target : null
  }
}

/** The scan page of 在现场扫码后可以操作 opens an on-site code: [target] is where to come back to. */
export function rememberOnSiteConfirmScan(target) {
  storeJson(ON_SITE_CONFIRM_SCAN_KEY, { target: target || null })
}

/** { target } when this on-site code was read by the scan of 在现场扫码后可以操作, or null; reading it clears it. */
export function takeOnSiteConfirmScan() {
  const value = takeJson(ON_SITE_CONFIRM_SCAN_KEY)
  return value ? { target: value.target && typeof value.target === 'object' ? value.target : null } : null
}

/**
 * What an ON_SITE_CONFIRMED answer means to the player (spec 二.5): { ok, title, text }. 1.4.0
 * answered it only where the player may act, without `allowed`; from 1.4.1 a scan that only
 * confirms is answered whether or not, with the reason in reason_text.
 */
export function onSiteConfirmationResult(answer) {
  if (answer?.allowed !== false) return { ok: true, title: ON_SITE_CONFIRMED_TITLE, text: ON_SITE_CONFIRMED_TEXT }
  const text = typeof answer.reason_text === 'string' ? answer.reason_text.trim() : ''
  return { ok: false, title: NOT_DONE_TITLE, text: text || UNAVAILABLE_TEXT }
}

/**
 * The result shown after the scan of 在现场扫码后可以操作: [result] as the code's page kept it, or,
 * where an older server answered without saying (it opened a join), what the account's queue says
 * now ([access], readPlayerQueueAccess).
 */
export function onSiteConfirmationOutcome(result, access) {
  if (result) return result
  if (access?.allowed) return onSiteConfirmationResult({})
  const gate = accessGate(access)
  return { ok: false, title: NOT_DONE_TITLE, text: gate?.kind === 'reason' ? gate.text : UNAVAILABLE_TEXT }
}

/** A refusal of the code's request in that scan (a stale code, say): its sentence. */
export function onSiteConfirmationError(message) {
  const text = typeof message === 'string' ? message.trim() : ''
  return { ok: false, title: NOT_DONE_TITLE, text: text || UNAVAILABLE_TEXT }
}

/**
 * The line every confirmation adds (plan 七). Every operation here sends the affected players a
 * notice that names the operator (PlayerNotices.kt), so the line says so (copy consistency 2026-12-21).
 */
export function operatorNote(name) {
  return affectedOperatorNote(name)
}

/** The line of a removal's confirmation; the group's wording is this site's (plan 七 asks for 这组玩家). */
export function removalOperatorNote(name, group) {
  return `操作日志和${group ? '这组玩家' : '这名玩家'}收到的通知会写明由“${name}”操作。`
}

/** The line of 推进至此位置 and 撤回至等待顺序. */
export function affectedOperatorNote(name) {
  return `操作日志和受影响的玩家收到的通知会写明由“${name}”操作。`
}

// The terminal's sentences (QueueTerminalUi.kt), as src/manage/queue/queueTexts.js and
// sheetScope.js keep them.
export const CORRECTION_SECTION_TITLE = '屏幕记录与现场不一致时'
export const NO_SHOW_SECTION_TITLE = '玩家不在现场时'
export const QUEUE_MACHINE_STOPPED_REASON = '当前机台已停止使用，恢复正常使用前只能移除登记。'
const DEFER_ONE_ROUND_USED_REASON = '这份登记已暂缓过一次，游玩一轮之后才能再次暂缓。'
const ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY = '线上登记第一次轮到时未到场，只能移除登记。'
const ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE = '线上登记第一次轮到时不提供。'
export const PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE =
  '自动转至当前机台后未到场的登记，能返回原机台时将恢复原来的等待顺序。' +
  '返回后，未到场记录不会增加，系统在两台机台之间的安排同时取消。其余登记按所选方式处理。'
export const CLOSING_GRACE_END_ROUND_NOTICE =
  '闭店收尾期间，只能移除本轮玩家的登记并开始下一轮。'

/** The reminder on removing other players' registrations (maintainer, 2026-12-13/14). */
export function removalReminder(group) {
  return `除非已确认${group ? '这组玩家' : '这名玩家'}不会回来，或现场有明确要求，否则不应移除他人的登记。`
}

/** The line beside the 未到场 button on a removal, when the button can be used. */
export function removalNoShowExplanation(group) {
  return group
    ? '应记录这组玩家未到场，并选择如何处理这组登记。'
    : '应记录这名玩家未到场，并选择如何处理这份登记。'
}

function noShowMoveToTailFits(players, repeated) {
  return repeated ? `${players}会回来，但需要一些时间。` : `${players}会稍晚回来，或无法确认是否回来。`
}

function noShowRemoveFits(players, broad) {
  return broad ? `${players}不会回来，或无法确认是否回来。` : `已确认${players}不会回来。`
}

/** “小林”, or “Rin”和“Mika”. */
export function quotedNames(registrations) {
  return registrations.map((registration) => `“${registration.displayId}”`).join('和')
}

/** 游玩位置 A. */
export function playingPositionName(machine) {
  return `游玩位置 ${machine.id}`
}

/**
 * The confirmation of 推进至此位置, in the terminal's words without its count of positions
 * (copy consistency 2026-12-21). position is 所选位置, or the position's name and a space.
 */
export function advanceConfirmationText(position, names, playingPosition) {
  return `请确认现场已轮到${position}中的${names}游玩。确认后，系统将从本轮开始，按轮换规则补记游玩轮次；` +
    '每补记一轮，该轮玩家的登记会回到队尾。暂缓一次、轮空一次、暂时离开和尚未签到的登记按各自规则处理，' +
    `不记为已经游玩。补记完成后，${names}的登记将进入${playingPosition}。`
}

/** The names of what an outcome did, as the terminal's banner titles them (QueueTerminalUi.kt). */
export function successTitle(action, { startsNext = false } = {}) {
  switch (action) {
    case 'FINISH_ROUND': return startsNext ? '本轮已结束，下一轮已开始' : '本轮已结束'
    case 'END_ROUND_ONLY': return '本轮已结束'
    case 'REMOVE_CURRENT_ROUND_AND_START_NEXT': return '本轮登记已移除'
    // Only the terminal knows which registrations actually returned to the original machine.
    case 'MARK_NO_SHOW': return '已记录未到场'
    case 'REMOVE_REGISTRATIONS': return '登记已移除'
    case 'ADVANCE_TO_WAITING_POSITION': return '游玩轮次已补记'
    case 'RETURN_PLAYING_TO_WAITING_FRONT': return '登记已撤回至等待顺序'
    case 'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND': return '登记已补入至游玩位置'
    case 'ENTER_PLAYING_POSITION': return '登记已进入游玩位置'
    default: return '操作已完成'
  }
}

// --- who may act (contract 五) -------------------------------------------------------------------

/** The ways of settling a no-show, as the terminal takes them (NO_SHOW_RESOLUTIONS). */
export const NO_SHOW_DEFER = 'DEFER_ONE_ROUND'
export const NO_SHOW_DEFER_GROUP = 'DEFER_GROUP_ONE_ROUND'
export const NO_SHOW_MOVE_TO_TAIL = 'MOVE_TO_TAIL'
export const NO_SHOW_REMOVE = 'REMOVE'

/** The round actions whose request names no registration (contract 六). */
const ROUND_ACTIONS = new Set(['FINISH_ROUND', 'REMOVE_CURRENT_ROUND_AND_START_NEXT', 'END_ROUND_ONLY', 'ENTER_PLAYING_POSITION'])

/** The internal 3 minutes of plan 4.3, never shown. */
const ROUND_JUST_STARTED_MILLIS = 180 * 1000
/** 推进至此位置 after a round of more than 20 minutes, as the terminal (canAdvanceToPlaying). */
const ADVANCE_AFTER_MINUTES = 20

/**
 * What the account's queue says of these operations (`queue.player_queue_actions`, contract 五),
 * or null when none is offered: not available, or a server without the feature.
 */
export function readPlayerQueueAccess(queue) {
  const source = queue?.player_queue_actions
  if (!source || typeof source !== 'object' || source.available !== true) return null
  const allowed = source.allowed === true
  return {
    allowed,
    reason: allowed ? null : String(source.reason || '').trim().toUpperCase() || 'UNAVAILABLE',
    reasonText: typeof source.reason_text === 'string' ? source.reason_text.trim() : '',
    operatorName: String(source.operator_name || '').trim(),
    registrationId: typeof source.registration_id === 'string' ? source.registration_id : null,
    // The actions the terminal carries out for players (1.4.1): each is offered only where the
    // terminal lists it.
    operations: Array.isArray(source.operations)
      ? source.operations.filter((item) => typeof item === 'string').map((item) => item.trim().toUpperCase()).filter(Boolean)
      : []
  }
}

/** 补入至游玩位置 (1.4.1): only where the access's operations list it. */
export const MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND = 'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND'
/** 进入游玩位置: only where the access's operations list it. */
export const ENTER_PLAYING_POSITION = 'ENTER_PLAYING_POSITION'
/** Adjust a waiting registration's order on the terminal. */
export const ADJUST_WAITING_ORDER = 'ADJUST_WAITING_ORDER'

/**
 * Why nothing can be sent now, as the top of the position dialog shows it (plan 2.4, W4):
 * { kind: 'scan', title, text } with 扫码, or { kind: 'reason', text }; null when the operations
 * can be used. [terminalOnline] is the page's own reading of the queue, which may notice an
 * offline terminal before the account's queue does; [busy] an operation of this page that waits
 * for the terminal.
 */
export function accessGate(access, { terminalOnline = true, busy = false } = {}) {
  if (!access) return null
  if (access.reason === 'BLOCKED') return { kind: 'reason', text: BLOCKED_TEXT }
  if (access.reason === 'TERMINAL_OFFLINE' || !terminalOnline) return { kind: 'reason', text: TERMINAL_OFFLINE_TEXT }
  if (access.reason === 'ON_SITE_CONFIRMATION_REQUIRED') {
    return { kind: 'scan', title: ON_SITE_CONFIRMATION_TITLE, text: ON_SITE_CONFIRMATION_TEXT }
  }
  if (!access.allowed) return { kind: 'reason', text: access.reasonText || UNAVAILABLE_TEXT }
  if (busy) return { kind: 'reason', text: SUBMITTED_NOTICE }
  return null
}

// --- what the public queue does not keep ---------------------------------------------------------

/**
 * The registrations' flags that queueSnapshot.js does not keep, by registration_id, read from
 * the public snapshot as the terminal uploaded it: the group that enters next (next_group), 暂缓
 * used before playing again (defer_one_round_used) and a checked-in online registration that has
 * not played (online_registration_not_played). Older terminals leave them out.
 */
export function collectRegistrationExtras(data) {
  const extras = new Map()
  const sources = data?.machines
  const machines = Array.isArray(sources) ? sources : sources && typeof sources === 'object' ? Object.values(sources) : []
  const add = (registration) => {
    if (!registration || typeof registration !== 'object') return
    const id = registration.registration_id ?? registration.registrationId
    if (typeof id !== 'string' || !id) return
    const has = (key) => Object.prototype.hasOwnProperty.call(registration, key)
    extras.set(id, {
      nextGroup: has('next_group') ? registration.next_group === true : null,
      deferOneRoundUsed: registration.defer_one_round_used === true,
      onlineRegistrationNotPlayed: registration.online_registration_not_played === true
    })
  }
  for (const machine of machines) {
    if (!machine || typeof machine !== 'object') continue
    const playing = Array.isArray(machine.playing) ? machine.playing : machine.playing?.registrations
    if (Array.isArray(playing)) playing.forEach(add)
    const waiting = machine.waiting_positions ?? machine.waitingPositions
    if (!Array.isArray(waiting)) continue
    for (const position of waiting) {
      const registrations = Array.isArray(position) ? position : position?.registrations
      if (Array.isArray(registrations)) registrations.forEach(add)
    }
  }
  return extras
}

function extraOf(extras, registration) {
  return extras?.get(registration.registrationId) || { nextGroup: null, deferOneRoundUsed: false, onlineRegistrationNotPlayed: false }
}

// --- the terminal's rules, as the console ports them (queueTab.js, positionSheet.js) -------------

/** The machine's own waiting positions, as the terminal holds them (not the order shown with previews). */
export function ownWaitingPositions(machine) {
  return machine.ownWaitingPositions || machine.waitingPositions
}

function waitingRegistrationCount(machine) {
  return ownWaitingPositions(machine).reduce((total, position) => total + position.registrations.length, 0)
}

const NO_ORDER_ADJUSTMENT_DESCRIPTION = '等待中的登记少于 2 份，不需要调整顺序。'

function orderAdjustmentPart(machine) {
  const part = onlyOnTerminalPart(machine, ADJUST_WAITING_ORDER)
  return machine.operational && waitingRegistrationCount(machine) < 2
    ? { ...part, description: NO_ORDER_ADJUSTMENT_DESCRIPTION }
    : part
}

function postponed(registration) {
  return registration.temporarilyAway || registration.skipsOneTurn || registration.deferredOnce
}

function canEnterPlaying(registration) {
  return !registration.onlineRegistrationPendingCheckIn && !postponed(registration)
}

/**
 * Who enters the playing position next, in waiting order: the terminal's own group where the
 * snapshot names it (next_group), less pending online registrations; otherwise the first waiting
 * position whose registrations can all enter.
 */
export function nextWaitingGroup(machine, extras) {
  const positions = ownWaitingPositions(machine)
  const waiting = positions.flatMap((position) => position.registrations)
  if (waiting.some((registration) => extraOf(extras, registration).nextGroup !== null)) {
    return waiting.filter((registration) => extraOf(extras, registration).nextGroup === true && canEnterPlaying(registration))
  }
  return firstEnterableWaitingPosition(machine)
}

/**
 * The machine's own first waiting position whose registrations can all enter: who enters next
 * without the other machine of a pair (the terminal's queue.nextWaitingGroup()).
 */
function firstEnterableWaitingPosition(machine) {
  const position = ownWaitingPositions(machine)
    .find((candidate) => candidate.registrations.length > 0 && candidate.registrations.every(canEnterPlaying))
  return position ? position.registrations : []
}

function canMarkNoShow(machine, registration, extras) {
  if (!canEnterPlaying(registration)) return false
  if (machine.playing.some((item) => item.registrationId === registration.registrationId)) return true
  return nextWaitingGroup(machine, extras).some((item) => item.registrationId === registration.registrationId)
}

/** Why [registrations] cannot be recorded as absent because of their own state; empty when nothing stands in the way. */
function noShowStateReason(registrations) {
  const subject = registrations.length > 1 ? '这组登记' : '这份登记'
  const away = registrations.some((registration) => registration.temporarilyAway)
  const deferred = registrations.some((registration) => registration.deferredOnce)
  const skips = registrations.some((registration) => registration.skipsOneTurn)
  if (registrations.some((registration) => registration.onlineRegistrationPendingCheckIn)) {
    return `${registrations.length > 1 ? subject : '这份线上登记'}尚未完成现场签到，不会进入游玩位置，不能记录为未到场。`
  }
  if ([away, deferred, skips].filter(Boolean).length > 1) {
    return '这组登记中有暂缓一次、轮空一次或暂时离开的登记，本次不会进入游玩位置，不能记录为未到场。'
  }
  if (away) return `${subject}处于暂时离开状态，本次不会进入游玩位置，不能记录为未到场。`
  if (skips) return `${subject}将轮空一次，本次会移至队尾，不能记录为未到场。`
  if (deferred) return `${subject}将暂缓一次，本次机会会被跳过，不能记录为未到场。`
  return ''
}

/**
 * Why the 未到场 button for [registrations] cannot be used, or empty when it can (the terminal's
 * noShowUnavailableReason): a stopped machine, a registration postponed or still to check in, or
 * not their turn yet.
 */
export function noShowReason(machine, registrations, extras) {
  if (!machine.operational) return QUEUE_MACHINE_STOPPED_REASON
  const own = noShowStateReason(registrations)
  if (own) return own
  if (registrations.length && registrations.every((registration) => canMarkNoShow(machine, registration, extras))) return ''
  return registrations.length > 1
    ? '现在还未轮到这个位置中的玩家游玩，不能记录为未到场。'
    : '现在还未轮到这名玩家游玩，不能记录为未到场。'
}

function startedMillis(machine) {
  return parseDate(machine.playingStartedAt)?.getTime() ?? null
}

function playedMinutes(machine, nowMillis) {
  if (!machine.playing.length) return null
  const started = startedMillis(machine)
  return started === null ? null : Math.max(0, Math.trunc((nowMillis - started) / 60000))
}

/** Whether the round began less than the internal 3 minutes ago (plan 4.3); false while its start is not known. */
export function roundJustStarted(machine, nowMillis) {
  const started = startedMillis(machine)
  return started !== null && machine.playing.length > 0 && nowMillis - started < ROUND_JUST_STARTED_MILLIS
}

function sameIds(first, second) {
  return first.length === second.length && first.every((id, index) => id === second[index])
}

/** The machine's own waiting position holding exactly [registrations], or null. */
export function ownPositionOf(machine, registrations) {
  const ids = registrations.map((registration) => registration.registrationId)
  if (!ids.length || ids.some((id) => !id)) return null
  return ownWaitingPositions(machine).find((position) => (
    sameIds(position.registrations.map((registration) => registration.registrationId), ids)
  )) || null
}

/** 推进至此位置 is offered (the terminal's canAdvanceToPlaying). */
function canAdvanceTo(machine, position, registrations, extras, nowMillis) {
  if (!position || !registrations.length || machine.capacity !== 2) return false
  const played = playedMinutes(machine, nowMillis)
  if (played === null) return false
  const next = new Set(nextWaitingGroup(machine, extras).map((registration) => registration.registrationId))
  const ids = new Set(registrations.map((registration) => registration.registrationId))
  const sameAsNext = ids.size === next.size && [...ids].every((id) => next.has(id))
  return played > ADVANCE_AFTER_MINUTES &&
    ownWaitingPositions(machine)[0] !== position &&
    !sameAsNext &&
    registrations.every(canEnterPlaying)
}

/** The player's own registration plays on [machine]. */
function ownPlaying(access, machine) {
  return Boolean(access.registrationId) && machine.playing.some((registration) => registration.registrationId === access.registrationId)
}

/** [registrations] are exactly those who enter the playing position next (the terminal's nextGroupKeys). */
function isNextGroup(machine, registrations, extras) {
  const next = nextWaitingGroup(machine, extras).map((registration) => registration.registrationId)
  if (!next.length || next.some((id) => !id)) return false
  const ids = new Set(registrations.map((registration) => registration.registrationId))
  const nextIds = new Set(next)
  return ids.size === nextIds.size && [...ids].every((id) => nextIds.has(id))
}

/**
 * 结束本轮 of [machine]'s playing position, wherever it is offered (the position, 位置 A1, the
 * machine's heading): grey on a stopped machine, while the round has just started, and during
 * closing grace over the player's own playing registration, which only 退出排队 removes.
 * { enabled, reason, removeCurrent, description }; [description] is filled in by 位置 A1.
 */
function endRoundPart(access, machine, nowMillis, open, closingGrace) {
  const own = ownPlaying(access, machine)
  let reason = ''
  if (!machine.operational) reason = QUEUE_MACHINE_STOPPED_REASON
  else if (closingGrace && own) reason = OWN_REMOVAL_TEXT
  else if (roundJustStarted(machine, nowMillis)) reason = ROUND_JUST_STARTED_TEXT
  return { enabled: open && !reason, reason: open ? reason : '', removeCurrent: !own, description: '' }
}

/**
 * What the position dialog offers (W1, W2, W4; plan 2.4 and 三), or null when nothing is shown:
 * no access, or a waiting position that does not match one of the machine's own (a preview of
 * the other machine of a pair rearranges them on screen). Every part carries enabled and, where a
 * reason stands in the way of that part alone, the reason. Under a gate everything is grey and
 * the descriptions stay as they are (W4).
 *
 * The player's own registration (access.registrationId) is never removed or recorded as absent
 * here: 退出排队 removes it. So on the playing position that holds it, the end-round step does not
 * offer 移除本轮玩家的登记并开始下一轮 (endRound.removeCurrent false), and during closing grace
 * ([closingGrace]), where that removal is the only way to end the round, 结束本轮 is grey.
 *
 * 位置 A1 (1.4.1, the terminal's showsRoundEndShortcut): the waiting position whose registrations
 * are exactly those who enter next, while someone plays, offers 结束本轮 too, with the terminal's
 * sentence (endRound.description); its rules, removeCurrent included, look at the playing position.
 */
export function positionActions({ access, machine, registrations, isPlaying, extras, nowMillis, terminalOnline, busy, closingGrace = false }) {
  if (!access || !machine || !registrations.length) return null
  const ownPosition = isPlaying ? null : ownPositionOf(machine, registrations)
  if (!isPlaying && !ownPosition) return null
  const gate = accessGate(access, { terminalOnline, busy })
  const open = !gate
  const group = registrations.length > 1
  const stopped = !machine.operational
  const own = Boolean(access.registrationId) && registrations.some((registration) => registration.registrationId === access.registrationId)

  let endRound = null
  if (isPlaying) {
    endRound = endRoundPart(access, machine, nowMillis, open, closingGrace)
  } else if (machine.playing.length && isNextGroup(machine, registrations, extras)) {
    endRound = {
      ...endRoundPart(access, machine, nowMillis, open, closingGrace),
      description: `上一组游玩结束后，点按“结束本轮”。`
    }
  }

  const remove = {
    title: group ? '移除这组登记' : '移除登记',
    enabled: open && !own,
    reason: open && own ? OWN_REMOVAL_TEXT : ''
  }

  let correction = null
  if (isPlaying) {
    correction = {
      action: 'RETURN_PLAYING_TO_WAITING_FRONT',
      title: '撤回至等待顺序',
      icon: 'return-to-waiting',
      description: group
        ? `将整组按原顺序撤回等待顺序，${playingPositionName(machine)} 会保持空缺。`
        : `将这份登记撤回等待顺序，${playingPositionName(machine)} 会保持空缺。`,
      enabled: open && !stopped
    }
  } else if (canAdvanceTo(machine, ownPosition, registrations, extras, nowMillis)) {
    correction = own
      ? onlyOnTerminalPart(machine, 'ADVANCE_TO_WAITING_POSITION')
      : {
          action: 'ADVANCE_TO_WAITING_POSITION',
          title: '推进至此位置',
          icon: 'advance-to-position',
          description: '如果现场已轮到这个位置的玩家游玩，但屏幕上仍显示之前的轮次，可补记已完成的游玩轮次，将这个位置中的登记移入游玩位置。',
          enabled: open && !stopped
        }
  }
  const hasAdjustableWaitingPositions = machine.operational && !isPlaying && ownPosition && ownWaitingPositions(machine).length >= 2
  if (hasAdjustableWaitingPositions) {
    const terminalOrderDescription = '在现场终端上拖动等待位置的标题，可交换两个位置的先后。'
    correction = correction
      ? { ...correction, secondaryDescription: terminalOrderDescription }
      : { ...onlyOnTerminalPart(machine, ADJUST_WAITING_ORDER), description: terminalOrderDescription }
  }
  // The reason of this part alone replaces its description, as the no-show panel's does (P3, P4).
  if (correction && open && stopped) correction.description = QUEUE_MACHINE_STOPPED_REASON

  let noShow = null
  if (!registrations.some((registration) => registration.onlineRegistrationPendingCheckIn)) {
    // A stopped machine says so first, as the correction's reason does.
    const reason = own && !stopped ? OWN_NO_SHOW_TEXT : noShowReason(machine, registrations, extras)
    noShow = {
      title: group ? '这组玩家未到场' : '这名玩家未到场',
      description: open && reason ? reason : group ? '由现场其他玩家报告这组玩家未到场。' : '由现场其他玩家报告这名玩家未到场。',
      enabled: open && !reason
    }
  }

  return { gate, group, own, endRound, remove, correction, noShow }
}

/** 补入至游玩位置 is offered for [registration] (the terminal's canMoveIntoPlaying, spec 四). */
function canMoveIntoPlaying(machine, registration, extras) {
  // Next both by the machine's own order and by the pair's: the terminal refuses it otherwise,
  // as when the registration ahead is to go to the other machine (review 2026-12-16).
  return machine.capacity === 2 &&
    machine.playing.length === 1 &&
    canEnterPlaying(registration) &&
    nextWaitingGroup(machine, extras).some((item) => item.registrationId === registration.registrationId) &&
    firstEnterableWaitingPosition(machine).some((item) => item.registrationId === registration.registrationId)
}

/** What 撤回至等待顺序 does to [registration] alone of the playing position (the terminal's sentences). */
export function withdrawRegistrationText(machine, registration) {
  const label = playingPositionName(machine)
  if (machine.playing.length < 2) return `将这份登记撤回等待顺序，${label} 会保持空缺。`
  if (registration.fixedPair) return `只撤回这份登记；确认后会解除固定组合，另一份登记继续留在${label}。`
  return `只撤回这份登记；另一份登记会继续留在${label}，双方游玩偏好保持不变。`
}

/**
 * Whom 这名玩家未到场 of [registration] reports: the registration with its fixed partner, as the
 * terminal reports a fixed pair together (review 2026-12-16; it used to name one of the two).
 */
export function noShowRegistrationsOf(machine, registration) {
  if (!registration?.fixedPairId) return [registration]
  const held = [...machine.playing, ...ownWaitingPositions(machine).flatMap((position) => position.registrations)]
  const partner = held.find((other) => other.registrationId !== registration.registrationId && other.fixedPairId === registration.fixedPairId)
  return partner ? [registration, partner] : [registration]
}

/**
 * What another player's [registration] offers (1.4.1, spec 二.2 and 四; the terminal's
 * registration menu), or null: no access, the player's own registration (its operations are the
 * player's own), or a registration that is not [machine]'s own (a preview of the other machine of
 * a pair). { gate, remove, correction, noShow }, each part as positionActions gives it; under a
 * gate everything is grey and the descriptions stay as they are. [correction] is 撤回至等待顺序 on
 * the playing position, or 补入至游玩位置 where the terminal offers it and the access's operations
 * list it. [nowMillis] and [closingGrace] are taken as positionActions takes them; nothing of a
 * single registration depends on them yet.
 */
export function registrationActions({ access, machine, registration, isPlaying, extras, nowMillis, terminalOnline, busy, closingGrace = false }) {
  void nowMillis
  void closingGrace
  if (!access || !machine || !registration) return null
  const id = registration.registrationId
  if (!id || id === access.registrationId) return null
  const held = isPlaying ? machine.playing : ownWaitingPositions(machine).flatMap((position) => position.registrations)
  if (!held.some((item) => item.registrationId === id)) return null
  const gate = accessGate(access, { terminalOnline, busy })
  const open = !gate
  const stopped = !machine.operational

  const remove = { title: '移除登记', enabled: open, reason: '' }

  let correction = null
  if (isPlaying) {
    correction = {
      action: 'RETURN_PLAYING_TO_WAITING_FRONT',
      title: '撤回至等待顺序',
      icon: 'return-to-waiting',
      description: withdrawRegistrationText(machine, registration),
      enabled: open && !stopped
    }
  } else if (access.operations?.includes(MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND) && canMoveIntoPlaying(machine, registration, extras)) {
    correction = {
      action: MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND,
      title: '补入至游玩位置',
      icon: 'move-into-playing',
      description: `如果现场已有两名玩家共同游玩，但屏幕上的${playingPositionName(machine)} 中只有一份登记，可将这份登记补入其中。`,
      enabled: open && !stopped,
      secondaryDescription: machine.operational && waitingRegistrationCount(machine) >= 2
        ? '或者在现场终端上调整这份登记在等待顺序中的先后。'
        : null
    }
  } else if (!registration.onlineRegistrationPendingCheckIn) {
    correction = orderAdjustmentPart(machine)
  }
  if (correction && open && stopped) correction.description = QUEUE_MACHINE_STOPPED_REASON

  let noShow = null
  if (!registration.onlineRegistrationPendingCheckIn) {
    const reported = noShowRegistrationsOf(machine, registration)
    const own = reported.some((item) => item.registrationId === access.registrationId)
    const reason = own && !stopped ? OWN_NO_SHOW_TEXT : noShowReason(machine, reported, extras)
    // A fixed pair is reported together (noShowRegistrationsOf), so it is named as a group.
    const group = reported.length > 1
    noShow = {
      title: group ? '这组玩家未到场' : '这名玩家未到场',
      description: open && reason ? reason : group ? '由现场其他玩家报告这组玩家未到场。' : '由现场其他玩家报告这名玩家未到场。',
      enabled: open && !reason
    }
  }

  return { gate, remove, correction, noShow }
}

/**
 * What the player's own [registration] offers beside its own operations (maintainer 2026-12-22:
 * what the terminal's menu offers, except what concerns players who are not there), or null where
 * there is nothing: { gate, endRound, correction }. 结束本轮 while it plays, and while its position
 * enters next. [correction] is 撤回至等待顺序 of this registration alone while it plays; while it
 * waits, 补入至游玩位置 or 推进至此位置 where the terminal offers them, which say that they are done
 * on the terminal only (onlyOnTerminalPart). The gate is left out where nothing waits for it.
 */
export function ownActions({ access, machine, registration, isPlaying, extras, nowMillis, terminalOnline, busy, closingGrace = false }) {
  if (!access || !machine || !registration || registration.onlineRegistrationPendingCheckIn) return null
  const id = registration.registrationId
  if (!id || id !== access.registrationId) return null
  const place = isPlaying
    ? machine.playing
    : ownWaitingPositions(machine).find((position) => position.registrations.some((item) => item.registrationId === id))?.registrations
  if (!place?.some((item) => item.registrationId === id)) return null
  const view = positionActions({ access, machine, registrations: place, isPlaying, extras, nowMillis, terminalOnline, busy, closingGrace })
  if (!view) return null

  let correction = view.correction
  if (isPlaying) {
    const stopped = !view.gate && !machine.operational
    correction = { ...correction, description: stopped ? QUEUE_MACHINE_STOPPED_REASON : withdrawRegistrationText(machine, registration) }
  } else if (canMoveIntoPlaying(machine, registration, extras)) {
    correction = {
      ...onlyOnTerminalPart(machine, MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND),
      secondaryDescription: machine.operational && waitingRegistrationCount(machine) >= 2
        ? '或者在现场终端上调整这份登记在等待顺序中的先后。'
        : null
    }
  } else if (!correction) {
    correction = orderAdjustmentPart(machine)
  }
  if (!view.endRound && !correction) return null
  return { gate: view.endRound || !correction.onlyOnTerminal ? view.gate : null, endRound: view.endRound, correction }
}

/**
 * 补入至游玩位置 or 推进至此位置 of the player's own registration, done on the terminal only: with
 * 推进 a player could pass everybody ahead from a phone. It keeps its title, in grey, and says so
 * without a button (maintainer 2026-12-22: “保留灰色标题，点开之后里面没有按钮，显示只能去终端操作”);
 * left out, it would look as if it did not apply now. No scan on site opens it.
 */
function onlyOnTerminalPart(machine, action) {
  const label = playingPositionName(machine)
  const moves = action === MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND
  const adjusts = action === ADJUST_WAITING_ORDER
  let description = moves
    ? `只能在现场终端上使用“补入至游玩位置”，将这份登记补入至${label}，与${quotedNames(machine.playing)}共同游玩。`
    : adjusts
      ? '只能在现场终端上调整这份登记在等待顺序中的先后。'
      : `只能在现场终端上使用“推进至此位置”，将这个位置中的登记移入${label}，补记之前已完成的游玩轮次。`
  if (!machine.operational) description = QUEUE_MACHINE_STOPPED_REASON
  return {
    action,
    title: moves ? '补入至游玩位置' : adjusts ? '调整等待顺序' : '推进至此位置',
    icon: moves ? 'move-into-playing' : adjusts ? null : 'advance-to-position',
    description,
    enabled: false,
    onlyOnTerminal: true
  }
}

/**
 * 结束本轮 in place of [machine]'s 新登记预计等待 (1.4.1, spec 二.3; the management app's
 * QueueRoundButton): while the player queues at the venue with these operations offered ([access]
 * not null) and someone plays on [machine], { enabled, reason, gate } with the rules of the playing
 * position's 结束本轮 ([reason] is empty under [gate], whose text then says why); null shows the
 * estimate as before.
 */
export function machineRoundButton({ access, machine, nowMillis, terminalOnline, busy, closingGrace = false }) {
  if (!access || !machine || !machine.playing.length) return null
  const gate = accessGate(access, { terminalOnline, busy })
  const part = endRoundPart(access, machine, nowMillis, !gate, closingGrace)
  return { enabled: part.enabled, reason: part.reason, gate }
}

/**
 * 进入游玩位置 beside a machine's name while its playing position is empty. The terminal lists
 * this operation separately from 结束本轮, and the player page follows that distinction.
 */
export function enterPlayingButton({ access, machine, extras, terminalOnline, busy }) {
  if (!access || !machine || !access.operations?.includes(ENTER_PLAYING_POSITION) || machine.playing.length) return null
  if (!nextWaitingGroup(machine, extras).length) return null
  const gate = accessGate(access, { terminalOnline, busy })
  const reason = machine.operational ? '' : QUEUE_MACHINE_STOPPED_REASON
  return {
    action: ENTER_PLAYING_POSITION,
    title: '进入游玩位置',
    icon: 'enter-playing',
    enabled: gate === null && reason === '',
    reason: gate === null ? reason : '',
    gate
  }
}

// --- the confirmations ----------------------------------------------------------------------------

/**
 * The no-show cards (P7), word for word as the console's NoShowChoices: { title, intro,
 * playingNotice, pairedNotice, cards: [{ resolution, title, summary, facts, reason, destructive }] }.
 */
export function noShowChoices({ machine, registrations, playing, extras, allowDefer }) {
  const group = registrations.length > 1
  const removalOnly = registrations.some((registration) => extraOf(extras, registration).onlineRegistrationNotPlayed)
  const machineRegistrations = [...machine.playing, ...ownWaitingPositions(machine).flatMap((position) => position.registrations)]
  const partnerOf = (registration) => (registration.fixedPairId
    ? machineRegistrations.find((other) => other.registrationId !== registration.registrationId && other.fixedPairId === registration.fixedPairId)
    : null)
  const deferUsed = registrations.some((registration) => extraOf(extras, registration).deferOneRoundUsed ||
    (partnerOf(registration) && extraOf(extras, partnerOf(registration)).deferOneRoundUsed))
  const label = playingPositionName(machine)
  const fixedPair = group && registrations.length === 2 && registrations.every((registration) => registration.fixedPair)
  const occurrence = (registrations.length === 1 ? registrations[0].noShowCount : 0) + 1
  const anyPreviousNoShow = registrations.some((registration) => registration.noShowCount > 0)

  let intro
  if (group && removalOnly) {
    intro = `组内有已完成签到、尚未游玩的线上登记。${ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY}` +
      (fixedPair ? '需要保留另一份登记时，请先解除固定组合，再分别对两份登记记录未到场。' : '需要保留另一份登记时，请分别对两份登记记录未到场。')
  } else if (removalOnly) {
    intro = `这份线上登记已完成签到，尚未游玩。${ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY}`
  } else if (group && deferUsed) {
    intro = '组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。请选择处理方式。'
  } else if (deferUsed) {
    intro = '这份登记已暂缓过一次，游玩一轮之后才能再次暂缓。请选择处理方式。'
  } else if (group && !anyPreviousNoShow) {
    intro = '以下操作会同时作用于组内全部登记。请选择处理方式。'
  } else if (group && !allowDefer) {
    intro = '这组玩家中，至少一人已有未到场记录。系统规则不允许暂缓一次，请选择整组移至队尾或移除整组登记。'
  } else if (group) {
    intro = '这组玩家中，至少一人已有未到场记录。确认仍会回来时可以暂缓一次或移至队尾，否则建议移除整组登记。'
  } else if (occurrence === 1) {
    intro = '请选择处理方式。'
  } else if (!allowDefer) {
    intro = '系统规则不允许暂缓一次，请选择移至队尾或移除登记。'
  } else {
    intro = '确认玩家仍会回来时可以暂缓一次或移至队尾，否则建议移除登记。'
  }
  // The title names the operation; the count opens the text (maintainer, 2026-12-22).
  if (!group) intro = `这是这名玩家第 ${occurrence} 次未到场。${intro}`

  const players = group ? '这组玩家' : '玩家'
  const registrationWord = group ? '这组登记' : '这份登记'
  const whole = group ? '整组' : ''
  let deferReason = ''
  if (removalOnly) deferReason = ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE
  else if (deferUsed) deferReason = group ? '组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。' : DEFER_ONE_ROUND_USED_REASON
  else if (!allowDefer) deferReason = '系统规则不允许暂缓一次。'

  return {
    group,
    title: group ? '记录这组玩家未到场' : '记录这名玩家未到场',
    playingNotice: !playing ? '' : group
      ? `这组登记当前处于${label}。如果游玩位置因此空出，系统会自动开始下一轮。`
      : `这份登记当前处于${label}。如果游玩位置因此空出，系统会自动开始下一轮。`,
    intro,
    pairedNotice: registrations.some((registration) => registration.alsoQueuesAtPairedMachine) ? PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE : '',
    cards: [
      {
        resolution: group ? NO_SHOW_DEFER_GROUP : NO_SHOW_DEFER,
        title: group ? '整组暂缓一次' : '暂缓一次',
        summary: `${whole}跳过一次游玩机会`,
        facts: [
          ['适用', `${players}暂时不在现场，预计很快回来。`],
          ['处理后', playing
            ? `${whole}离开${label} 并回到队首，跳过本次机会。`
            : `${whole}跳过本次机会，${registrationWord}的等待顺序不变。`],
          ['之后', `跳过一次后自动解除。游玩一轮之前，${registrationWord}不能再次暂缓。`]
        ],
        reason: deferReason,
        destructive: false
      },
      {
        resolution: NO_SHOW_MOVE_TO_TAIL,
        title: group ? '整组移至队尾' : '移至队尾',
        summary: `保留登记，${whole}移至队尾`,
        facts: [
          ['适用', noShowMoveToTailFits(players, anyPreviousNoShow)],
          ['处理后', playing ? `${whole}离开${label} 并移至队尾。` : `${registrationWord}移至队尾。`],
          ['之后', '按正常轮换再次轮到，不需要再操作。']
        ],
        reason: removalOnly ? ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE : '',
        destructive: false
      },
      {
        resolution: NO_SHOW_REMOVE,
        title: group ? '移除整组登记' : '移除登记',
        summary: `${whole}从队列中移除`,
        facts: [
          ['适用', noShowRemoveFits(players, anyPreviousNoShow || removalOnly)],
          ['处理后', `从队列中移除${registrationWord}。`],
          ['之后', '玩家如需继续游玩，须重新加入排队。']
        ],
        reason: '',
        destructive: true
      }
    ]
  }
}

/** 暂缓一次？ and the others of a no-show (the console's NoShowConfirm, the terminal's sentences). */
export function noShowConfirmation({ machine, registrations, playing, resolution }) {
  const group = registrations.length > 1
  const subject = quotedNames(registrations)
  const label = playingPositionName(machine)
  const isDefer = resolution === NO_SHOW_DEFER || resolution === NO_SHOW_DEFER_GROUP
  const remove = resolution === NO_SHOW_REMOVE
  let actionLabel
  if (isDefer) actionLabel = group ? '整组暂缓一次' : '暂缓一次'
  else if (resolution === NO_SHOW_MOVE_TO_TAIL) actionLabel = group ? '整组移至队尾' : '移至队尾'
  else actionLabel = group ? '移除这组登记' : '移除这份登记'
  let text
  if (playing && isDefer) {
    text = `${subject}的登记将离开${label}，回到队首，未到场记录将增加一次。登记不会立即重新进入游玩位置，跳过这次游玩机会后会自动解除暂缓。`
  } else if (playing && resolution === NO_SHOW_MOVE_TO_TAIL) {
    text = `${subject}的登记将离开${label} 并移至队尾，未到场记录将增加一次。如果游玩位置因此空出，系统会自动开始下一轮，刚移至队尾的登记本次不会重新进入游玩位置。`
  } else if (playing) {
    text = `${subject}的登记将从队列中移除，并记为未到场。如果游玩位置因此空出，系统会自动开始下一轮。`
  } else if (isDefer) {
    text = `${subject}的未到场记录将增加一次，登记的等待顺序不变。系统跳过这次游玩机会后会自动解除暂缓。`
  } else if (resolution === NO_SHOW_MOVE_TO_TAIL) {
    text = `${subject}的登记将移至队尾，未到场记录将增加一次。`
  } else {
    text = `${subject}的登记将从队列中移除，并记为未到场。`
  }
  // The general sentence about registrations moved here from the paired machine is added to the
  // outcome, not put in its place: the flag only says the player allowed such moves.
  if (playing && registrations.some((registration) => registration.alsoQueuesAtPairedMachine)) {
    text += PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE
  }
  return { title: `${actionLabel}？`, confirm: remove ? '确认移除' : `确认${actionLabel}`, text, remove }
}

/** The sentences of 结束本轮游玩 (the console's EndRoundSheet; W3). [nextName] names where the next group waits. */
export function endRoundTexts({ machine, next, nextName, closingGrace }) {
  const label = playingPositionName(machine)
  let main
  if (closingGrace) main = '结束本轮后，本轮玩家的登记不会回到队尾。'
  // Nobody else can enter: this round's players go to the end and come straight back
  // (RoundPlanner.create), as the terminal says it (copy consistency 2026-12-21).
  else if (!next.length) {
    main = `${machine.waitingPositions?.length ? '当前没有可以进入游玩位置的其他登记。' : '当前没有其他登记在等待。'}如果结束本轮并开始下一轮，游玩位置中的登记将保持不变，系统将重新开始计时。如需空出游玩位置，请选择“仅结束本轮”。`
  }
  else {
    const subject = nextName ? `${nextName} 中的登记` : '下方的登记'
    main = `本轮玩家的登记会回到队尾。如果结束本轮并开始下一轮，${subject}将立即进入游玩位置。如需空出游玩位置，请选择“仅结束本轮”。`
  }
  let remove = `${quotedNames(machine.playing)}的登记会从 ${machine.name} 队列中移除，不会回到队尾。`
  remove += next.length
    ? `随后，${quotedNames(next)}的登记将立即进入${label}。`
    : `当前没有可以进入下一轮的登记，${label} 将保持空缺。`
  remove += '本轮玩家如需继续游玩，须重新加入排队。'
  return {
    main,
    remove,
    // A player cannot start the next round from a phone (no 进入游玩位置 among these operations).
    endOnly: `确认后，${machine.name} 本轮玩家的登记会回到队尾，${label} 会保持空缺，需要在现场终端开始下一轮。`
  }
}

/**
 * The sentence of 撤回至等待顺序？: the position's, or for one registration of two playing (1.4.1)
 * what it does to that one alone.
 */
export function withdrawConfirmationText(machine, registrations) {
  // The terminal's sentences (ReturnPlayingToWaitingConfirmation and its one-registration
  // counterpart): the round is not recorded, and what the fixed pair and preferences become
  // (copy consistency 2026-12-21). A phone cannot reorder, so that half-sentence is left out.
  const label = playingPositionName(machine)
  if (registrations.length === 1 && machine.playing.length > 1) {
    const registration = registrations[0]
    const remaining = machine.playing.find((item) => item.registrationId !== registration.registrationId)
    if (registration.fixedPair) {
      return `“${registration.displayId}”和“${remaining.displayId}”当前为固定组合。确认后，固定组合将解除，两份登记的本次游玩偏好都将改为“允许他人加入”。` +
        `“${registration.displayId}”的登记将回到队首，“${remaining.displayId}”的登记仍在${label}。`
    }
    return `确认后，“${registration.displayId}”的登记将回到队首，“${remaining.displayId}”的登记仍在${label}。两份登记的本次游玩偏好仍为“允许他人加入”。`
  }
  return `如果这些登记对应的玩家均未参加本轮游玩，可撤回${label} 中的全部登记。撤回后，这些登记将按原有顺序回到队首，系统不会记录本轮游玩。` +
    `${label} 会保持空缺，系统不会自动开始下一轮。`
}

/**
 * The sentences of 补入至游玩位置？ for [registration], the terminal's (MoveIntoPlayingConfirmation):
 * whose preference changes, and the fixed pair it leaves (copy consistency 2026-12-21).
 */
export function moveIntoPlayingText(machine, registration) {
  const label = playingPositionName(machine)
  const current = machine.playing.filter((item) => item.registrationId !== registration.registrationId)
  let text = `确认后，“${registration.displayId}”的登记将进入${label}` + (current.length ? `，与${quotedNames(current)}共同游玩。` : '。')
  const solo = [...current, registration].filter((item) => !item.fixedPair && item.preference === 'SOLO')
  if (solo.length) text += `${quotedNames(solo)}的本次游玩偏好将改为“允许他人加入”。`
  const partner = registration.fixedPairId
    ? ownWaitingPositions(machine).flatMap((position) => position.registrations)
      .find((other) => other.registrationId !== registration.registrationId && other.fixedPairId === registration.fixedPairId)
    : null
  if (partner) {
    text += `“${registration.displayId}”当前与“${partner.displayId}”组成固定组合。补入后，这组固定组合将解除。` +
      `“${partner.displayId}”的登记仍在等待顺序中，本次游玩偏好将改为“允许他人加入”。`
  }
  return text
}

/**
 * What removing one registration of a fixed pair adds (1.4.1, the management app's 移除这份登记？);
 * empty otherwise.
 */
export function removalFixedPairNotice(registrations) {
  return registrations.length === 1 && registrations[0].fixedPair
    ? '固定组合也将解除，另一份登记将保留在原位置，本次游玩偏好将改为“允许他人加入”。'
    : ''
}

/**
 * What a withdrawal adds where registrations of the position let the system arrange them between
 * the two machines of a pair (PairedMachineQueueNotices.kt); empty otherwise.
 */
export function withdrawPairedNotice(registrations, pairedMachineName) {
  if (!pairedMachineName) return ''
  const affected = registrations.filter((registration) => registration.alsoQueuesAtPairedMachine && !registration.skipsPairedMachineThisRound)
  if (!affected.length) return ''
  const names = affected.slice(0, 3).map((registration) => `“${registration.displayId}”`).join('、')
  const suffix = affected.length > 3 ? `等 ${affected.length} 份登记` : ''
  const subject = affected.length === 1 ? '这份登记' : '这些登记'
  return `${names}${suffix}已允许系统在当前机台和 ${pairedMachineName} 之间安排登记。` +
    `撤回后，${subject}游玩一轮之前，不会被安排到另一机台。`
}

// --- sending (contract 六) -----------------------------------------------------------------------

function createRequestId() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') return crypto.randomUUID()
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (character) => {
    const random = Math.random() * 16 | 0
    return (character === 'x' ? random : (random & 0x3) | 0x8).toString(16)
  })
}

/**
 * The request of [action] on [machine] as the player sees it: the console's fields for the queue,
 * the machine and its positions (the machine's own grouping), and the registrations of the chosen
 * position, none for the three ways of ending a round.
 */
export function playerQueueActionBody({ action, machine, queueId, queueRevision, machineConfigurationRevision, registrationIds = [], noShowResolution = null }) {
  const body = {
    request_id: createRequestId(),
    action,
    machine_id: machine.id,
    expected_queue_id: queueId,
    expected_queue_revision: queueRevision,
    expected_machine_configuration_revision: machineConfigurationRevision,
    expected_machine_stable_id: machine.stableId,
    expected_playing_registration_ids: machine.playing.map((registration) => registration.registrationId),
    expected_waiting_positions: ownWaitingPositions(machine).map((position) => position.registrations.map((registration) => registration.registrationId)),
    registration_ids: ROUND_ACTIONS.has(action) ? [] : registrationIds
  }
  if (action === 'MARK_NO_SHOW') body.no_show_resolution = noShowResolution
  return body
}

/** The run of this page that waits for the terminal ({ action, confirming }), or null. */
export const playerQueueActionRun = ref(null)
/** The outcome of the last run: { kind: success | error | pending | unknown, title, detail, loginRequired, serial }. */
export const playerQueueActionOutcome = ref(null)

const LOGIN_EXPIRED = '登录状态已失效，请重新登录。'
const POLL_INTERVAL_MS = 1500
// The server drops a command the terminal has not taken within 30 seconds (contract 六).
const POLL_ATTEMPTS = 30
let outcomeSerial = 0

/** A refusal with the server's sentence: not to be sent again, whatever its status. */
class ActionRefused extends Error {
  constructor(message, code, httpStatus) {
    super(message)
    this.code = code
    this.httpStatus = httpStatus
  }
}

async function requestJson(url, options, fallback, request = fetch) {
  const response = await fetchWithTimeout(url, { credentials: 'include', cache: 'no-store', ...options }, undefined, request)
  const payload = await response.json().catch(() => null)
  if (response.ok) return payload || {}
  // An answer of the server itself (TERMINAL_OFFLINE is a 503) is a refusal; a 5xx without one
  // (a proxy) may not have reached it and is sent again.
  if (response.status >= 500 && !(payload && (payload.code || payload.error))) {
    const error = new Error(fallback)
    error.status = response.status
    throw error
  }
  throw new ActionRefused((payload && typeof payload.error === 'string' && payload.error.trim()) || fallback, payload?.code || null, response.status)
}

function wait(milliseconds) {
  return new Promise((resolve) => { window.setTimeout(resolve, milliseconds) })
}

function publish(outcome) {
  outcomeSerial += 1
  playerQueueActionOutcome.value = { loginRequired: false, ...outcome, serial: outcomeSerial }
  return playerQueueActionOutcome.value
}

/**
 * Sends [body] and follows the command until the terminal answers; the outcome is published in
 * playerQueueActionOutcome. [title] is the green banner's title. The same request is sent again
 * unchanged while it gets no answer (commandDelivery.js).
 */
export async function sendPlayerQueueAction({ accountApiUrl, commandApiBase, csrfHeaders, body, title, request = fetch }) {
  if (playerQueueActionRun.value) return null
  const run = { action: body.action, confirming: false }
  playerQueueActionRun.value = run
  const delivery = {
    onConnectionLost: () => { playerQueueActionRun.value = { ...run, confirming: true } }
  }
  try {
    let created
    try {
      created = await retryWhileConnectionLost(() => requestJson(`${accountApiUrl}/queue-actions`, {
        method: 'POST',
        headers: { 'Content-Type': 'application/json', Accept: 'application/json', ...csrfHeaders() },
        body: JSON.stringify(body)
      }, '暂时无法提交这次操作。', request), delivery)
    } catch (error) {
      if (isConnectionLost(error)) return publish({ kind: 'unknown', title: UNKNOWN_OPERATION_TITLE, detail: UNKNOWN_OPERATION_DETAIL })
      if (error.code === 'ACCOUNT_LOGIN_REQUIRED' || error.httpStatus === 401) {
        return publish({ kind: 'error', title: NOT_DONE_TITLE, detail: LOGIN_EXPIRED, loginRequired: true })
      }
      return publish({ kind: 'error', title: NOT_DONE_TITLE, detail: error.message })
    }
    playerQueueActionRun.value = { ...run, confirming: false }
    const commandId = created.command_id || body.request_id
    let status = String(created.status || 'PENDING').toUpperCase()
    let detail = created.result_detail || ''
    for (let attempt = 0; status === 'PENDING' && attempt < POLL_ATTEMPTS; attempt += 1) {
      await wait(POLL_INTERVAL_MS)
      try {
        const payload = await retryWhileConnectionLost(() => requestJson(
          `${commandApiBase}/${encodeURIComponent(commandId)}`,
          { headers: { Accept: 'application/json' } },
          '暂时无法读取现场处理结果。',
          request
        ), delivery)
        playerQueueActionRun.value = { ...run, confirming: false }
        status = String(payload.status || 'PENDING').toUpperCase()
        detail = payload.result_detail || ''
      } catch (error) {
        // A 404: the command is no longer this session's to read (signed out meanwhile, say), so
        // reading again cannot tell what the terminal did, as with a lost connection.
        if (isConnectionLost(error) || error.httpStatus === 404) {
          return publish({ kind: 'unknown', title: UNKNOWN_OPERATION_TITLE, detail: UNKNOWN_OPERATION_DETAIL })
        }
        if (error.code === 'ACCOUNT_LOGIN_REQUIRED' || error.httpStatus === 401) {
          return publish({ kind: 'unknown', title: UNKNOWN_OPERATION_TITLE, detail: UNKNOWN_OPERATION_DETAIL, loginRequired: true })
        }
        // Another failed reading says nothing about the command; it is read again.
      }
    }
    if (status === 'APPLIED') {
      const result = body.action === 'MARK_NO_SHOW' && detail.trim() ? detail : '现场终端已完成这次操作。'
      return publish({ kind: 'success', title, detail: result })
    }
    if (status === 'PENDING') return publish({ kind: 'pending', title: '等待现场终端处理', detail: '操作仍在等待现场终端处理，请稍后刷新查看。' })
    return publish({ kind: 'error', title: NOT_DONE_TITLE, detail: detail || '现场终端没有执行这次操作。' })
  } finally {
    playerQueueActionRun.value = null
  }
}
