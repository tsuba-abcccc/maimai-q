// What the menus and confirmations of the queue say, as the terminal draws them since 1.5.0
// (QueueTerminalUi.kt; the management console's sheets): the items of the grey folding band and,
// for each confirmation, its lead and the rows of 确认后的变化. The rules of what may be done stay
// in playerQueueActions.js and queueActionAvailability.js, which the phone app is checked against.
//
// A row is { icon, tone, name, outcomes: [{ text, tone }] } or { icon, place }; tone is blue, red,
// absence, online or empty. A lead or note is plain text.
import {
  CLOSING_GRACE_END_ROUND_NOTICE,
  CORRECTION_SECTION_TITLE,
  MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND,
  NO_SHOW_SECTION_TITLE,
  noShowReason,
  noShowRegistrationsOf,
  ownPositionOf,
  ownWaitingPositions,
  playingPositionName,
  quotedNames
} from './playerQueueActions.js'
import { parseDate } from './queueSnapshot.js'

export const END_ROUND_SECTION_TITLE = '游玩结束时'
export const CHANGES_TITLE = '确认后的变化'
export const NO_SHOW_CLEARS_NOTE = '正常完成一次游玩后，未到场记录会自动清除。'
const OPEN_TO_JOIN = '本次游玩偏好改为“允许他人加入”'

function names(registrations) {
  return registrations.map((registration) => registration.displayId).join('、')
}

/** “A”和“B”, as the terminal's leads name the registrations of a position. */
function namesInSentence(registrations) {
  return registrations.map((registration) => `“${registration.displayId}”`).join('和')
}

/** The place that is left empty: a phone cannot start the next round, so it says where that is done. */
function emptyPlace(machine) {
  return { icon: 'enter-playing', place: `${playingPositionName(machine)} 会空出，需要在现场终端开始下一轮。` }
}

/** 位置 A2 of the registrations waiting at [machine], or empty where they are no position of it. */
export function waitingPositionName(machine, registrations) {
  const position = registrations.length ? ownPositionOf(machine, registrations) : null
  const index = position ? ownWaitingPositions(machine).indexOf(position) : -1
  return index < 0 ? '' : `位置 ${machine.id}${index + 1}`
}

export function playedMinutes(machine, nowMillis) {
  const startedAt = parseDate(machine.playingStartedAt)
  return startedAt ? Math.max(0, Math.floor((nowMillis - startedAt.getTime()) / 60000)) : null
}

// ------------------------------------------------------------------ the grey band

/** The other registration of the fixed pair of [registration] at [machine], or null. */
export function fixedPartnerAt(machine, registration) {
  if (!registration?.fixedPair) return null
  return noShowRegistrationsOf(machine, registration)
    .find((other) => other.registrationId !== registration.registrationId) || null
}

function noShowDescription(machine, registrations, kind) {
  const base = `由现场其他玩家记录未到场，并处理${kind !== 'registration' && registrations.length > 1 ? '这组登记' : '这份登记'}。`
  if (kind !== 'registration' || registrations.length !== 1) return base
  const partner = fixedPartnerAt(machine, registrations[0])
  return partner ? `${base}这份登记与“${partner.displayId}”是固定组合，两份登记会一起处理。` : base
}

function correctionDescription(correction, machine, registrations, kind) {
  const label = playingPositionName(machine)
  if (correction.action === 'ADVANCE_TO_WAITING_POSITION') return `将这个位置中的登记移入${label}，补记之前已完成的游玩轮次。`
  if (correction.action === MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND) {
    return `将这份登记补入至${label}，与${quotedNames(machine.playing)}共同游玩。`
  }
  if (registrations.length > 1) return `将整组按原顺序撤回至队首，${label} 会保持空缺。`
  const remaining = kind === 'position'
    ? null
    : machine.playing.find((other) => other.registrationId !== registrations[0].registrationId)
  if (!remaining) return `将这份登记撤回至队首，${label} 会保持空缺。`
  return registrations[0].fixedPair
    ? `将这份登记撤回至队首，并解除固定组合。“${remaining.displayId}”会继续留在${label}。`
    : `将这份登记撤回至队首。“${remaining.displayId}”会继续留在${label}，双方的游玩偏好不变。`
}

