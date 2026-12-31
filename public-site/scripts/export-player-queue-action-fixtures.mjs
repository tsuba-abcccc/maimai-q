// Writes what the website's playerQueueActions.js answers (玩家操作现场队列, 1.4.0) for the queue
// page's scenario snapshots, so that the player app's port (player-client PlayerQueueActions.kt)
// is held to the same rules and sentences, word for word:
//
//   node public-site/scripts/export-player-queue-action-fixtures.mjs          writes the fixtures
//   node public-site/scripts/export-player-queue-action-fixtures.mjs --check  fails when they are stale
//
// The fixtures are android/player-client/src/test/resources/player-queue-action-fixtures.json,
// which the Kotlin test PlayerQueueActionParityTest reads. Whoever changes playerQueueActions.js
// changes PlayerQueueActions.kt in the same piece of work and runs this script again; the test
// fails until both are done (it compares the module's hash with the one recorded here).
//
// Needs no installed packages: the one import of 'vue' is answered with a small stand-in.

import { registerHooks } from 'node:module'
import { createHash } from 'node:crypto'
import { existsSync, mkdirSync, readFileSync, writeFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath, pathToFileURL } from 'node:url'

process.env.TZ = 'Asia/Shanghai'

const here = dirname(fileURLToPath(import.meta.url))
const queueDirectory = resolve(here, '../src/queue')
const fixturesPath = resolve(here, '../../android/player-client/src/test/resources/player-queue-action-fixtures.json')
const SOURCE = 'playerQueueActions.js'

registerHooks({
  resolve(specifier, context, nextResolve) {
    if (specifier === 'vue') {
      return { url: 'data:text/javascript,export const ref=(value)=>({value})', shortCircuit: true }
    }
    return nextResolve(specifier, context)
  }
})
globalThis.window = {
  setTimeout: (callback) => { setImmediate(callback); return 0 },
  clearTimeout: () => {},
  addEventListener: () => {},
  removeEventListener: () => {}
}
globalThis.document = { visibilityState: 'visible', addEventListener: () => {}, removeEventListener: () => {} }

const load = (name) => import(pathToFileURL(resolve(queueDirectory, name)).href)
const actions = await load(SOURCE)
const snapshotModule = await load('queueSnapshot.js')
const pageScenarios = await import(pathToFileURL(resolve(here, 'queue-page-scenarios.mjs')).href)
const NOW = pageScenarios.NOW
const MINUTE = 60000

// The scenario snapshots, and one more where the terminal names the next group and marks the
// registrations that 暂缓一次 and 未到场 treat apart (defer_one_round_used, online_registration_not_played).
const snapshots = structuredClone(pageScenarios.snapshots)
{
  const flagged = structuredClone(snapshots.busy)
  const machineA = (Array.isArray(flagged.machines) ? flagged.machines : Object.values(flagged.machines)).find((machine) => machine.id === 'A')
  machineA.playing_started_at = NOW - 2 * MINUTE
  machineA.playing.forEach((registration) => { registration.next_group = false })
  machineA.waiting_positions.forEach((position, index) => {
    position.registrations.forEach((registration) => {
      registration.next_group = index === 1
      if (index === 0) registration.online_registration_not_played = true
    })
  })
  snapshots.flagged = flagged
}
// 1.4.1: the two registrations playing at machine A of busy as a fixed pair (撤回 of one of them).
{
  const pairs = structuredClone(snapshots.busy)
  const machineA = (Array.isArray(pairs.machines) ? pairs.machines : Object.values(pairs.machines)).find((machine) => machine.id === 'A')
  machineA.playing.forEach((registration) => {
    registration.fixed_pair = true
    registration.fixed_pair_id = 'pair-of-machine-a'
  })
  snapshots.pairs = pairs
}
// 1.4.1: one registration playing at machine A, and the terminal's next group of two paired
// machines is a later waiting position (those ahead go to the other machine): 补入至游玩位置
// is not offered, the terminal would refuse it (review 2026-12-16).
{
  const pairedNext = structuredClone(snapshots.flagged)
  const machineA = (Array.isArray(pairedNext.machines) ? pairedNext.machines : Object.values(pairedNext.machines)).find((machine) => machine.id === 'A')
  machineA.playing = machineA.playing.slice(0, 1)
  machineA.waiting_positions.forEach((position, index) => {
    position.registrations.forEach((registration) => {
      delete registration.online_registration_not_played
      registration.next_group = index === 3
    })
  })
  snapshots.pairedNext = pairedNext
}
// 2026-12-22: one registration playing at machine A of busy, so that 补入至游玩位置 is offered for
// those of 位置 A1, and is done on the terminal only for the player's own.
{
  const fillIn = structuredClone(snapshots.busy)
  const machineA = (Array.isArray(fillIn.machines) ? fillIn.machines : Object.values(fillIn.machines)).find((machine) => machine.id === 'A')
  machineA.playing = machineA.playing.slice(0, 1)
  snapshots.fillIn = fillIn
}
const SNAPSHOT_NAMES = Object.keys(snapshots)

function readSnapshot(name) {
  const data = structuredClone(snapshots[name])
  data.received_at = NOW - 10000
  const { machines } = snapshotModule.normalizeSnapshotMachines(data)
  // As the queue page reads it with the terminal online (QueueStatusPanel.vue, businessHoursClosingGrace).
  const closingGrace = snapshotModule.queueClosingGrace(snapshotModule.normalizeBusinessHours(data.business_hours), true)
  return { machines, extras: actions.collectRegistrationExtras(data), closingGrace }
}

const ACCESS = {
  none: null,
  allowed: { available: true, allowed: true, operator_name: '北川', registration_id: null },
  allowedOwnA: { available: true, allowed: true, operator_name: '星野', registration_id: 'a'.repeat(24) },
  allowedOwnF: { available: true, allowed: true, operator_name: '固定甲', registration_id: 'f'.repeat(24) },
  // In the group that enters next at machine A of busy (位置 A1, with 柚子).
  allowedOwnC: { available: true, allowed: true, operator_name: '小雨', registration_id: 'c'.repeat(24) },
  // 1.4.1: the terminal carries out 补入至游玩位置 for players (operations).
  allowedMove: { available: true, allowed: true, operator_name: '北川', registration_id: null, operations: ['MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND', ' finish_round ', 3, ''] },
  scan: { available: true, allowed: false, reason: 'ON_SITE_CONFIRMATION_REQUIRED', operator_name: '北川' },
  scanMove: { available: true, allowed: false, reason: 'ON_SITE_CONFIRMATION_REQUIRED', operator_name: '北川', operations: ['MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND'] },
  scanOwnA: { available: true, allowed: false, reason: 'ON_SITE_CONFIRMATION_REQUIRED', operator_name: '星野', registration_id: 'a'.repeat(24) },
  scanOwnC: { available: true, allowed: false, reason: 'ON_SITE_CONFIRMATION_REQUIRED', operator_name: '小雨', registration_id: 'c'.repeat(24) },
  scanOwnF: { available: true, allowed: false, reason: 'ON_SITE_CONFIRMATION_REQUIRED', operator_name: '固定甲', registration_id: 'f'.repeat(24) },
  blocked: { available: true, allowed: false, reason: 'blocked', operator_name: '北川' },
  offline: { available: true, allowed: false, reason: 'TERMINAL_OFFLINE', operator_name: '北川' },
  other: { available: true, allowed: false, reason: 'SOMETHING_NEW', reason_text: '  另一个原因。  ', operator_name: '北川' },
  otherSilent: { available: true, allowed: false, operator_name: '北川' },
  unavailable: { available: false }
}
const accessOf = (key) => actions.readPlayerQueueAccess(ACCESS[key] === null ? null : { player_queue_actions: ACCESS[key] })

const cases = []
const add = (fn, args, result) => { cases.push({ fn, args, result: result === undefined ? null : result }) }
const ids = (registrations) => registrations.map((registration) => registration.registrationId)
const plainGate = (gate) => (gate ? { scan: gate.kind === 'scan', title: gate.title ?? null, text: gate.text } : null)
const plainCorrection = (part) => (part
  ? { action: part.action, title: part.title, description: part.description, enabled: part.enabled, onlyOnTerminal: part.onlyOnTerminal === true, secondaryDescription: part.secondaryDescription || null }
  : null)
const plainEndRound = (part) => (part
  ? { enabled: part.enabled, reason: part.reason, removeCurrent: part.removeCurrent, description: part.description }
  : null)
const plainActions = (result) => (result
  ? {
      gate: plainGate(result.gate),
      group: result.group,
      own: result.own,
      endRound: plainEndRound(result.endRound),
      remove: { title: result.remove.title, enabled: result.remove.enabled, reason: result.remove.reason },
      correction: plainCorrection(result.correction),
      noShow: result.noShow ? { title: result.noShow.title, description: result.noShow.description, enabled: result.noShow.enabled } : null
    }
  : null)

const plainRegistrationActions = (result) => (result
  ? {
      gate: plainGate(result.gate),
      remove: { title: result.remove.title, enabled: result.remove.enabled, reason: result.remove.reason },
      correction: plainCorrection(result.correction),
      noShow: result.noShow ? { title: result.noShow.title, description: result.noShow.description, enabled: result.noShow.enabled } : null
    }
  : null)