/**
 * The items of the band: { title, icon, description, button: { text, icon, primary, enabled, event },
 * textAction }. [actions] is positionActions() or registrationActions(). While all of them wait for
 * the scan (or the terminal is offline) each still says what it does; a part grey for a reason of
 * its own says that reason. 移除 stands as small red text under 未到场, in a position and in another
 * player's registration alike, as on the phone and the terminal; with an online registration still
 * to check in 未到场 is grey with its reason, and 移除 stays under it. The player's own menu ([kind]
 * own) has neither. An item without a button only says where its operation is done.
 */
export function operationBandItems({ actions, kind, machine, registrations }) {
  if (!actions || !registrations?.length) return []
  const items = []
  const label = playingPositionName(machine)
  const gated = Boolean(actions.gate)
  if (actions.endRound) {
    const reason = gated || actions.endRound.enabled ? '' : actions.endRound.reason
    items.push({
      title: actions.endRound.description ? '游玩开始时' : END_ROUND_SECTION_TITLE,
      icon: 'end-round',
      description: reason || actions.endRound.description || `结束${label} 的本轮游玩。`,
      button: { text: '结束本轮', icon: 'end-round', primary: true, enabled: actions.endRound.enabled, event: 'end-round' }
    })
  }
  if (actions.correction?.onlyOnTerminal) {
    // A grey title whose sentence says where it is done, without a button (maintainer 2026-12-22).
    items.push({
      title: CORRECTION_SECTION_TITLE,
      icon: actions.correction.icon,
      description: actions.correction.description,
      button: null,
      additionalDescription: actions.correction.secondaryDescription || null
    })
  } else if (actions.correction) {
    const own = actions.correction
    items.push({
      title: CORRECTION_SECTION_TITLE,
      icon: own.icon,
      description: gated || own.enabled ? correctionDescription(own, machine, registrations, kind) : own.description,
      button: { text: own.title, icon: own.icon, enabled: own.enabled, event: 'correction' },
      additionalDescription: own.secondaryDescription || null
    })
  }
  if (kind !== 'own' && (actions.noShow || actions.remove)) {
    const own = actions.noShow || {
      title: registrations.length > 1 ? '这组玩家未到场' : '这名玩家未到场',
      enabled: false,
      description: noShowReason(machine, registrations)
    }
    const remove = actions.remove
    items.push({
      title: NO_SHOW_SECTION_TITLE,
      icon: 'no-show',
      description: ((gated && actions.noShow) || own.enabled ? noShowDescription(machine, registrations, kind) : own.description) +
        (remove && !gated && !remove.enabled ? remove.reason : ''),
      button: { text: own.title, icon: 'no-show', enabled: own.enabled, event: 'no-show' },
      textAction: remove ? { text: remove.title, icon: 'remove-registration', enabled: remove.enabled, event: 'remove' } : null
    })
  }
  return items
}

// ------------------------------------------------------------------ the confirmations

/** What the other registration of a fixed pair keeps when this one leaves; [state] is either API's registration. */
export function remainingPartnerOutcome(state) {
  if (state.deferredOnce || state.deferred_once) return '仍将暂缓一次，下一次轮到后自动解除'
  if (state.skipsOneTurn || state.skips_one_turn) return '仍将轮空一次，下一次轮到时移至队尾'
  if (state.temporarilyAway || state.temporarily_away) {
    return '仍为暂时离开，保留此前的轮空次数和共同轮空的次数，返回后需要手动取消'
  }
  return ''
}

/** Who leaves the queue ([outcome], in red) and the partner of its fixed pair, which stays. */
export function departureRows({ name, partnerName, state, icon, outcome }) {
  const kept = remainingPartnerOutcome(state)
  return [
    { icon, tone: 'red', name, outcomes: [{ text: outcome, tone: 'red' }] },
    {
      icon: 'dissolve-pair',
      name: partnerName || '另一份登记',
      outcomes: [
        { text: `解除与“${name}”的固定组合` },
        { text: `留在原位置，${OPEN_TO_JOIN}` },
        ...(kept ? [{ text: kept, tone: 'absence' }] : [])
      ]
    }
  ]
}

export const END_ROUND_CHOICES = [
  { key: 'next', title: '结束本轮并开始下一轮' },
  { key: 'remove', title: '移除本轮玩家的登记并开始下一轮' },
  { key: 'only', title: '仅结束本轮' }
]