const plainOwnActions = (result) => (result
  ? { gate: plainGate(result.gate), endRound: plainEndRound(result.endRound), correction: plainCorrection(result.correction) }
  : null)
const plainRoundButton = (result) => (result ? { enabled: result.enabled, reason: result.reason, gate: plainGate(result.gate) } : null)

for (const key of Object.keys(ACCESS)) {
  const access = accessOf(key)
  add('readAccess', { access: key }, access)
  for (const [terminalOnline, busy] of [[true, false], [false, false], [true, true]]) {
    add('accessGate', { access: key, terminalOnline, busy }, plainGate(actions.accessGate(access, { terminalOnline, busy })))
  }
}

for (const name of SNAPSHOT_NAMES) {
  const { machines, extras, closingGrace } = readSnapshot(name)
  add('extras', { snapshot: name }, Object.fromEntries([...extras.entries()].sort(([a], [b]) => a.localeCompare(b))))
  for (const machine of machines) {
    add('nextWaitingGroup', { snapshot: name, machine: machine.id }, ids(actions.nextWaitingGroup(machine, extras)))
    // 结束本轮 in place of 新登记预计等待 (1.4.1).
    for (const key of ['none', 'allowed', 'allowedOwnA', 'scan', 'blocked', 'other']) {
      for (const offset of key.startsWith('allowed') ? [0, -6 * MINUTE, 15 * MINUTE] : [0]) {
        for (const [terminalOnline, busy] of key === 'allowed' ? [[true, false], [false, false], [true, true]] : [[true, false]]) {
          for (const grace of key.startsWith('allowed') ? [closingGrace, !closingGrace] : [closingGrace]) {
            add('machineRoundButton', { snapshot: name, machine: machine.id, access: key, now: offset, terminalOnline, busy, closingGrace: grace },
              plainRoundButton(actions.machineRoundButton({ access: accessOf(key), machine, nowMillis: NOW + offset, terminalOnline, busy, closingGrace: grace })))
          }
        }
      }
    }
    const nextGroup = actions.nextWaitingGroup(machine, extras)
    const places = [[null, machine.playing], ...machine.waitingPositions.map((position, index) => [index, position.registrations])]
    for (const [index, registrations] of places) {
      if (!registrations.length) continue
      const isPlaying = index === null
      const base = { snapshot: name, machine: machine.id, index }
      add('roundJustStarted', { ...base, now: 0 }, actions.roundJustStarted(machine, NOW))
      const positionCase = (key, offset, terminalOnline, busy, grace) => {
        add('positionActions', { ...base, access: key, now: offset, terminalOnline, busy, closingGrace: grace }, plainActions(actions.positionActions({
          access: accessOf(key),
          machine,
          registrations,
          isPlaying,
          extras,
          nowMillis: NOW + offset,
          terminalOnline,
          busy,
          closingGrace: grace
        })))
      }
      for (const key of ['allowed', 'allowedOwnA', 'allowedOwnC', 'allowedOwnF', 'allowedMove', 'scan', 'blocked', 'other']) {
        // The times matter only where something is offered: a gate greys everything alike.
        for (const offset of key.startsWith('allowed') ? [0, -6 * MINUTE, 15 * MINUTE] : [0]) {
          for (const [terminalOnline, busy] of key === 'allowed' ? [[true, false], [false, false], [true, true]] : [[true, false]]) {
            positionCase(key, offset, terminalOnline, busy, closingGrace)
          }
        }
      }
      // The playing position the other way round in closing grace, where ending the round removes
      // its registrations: by another player, and by one whose own registration may be among them.
      if (isPlaying) {
        for (const key of ['allowed', 'allowedOwnA']) positionCase(key, 0, true, false, !closingGrace)
      }
      // One registration of another player (1.4.1): its menu, its sentences and its requests.
      for (const [registrationIndex, registration] of registrations.entries()) {
        const single = { ...base, registration: registrationIndex }
        for (const key of ['none', 'allowed', 'allowedMove', 'allowedOwnA', 'allowedOwnC', 'scan', 'scanMove', 'blocked']) {
          for (const [terminalOnline, busy] of key === 'allowed' ? [[true, false], [false, false], [true, true]] : [[true, false]]) {
            add('registrationActions', { ...single, access: key, now: 0, terminalOnline, busy, closingGrace },
              plainRegistrationActions(actions.registrationActions({
                access: accessOf(key), machine, registration, isPlaying, extras, nowMillis: NOW, terminalOnline, busy, closingGrace
              })))
          }
        }
        // The player's own registration (2026-12-22): its band of 我的排队, at the times that matter.
        for (const key of ['none', 'allowed', 'allowedOwnA', 'allowedOwnC', 'allowedOwnF', 'scanOwnA', 'scanOwnC', 'scanOwnF']) {
          for (const offset of [0, 15 * MINUTE]) {
            for (const grace of [closingGrace, !closingGrace]) {
              const own = actions.ownActions({
                access: accessOf(key), machine, registration, isPlaying, extras, nowMillis: NOW + offset, terminalOnline: true, busy: false, closingGrace: grace
              })
              // Null for everybody else's: one case of each is enough.
              if (own || (offset === 0 && grace === closingGrace)) {
                add('ownActions', { ...single, access: key, now: offset, terminalOnline: true, busy: false, closingGrace: grace }, plainOwnActions(own))
              }
            }
          }
        }
        if (isPlaying) add('withdrawRegistrationText', single, actions.withdrawRegistrationText(machine, registration))
        add('withdrawConfirmationText', single, actions.withdrawConfirmationText(machine, [registration]))
        if (!isPlaying) add('moveIntoPlayingText', single, actions.moveIntoPlayingText(machine, registration))
        add('removalFixedPairNotice', single, actions.removalFixedPairNotice([registration]))
        add('noShowReason', single, actions.noShowReason(machine, [registration], extras))
        add('noShowChoices', { ...single, allowDefer: true }, actions.noShowChoices({ machine, registrations: [registration], playing: isPlaying, extras, allowDefer: true }))
        if (name === 'busy' || name === 'flagged' || name === 'pairs') {
          const singleActions = isPlaying
            ? ['REMOVE_REGISTRATIONS', 'MARK_NO_SHOW', 'RETURN_PLAYING_TO_WAITING_FRONT']
            : ['REMOVE_REGISTRATIONS', 'MARK_NO_SHOW', 'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND']
          for (const action of singleActions) {
            const body = actions.playerQueueActionBody({
              action,
              machine,
              queueId: '44444444-5555-4666-8777-888888888888',
              queueRevision: 41,
              machineConfigurationRevision: 3,
              registrationIds: [registration.registrationId],
              noShowResolution: action === 'MARK_NO_SHOW' ? 'REMOVE' : null
            })
            body.request_id = 'request'
            add('requestBody', { ...single, action }, JSON.parse(JSON.stringify(body)))
          }
        }
      }
      add('withdrawConfirmationText', base, actions.withdrawConfirmationText(machine, registrations))
      add('removalFixedPairNotice', base, actions.removalFixedPairNotice(registrations))
      add('noShowReason', base, actions.noShowReason(machine, registrations, extras))
      for (const allowDefer of [true, false]) {
        add('noShowChoices', { ...base, allowDefer }, actions.noShowChoices({ machine, registrations, playing: isPlaying, extras, allowDefer }))
      }
      for (const resolution of ['DEFER_ONE_ROUND', 'DEFER_GROUP_ONE_ROUND', 'MOVE_TO_TAIL', 'REMOVE']) {
        add('noShowConfirmation', { ...base, resolution }, actions.noShowConfirmation({ machine, registrations, playing: isPlaying, resolution }))
      }
      const paired = machine.pairedMachineId ? machines.find((other) => other.id === machine.pairedMachineId)?.name ?? '' : ''
      add('withdrawPairedNotice', { ...base, paired }, actions.withdrawPairedNotice(registrations, paired))
      for (const action of name === 'busy' || name === 'flagged' || name === 'pairs'
        ? ['FINISH_ROUND', 'REMOVE_REGISTRATIONS', 'MARK_NO_SHOW', 'ADVANCE_TO_WAITING_POSITION', 'RETURN_PLAYING_TO_WAITING_FRONT']
        : []) {
        const body = actions.playerQueueActionBody({
          action,
          machine,
          queueId: '44444444-5555-4666-8777-888888888888',
          queueRevision: 41,
          machineConfigurationRevision: 3,
          registrationIds: ids(registrations),
          noShowResolution: action === 'MARK_NO_SHOW' ? 'MOVE_TO_TAIL' : null
        })
        body.request_id = 'request'
        add('requestBody', { ...base, action }, JSON.parse(JSON.stringify(body)))
      }
    }
    const nextPosition = nextGroup.length
      ? machine.waitingPositions.findIndex((position) => position.registrations.some((registration) => registration.registrationId === nextGroup[0].registrationId))
      : -1
    const nextName = nextPosition >= 0 ? `位置 ${machine.id}${nextPosition + 1}` : ''
    for (const closingGrace of [false, true]) {
      add('endRoundTexts', { snapshot: name, machine: machine.id, nextName, closingGrace }, actions.endRoundTexts({ machine, next: nextGroup, nextName, closingGrace }))
    }
  }
}