/** 结束本轮 on one page: its lead, the closing-time reminder and what [choice] does. */
export function endRoundDialog({ machine, next, nextName, choice, closingGrace, nowMillis }) {
  const label = playingPositionName(machine)
  const minutes = playedMinutes(machine, nowMillis)
  const played = minutes ? `${label} 本轮已游玩 ${minutes} 分钟。` : `${label} 本轮刚刚开始。`
  const players = names(machine.playing)
  const rows = []
  const keepsPlayers = choice === 'next' && !next.length
  if (choice === 'remove') {
    rows.push({ icon: 'remove-registration', tone: 'red', name: players, outcomes: [{ text: '从队列中移除', tone: 'red' }] })
  } else if (keepsPlayers) {
    // Nobody else can enter: this round's players go to the end and come straight back.
    rows.push({ icon: 'end-round', name: players, outcomes: [{ text: '继续游玩，游玩计时重新开始' }] })
  } else {
    rows.push({ icon: 'end-round', name: players, outcomes: [{ text: '回到队尾' }] })
  }
  if (!keepsPlayers) {
    if (choice === 'only' || !next.length) rows.push(emptyPlace(machine))
    else {
      rows.push({
        icon: 'enter-playing',
        tone: 'blue',
        name: names(next),
        outcomes: [{ text: nextName ? `从${nextName} 进入${label}` : `进入${label}`, tone: 'blue' }]
      })
    }
  }
  return {
    lead: closingGrace ? played : `${played}请选择结束方式。`,
    reminder: closingGrace ? CLOSING_GRACE_END_ROUND_NOTICE : '',
    rows
  }
}

/** 进入游玩位置: the next group that enters an empty playing position. */
export function enterPlayingDialog({ machine, next, nextName }) {
  const label = playingPositionName(machine)
  return {
    changed: machine.playing.length > 0 || next.length === 0,
    rows: next.length ? [{
      icon: 'enter-playing',
      tone: 'blue',
      name: names(next),
      outcomes: [{ text: nextName ? `从${nextName} 进入${label}` : `进入${label}`, tone: 'blue' }]
    }] : []
  }
}

/** 撤回至等待顺序？ for the whole playing position, or for one of its two registrations. */
export function withdrawDialog({ machine, registrations }) {
  const label = playingPositionName(machine)
  const single = registrations.length === 1 ? registrations[0] : null
  if (!single) {
    return {
      lead: `请确认${label} 中的玩家都没有参加本轮游玩。`,
      rows: [
        { icon: 'return-to-waiting', tone: 'blue', name: names(registrations), outcomes: [{ text: '按原顺序回到队首，不记为已经游玩', tone: 'blue' }] },
        emptyPlace(machine)
      ]
    }
  }
  const remaining = machine.playing.find((other) => other.registrationId !== single.registrationId) || null
  const releases = Boolean(remaining) && single.fixedPair
  const rows = [{
    icon: 'return-to-waiting',
    tone: 'blue',
    name: single.displayId,
    outcomes: [{ text: '回到队首，不记为已经游玩', tone: 'blue' }, ...(releases ? [{ text: OPEN_TO_JOIN }] : [])]
  }]
  if (!remaining) rows.push(emptyPlace(machine))
  else if (releases) {
    rows.push({
      icon: 'dissolve-pair',
      name: remaining.displayId,
      outcomes: [{ text: `解除与“${single.displayId}”的固定组合` }, { text: `继续本轮游玩，${OPEN_TO_JOIN}` }]
    })
  } else rows.push({ name: remaining.displayId, outcomes: [{ text: '继续本轮游玩' }] })
  return { lead: `请确认“${single.displayId}”没有参加本轮游玩。`, rows }
}

function canEnterPlaying(registration) {
  return !registration.onlineRegistrationPendingCheckIn && !registration.temporarilyAway &&
    !registration.skipsOneTurn && !registration.deferredOnce
}