for (const action of ['FINISH_ROUND', 'END_ROUND_ONLY', 'REMOVE_CURRENT_ROUND_AND_START_NEXT', 'ENTER_PLAYING_POSITION', 'REMOVE_REGISTRATIONS', 'ADVANCE_TO_WAITING_POSITION', 'RETURN_PLAYING_TO_WAITING_FRONT', 'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND', 'MARK_NO_SHOW', 'OTHER']) {
  for (const startsNext of [false, true]) add('successTitle', { action, startsNext }, actions.successTitle(action, { startsNext }))
}
for (const [name, group] of [['北川', false], ['北川', true]]) {
  add('copy', { name, group }, [
    actions.operatorNote(name),
    actions.removalOperatorNote(name, group),
    actions.affectedOperatorNote(name),
    actions.removalReminder(group),
    actions.removalNoShowExplanation(group)
  ])
}

// The scan of 在现场扫码后可以操作 (1.4.1): what an answer means, and what is shown when an older
// server answered without saying.
const ON_SITE_ANSWERS = {
  allowed140: { kind: 'ON_SITE_CONFIRMED', registration_id: 'a'.repeat(24), machine_id: 'A' },
  allowed: { kind: 'ON_SITE_CONFIRMED', allowed: true, reason: null, reason_text: null, registration_id: 'a'.repeat(24), machine_id: 'A' },
  offline: { kind: 'ON_SITE_CONFIRMED', allowed: false, reason: 'TERMINAL_OFFLINE', reason_text: ' 现场终端离线，暂不能使用移动设备操作队列。 ', registration_id: 'a'.repeat(24), machine_id: 'A' },
  notQueued: { kind: 'ON_SITE_CONFIRMED', allowed: false, reason: 'NOT_QUEUED', reason_text: '你当前没有正在排队的登记。', registration_id: null, machine_id: null },
  silent: { kind: 'ON_SITE_CONFIRMED', allowed: false, reason: 'SOMETHING_NEW' }
}
for (const [key, answer] of Object.entries(ON_SITE_ANSWERS)) {
  const result = actions.onSiteConfirmationResult(answer)
  add('onSiteConfirmationResult', { answer: key }, result)
  for (const access of ['none', 'allowed', 'scan', 'offline', 'blocked', 'other']) {
    add('onSiteConfirmationOutcome', { answer: key, access }, actions.onSiteConfirmationOutcome(result, accessOf(access)))
  }
}
for (const access of Object.keys(ACCESS)) {
  add('onSiteConfirmationOutcome', { answer: null, access }, actions.onSiteConfirmationOutcome(null, accessOf(access)))
}
for (const message of ['这张二维码已经更换，请扫描现场终端上正在显示的二维码。', '  ', null]) {
  add('onSiteConfirmationError', { message }, actions.onSiteConfirmationError(message))
}

const hash = createHash('sha256').update(readFileSync(resolve(queueDirectory, SOURCE))).digest('hex')
const lines = (items) => `[\n${items.map((item) => JSON.stringify(item)).join(',\n')}\n]`
const output = `{
"comment": "Written by public-site/scripts/export-player-queue-action-fixtures.mjs from scripts/queue-page-scenarios.mjs; do not edit by hand.",
"time_zone": "Asia/Shanghai",
"source": ${JSON.stringify({ [SOURCE]: hash })},
"now": ${NOW},
"access": ${JSON.stringify(ACCESS)},
"on_site_answers": ${JSON.stringify(ON_SITE_ANSWERS)},
"snapshots": ${JSON.stringify(snapshots)},
"cases": ${lines(cases)}
}
`
if (process.argv.includes('--check')) {
  const current = existsSync(fixturesPath) ? readFileSync(fixturesPath, 'utf8') : ''
  if (current !== output) {
    console.error(`player-client 的使用移动设备操作队列对照数据已过期（${fixturesPath}）：请运行 node public-site/scripts/export-player-queue-action-fixtures.mjs，并同步修改 PlayerQueueActions.kt。`)
    process.exit(1)
  }
  console.log(`对照数据是最新的：${cases.length} 条取值。`)
} else {
  mkdirSync(dirname(fixturesPath), { recursive: true })
  writeFileSync(fixturesPath, output)
  console.log(`已写入 ${cases.length} 条取值。`)
}