/** 推进至此位置？: who ends the round, which positions are recorded as having played, who enters. */
export function advanceDialog({ machine, registrations }) {
  const label = playingPositionName(machine)
  const positions = ownWaitingPositions(machine)
  const chosen = ownPositionOf(machine, registrations)
  const from = waitingPositionName(machine, registrations)
  const before = chosen ? positions.slice(0, positions.indexOf(chosen)) : []
  const rows = []
  if (machine.playing.length) {
    rows.push({ icon: 'end-round', name: names(machine.playing), outcomes: [{ text: '结束本轮，回到队尾' }] })
  }
  for (const position of before) {
    const played = position.registrations.filter(canEnterPlaying)
    if (played.length) rows.push({ icon: 'end-round', name: names(played), outcomes: [{ text: '补记一轮游玩，回到队尾' }] })
  }
  rows.push({
    icon: 'advance-to-position',
    tone: 'blue',
    name: names(registrations),
    outcomes: [{ text: from ? `从${from} 进入${label}` : `进入${label}`, tone: 'blue' }]
  })
  return {
    lead: `请确认现场已轮到${from ? `${from} 中的` : ''}${namesInSentence(registrations)}游玩。`,
    rows,
    note: '暂缓一次、轮空一次、暂时离开和尚未签到的登记按各自规则处理，不记为已经游玩。'
  }
}

/** 补入至游玩位置？: the registration that joins the round, and what that changes for the others. */
export function moveIntoPlayingDialog({ machine, registration }) {
  const label = playingPositionName(machine)
  const waiting = ownWaitingPositions(machine)
  const at = waiting.findIndex((position) => position.registrations.some((item) => item.registrationId === registration.registrationId))
  const from = at < 0 ? '' : `从位置 ${machine.id}${at + 1} `
  const current = machine.playing.find((item) => item.registrationId !== registration.registrationId) || null
  const partner = registration.fixedPairId
    ? waiting.flatMap((position) => position.registrations)
      .find((other) => other.registrationId !== registration.registrationId && other.fixedPairId === registration.fixedPairId)
    : null
  const solo = (item) => !item.fixedPair && item.preference === 'SOLO'
  const rows = [{
    icon: 'move-into-playing',
    tone: 'blue',
    name: registration.displayId,
    outcomes: [
      { text: `${from}补入至${label}${current ? `，与“${current.displayId}”共同游玩` : ''}`, tone: 'blue' },
      ...(solo(registration) ? [{ text: OPEN_TO_JOIN }] : [])
    ]
  }]
  if (current && solo(current)) rows.push({ name: current.displayId, outcomes: [{ text: OPEN_TO_JOIN }] })
  if (partner) {
    rows.push({
      icon: 'dissolve-pair',
      name: partner.displayId,
      outcomes: [{ text: `解除与“${registration.displayId}”的固定组合` }, { text: `仍在等待顺序中，${OPEN_TO_JOIN}` }]
    })
  }
  return {
    lead: current
      ? `请确认现场“${registration.displayId}”已与“${current.displayId}”共同游玩。`
      : `请确认现场“${registration.displayId}”已开始游玩。`,
    rows
  }
}

// ------------------------------------------------------------------ the own registration (the account API's fields)

/** 确认后的变化 of 延后游玩 for the chosen way; null while none is chosen. */
export function postponeDialog({ registration, partnerName, mode }) {
  if (!registration || !['defer', 'skip_one_turn', 'temporary_leave'].includes(mode)) return null
  const count = registration.temporary_away_skipped_turns || 0
  const playing = registration.position === 'PLAYING'
  const atLimit = count >= 3 && mode !== 'defer'
  let outcomes
  // Few skip three times in a row, so the limit is only stressed once it is near.
  if (mode === 'defer') {
    outcomes = [
      playing
        ? `离开游玩位置 ${registration.machine_id}，回到队首，跳过这一次进入游玩位置的机会`
        : '跳过这一次进入游玩位置的机会，等待顺序不变',
      '跳过一次后自动解除'
    ]
  } else if (mode === 'skip_one_turn') {
    if (count >= 3) outcomes = ['下一次轮到时自动移除，不会移至队尾', '轮到之前可以取消']
    else outcomes = [count === 2 ? '轮到时移至队尾，计第 3 次轮空' : '轮到时移至队尾，计一次轮空', '移至队尾后自动解除；轮到之前可以取消']
  } else {
    outcomes = [count >= 3 ? '下一次轮到时仍未取消，自动移除' : '每次轮到时移至队尾，计一次轮空', '离开期间不参与游玩组合']
  }
  const counting = '轮空一次和暂时离开期间的轮空次数合并计算，游玩一轮后清零。'
  let note = ''
  if (mode === 'skip_one_turn') {
    note = (count === 2 ? '此后再轮到时，如果仍设置了轮空一次或暂时离开，登记会自动移除。' : '') + counting
  } else if (mode === 'temporary_leave') {
    note = `返回后，请手动取消暂时离开。${count < 3 ? '累计轮空 3 次后，再次轮到时仍未取消，登记会自动移除。' : ''}${counting}`
  }
  const own = registration.display_id
  return {
    rows: [{
      icon: 'postpone',
      tone: 'absence',
      name: registration.fixed_pair ? `${own}、${partnerName || '另一份登记'}` : own,
      outcomes: [
        ...(count > 0 && mode !== 'defer' ? [{ text: `已轮空 ${count} 次`, tone: 'absence' }] : []),
        ...outcomes.map((text, index) => ({ text, tone: atLimit && index === 0 ? 'red' : '' }))
      ]
    }],
    note
  }
}

/** The other registration of a fixed pair, left behind by a transfer; empty without one. */
export function transferRows({ registration, partnerName }) {
  if (!registration?.fixed_pair) return []
  return [{
    icon: 'dissolve-pair',
    name: partnerName || '另一份登记',
    outcomes: [
      { text: `解除与“${registration.display_id}”的固定组合` },
      { text: `留在 ${registration.machine_name}，${OPEN_TO_JOIN}` }
    ]
  }]
}

/** 解除固定组合？ from 更改游玩偏好: this registration takes [preference], the other one 允许他人加入. */
export function releasePairDialog({ registration, partnerName, preference }) {
  // The pair shares its 暂缓一次, 轮空一次 or 暂时离开; releasing the pair cancels none of them.
  const note = registration.deferred_once
    ? '两份登记的暂缓一次不会因解除固定组合而取消。'
    : registration.skips_one_turn
      ? '两份登记的轮空一次不会因解除固定组合而取消。'
      : registration.temporarily_away
        ? '两份登记的暂时离开不会因解除固定组合而取消。共同轮空的次数计入两份登记，此前的轮空次数各自保留。'
        : ''
  return {
    lead: registration.position === 'PLAYING'
      ? '本轮游玩照常进行，解除在本轮游玩结束后生效。'
      : '解除后，等待位置会重新划分，两份登记不一定再在同一轮游玩。',
    rows: [
      {
        name: registration.display_id,
        outcomes: [{ text: `本次游玩偏好改为“${preference === 'SOLO' ? '单人游玩' : '允许他人加入'}”` }]
      },
      { name: partnerName || '另一份登记', outcomes: [{ text: OPEN_TO_JOIN }] }
    ],
    note
  }
}

/** 退出排队？: with a fixed pair, who leaves and who stays; while playing, what becomes of the place. */
export function leaveDialog({ registration, partnerName }) {
  return {
    lead: `“${registration.display_id}”退出排队后，这份登记将立即失效。仍需游玩时，请重新加入排队。`,
    rows: registration.fixed_pair
      ? departureRows({ name: registration.display_id, partnerName, state: registration, icon: 'leave-queue', outcome: '退出排队' })
      : [],
    // Somebody away from the venue cannot see the playing position; the terminal's players can.
    note: registration.position === 'PLAYING'
      ? '系统不会自动补入其他登记。如果游玩位置空出，需要手动开始下一轮。'
      : ''
  }
}

/**
 * 选择朋友的登记: what becomes of the two registrations when [friendId] is chosen, as the
 * terminal's 选择现有登记 says it: the earlier of the two goes back to the later one's round.
 * [positions] are the machine's own waiting positions.
 */
export function friendPairDialog({ registration, positions, friendId, friendName }) {
  const placeOf = (id) => positions.findIndex((position) => position.registrations.some((item) => item.registrationId === id))
  const own = placeOf(registration.registration_id)
  const friend = placeOf(friendId)
  const kept = '其他允许他人加入的登记可能重新组合，游玩轮次不会推迟。'
  if (own < 0 || friend < 0) return { rows: [], note: `组成固定组合时，两份登记中较靠前的一份会后移，其他玩家不会因此延后。${kept}` }
  if (own === friend) {
    return { rows: [{ name: `${registration.display_id}、${friendName}`, outcomes: [{ text: '游玩轮次不变' }] }], note: kept }
  }
  const [earlier, later, from] = own < friend
    ? [registration.display_id, friendName, own]
    : [friendName, registration.display_id, friend]
  return {
    rows: [{
      name: earlier,
      outcomes: [{ text: `从位置 ${registration.machine_id}${from + 1} 后移，与“${later}”在同一轮游玩`, tone: 'absence' }]
    }],
    note: kept
  }
}
