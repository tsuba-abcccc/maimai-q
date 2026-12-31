import assert from 'node:assert/strict'
import test from 'node:test'
import { CLOSING_WARNING_CONFIRM, closingWarningText } from '../src/queue/waitEstimateCopy.js'
import { leaveConfirmation, postponeConfirmation } from '../src/queue/queueActionAvailability.js'
import { enterPlayingDialog, operationBandItems } from '../src/queue/operationDialogs.js'
import { endRoundTexts, enterPlayingButton, noShowConfirmation, ownActions, playerQueueActionBody, positionActions, registrationActions, sendPlayerQueueAction, successTitle } from '../src/queue/playerQueueActions.js'
import { queueSelfStatusTitle, queueSelfStatusDetail, staleNoticeText } from '../src/queue/queueSnapshot.js'

test('closing warnings distinguish selecting a machine from submitting a registration', () => {
  const warning = { machineName: '机台 A', minutes: 45, closingTime: '22:00', alternativeMachineNames: ['机台 B'] }
  const select = closingWarningText({ ...warning, submitting: false })
  assert.match(select, /机台 A.*45 分钟.*22:00.*机台 B/)
  assert.doesNotMatch(select, /加入排队？/)
  assert.equal(closingWarningText(warning), select + '是否仍要加入排队？')
  assert.equal(CLOSING_WARNING_CONFIRM, '加入排队')
})

test('postponement and no-show confirmations identify the affected registrations', () => {
  for (const [mode, action] of [['defer', '暂缓一次'], ['skip_one_turn', '轮空一次'], ['temporary_leave', '暂时离开']]) {
    for (const pair of [true, false]) {
      const copy = postponeConfirmation({ display_id: '北川', fixed_pair: pair }, mode)
      const label = (pair ? '整组' : '') + action
      assert.equal(copy.title, label + '？')
      assert.equal(copy.confirm, '确认' + label)
    }
  }
  const machine = { id: 'A', name: '机台 A' }
  const registrations = [{ displayId: '北川' }]
  const single = noShowConfirmation({ machine, registrations, playing: true, resolution: 'REMOVE' })
  assert.equal(single.title, '移除这份登记？')
  assert.equal(single.confirm, '确认移除')
  assert.match(single.text, /系统会自动开始下一轮/)
  const group = noShowConfirmation({ machine, registrations: [...registrations, { displayId: '小林' }], playing: true, resolution: 'MOVE_TO_TAIL' })
  assert.equal(group.title, '整组移至队尾？')
  assert.match(group.text, /本次不会重新进入游玩位置/)
})

test('the third missed turn moves the registration, the following missed turn removes it', () => {
  for (const mode of ['skip_one_turn', 'temporary_leave']) {
    for (const fixed_pair of [true, false]) {
      const registration = { display_id: '北川', fixed_pair, temporary_away_skipped_turns: 2 }
      const third = postponeConfirmation(registration, mode)
      assert.match(third.detail, /移至队尾/)
      const next = postponeConfirmation({ ...registration, temporary_away_skipped_turns: 3 }, mode)
      const copy = [next.detail, next.limitNotice, next.note].join('')
      // Only the guide's own denial (而不会移至队尾) may name the tail (copy consistency 2026-12-21).
      assert.doesNotMatch(copy, /(?<!不会)移至队尾/)
      assert.match(copy, /下一次轮到.*登记会(被)?自动移除/)
      assert.equal(copy.match(/自动移除/g).length, 1)
    }
  }
})

test('leaving ends a registration while finishing a round normally keeps it', () => {
  const player = { displayId: '北川' }
  const machine = { id: 'A', name: '机台 A', playing: [player] }
  const next = [{ displayId: '甲' }]
  assert.equal(leaveConfirmation(player).detail, '“北川”退出排队后，这份登记将立即失效。仍需游玩时，请重新加入排队。')
  const round = endRoundTexts({ machine, next, nextName: '位置 A1', closingGrace: false })
  assert.match(round.main, /位置 A1 中的登记将立即进入游玩位置/)
  assert.match(round.remove, /“甲”的登记将立即进入游玩位置 A/)
  assert.match(endRoundTexts({ machine, next, nextName: '', closingGrace: false }).main, /下方的登记将立即进入游玩位置/)
  assert.equal(endRoundTexts({ machine, next, closingGrace: true }).main, '结束本轮后，本轮玩家的登记不会回到队尾。')
})

test('an empty playing position can start the next round when the terminal lists it', () => {
  const next = { registrationId: 'next', displayId: '北川', onlineRegistrationPendingCheckIn: false }
  const machine = {
    id: 'A', operational: true, playing: [],
    waitingPositions: [{ registrations: [next] }]
  }
  const access = { allowed: true, reason: null, operations: ['ENTER_PLAYING_POSITION'] }
  const button = enterPlayingButton({ access, machine, extras: new Map(), terminalOnline: true, busy: false })
  assert.equal(button.action, 'ENTER_PLAYING_POSITION')
  assert.equal(button.title, '进入游玩位置')
  assert.equal(button.enabled, true)
  assert.deepEqual(enterPlayingDialog({ machine, next: [next], nextName: '位置 A1' }).rows, [{
    icon: 'enter-playing', tone: 'blue', name: '北川',
    outcomes: [{ text: '从位置 A1 进入游玩位置 A', tone: 'blue' }]
  }])
  const body = playerQueueActionBody({
    action: 'ENTER_PLAYING_POSITION', machine, queueId: 'queue', queueRevision: 3,
    machineConfigurationRevision: 1, registrationIds: [next.registrationId]
  })
  assert.deepEqual(body.registration_ids, [])
})

test('only a stale snapshot suspends estimates, even if the connection drops', () => {
  assert.equal(staleNoticeText('今天 20:10:05', true, false), '队列状态更新于今天 20:10:05，暂不显示预计等待时间。')
  assert.equal(staleNoticeText('20:30', false, true), '队列状态更新于 20:30，恢复连接后会自动刷新。')
  assert.equal(staleNoticeText('12 月 1 日 10:00:00', true, true),
    '队列状态更新于 12 月 1 日 10:00:00，暂不显示预计等待时间。恢复连接后会自动刷新。')
  assert.equal(staleNoticeText('', true, false), '暂不显示预计等待时间。')
})

test('offline status only refers to a position when the last snapshot has one', () => {
  const offline = { terminalOnline: false, accountSessionActive: true }
  assert.equal(queueSelfStatusTitle(offline), '队列状态待更新')
  assert.equal(queueSelfStatusDetail(offline), '现场终端已离线，暂时无法确认你的排队状态。恢复同步后，请重新确认队列状态。')
  assert.equal(queueSelfStatusDetail({ ...offline, snapshotStale: true }),
    '队列状态已长时间未更新，暂时无法确认你的排队状态。恢复同步后，请重新确认队列状态。')
  assert.equal(queueSelfStatusDetail({ ...offline, location: { label: '位置 A2' } }),
    '上次同步时，你的登记在位置 A2。现场终端恢复同步后，请重新确认排队位置。')
})

test('setting temporary absence is distinct from being absent from the queue', () => {
  const state = { terminalOnline: true, queueId: 'q', identity: { queueId: 'q' } }
  const location = { machine: { operational: true }, registration: { temporarilyAway: true } }
  assert.equal(queueSelfStatusTitle({ ...state, location }), '已设置“暂时离开”')
  assert.equal(queueSelfStatusTitle(state), '你的登记当前不在队列中')
})

test('a no-show reports the terminal result even when the requested action was removal', async (t) => {
  const detail = '“甲”的登记已回到 机台 B 原来的等待顺序，未到场记录未增加。“乙”的登记已移除。'
  const replies = [
    { status: 'PENDING', command_id: 'one' },
    { status: 'APPLIED', result_detail: detail },
    { status: 'APPLIED' }
  ]
  const original = globalThis.window
  globalThis.window = { setTimeout, clearTimeout }
  t.after(() => { globalThis.window = original })
  t.mock.method(globalThis, 'fetch', async () => Response.json(replies.shift()))
  const body = { request_id: 'one', action: 'MARK_NO_SHOW', no_show_resolution: 'REMOVE' }
  const send = () => sendPlayerQueueAction({
    accountApiUrl: '/account', commandApiBase: '/commands', csrfHeaders: () => ({}),
    body, title: successTitle(body.action)
  })
  const mixed = await send()
  assert.equal(mixed.title, '已记录未到场')
  assert.equal(mixed.detail, detail)
  const older = await send()
  assert.equal(older.title, '已记录未到场')
  assert.equal(older.detail, '现场终端已完成这次操作。')
})

test('what only the terminal does for the own registration is a grey title without a button', () => {
  const registration = (id, extra = {}) => ({ registrationId: id, displayId: id, preference: 'OPEN_TO_JOIN', ...extra })
  const position = (...registrations) => ({ registrations })
  const now = 1_800_000_000_000
  const machine = (playing, waiting, extra = {}) => ({
    id: 'A', name: '机台 A', capacity: 2, operational: true, playing, waitingPositions: waiting,
    playingStartedAt: now - 25 * 60_000, ...extra
  })
  const allowed = { allowed: true, reason: null, reasonText: '', operatorName: '北川', registrationId: 'own', operations: [] }
  const scan = { ...allowed, allowed: false, reason: 'ON_SITE_CONFIRMATION_REQUIRED' }
  const band = (access, place, isPlaying = false) => {
    const own = [...place.playing, ...place.waitingPositions.flatMap((item) => item.registrations)].find((item) => item.registrationId === 'own')
    const actions = ownActions({ access, machine: place, registration: own, isPlaying, extras: new Map(), nowMillis: now, terminalOnline: true, busy: false })
    return { actions, items: operationBandItems({ actions, kind: 'own', machine: place, registrations: [own] }) }
  }

  // 补入至游玩位置 beside 结束本轮 of the round it would join.
  const joins = machine([registration('甲')], [position(registration('own'))])
  for (const access of [allowed, scan]) {
    const { actions, items } = band(access, joins)
    assert.deepEqual(items.map((item) => item.title), ['游玩开始时', '屏幕记录与现场不一致时'])
    assert.equal(items[0].description, '上一组游玩结束后，点按“结束本轮”。')
    assert.equal(items[0].button.event, 'end-round')
    assert.equal(items[1].button, null)
    assert.equal(items[1].icon, null)
    assert.match(items[1].description, /^只能在现场终端上使用“补入至游玩位置”，/)
    assert.equal(actions.correction.secondaryDescription, null)
    // The gate is for 结束本轮 alone.
    assert.equal(Boolean(actions.gate), access === scan)
  }

  // 推进至此位置 of a later position: nothing here waits for the scan, so none is asked for.
  const later = machine([registration('甲'), registration('乙')], [position(registration('丙'), registration('丁')), position(registration('own'))])
  for (const access of [allowed, scan]) {
    const { actions, items } = band(access, later)
    assert.equal(actions.gate, null)
    assert.equal(items.length, 1)
    assert.equal(items[0].button, null)
    assert.equal(items[0].icon, null)
    assert.match(items[0].description, /^只能在现场终端上使用“推进至此位置”，/)
  }

  // While it plays, both can be used here; 玩家不在现场时 is never among them.
  const { items } = band(allowed, machine([registration('own'), registration('甲')], []), true)
  assert.deepEqual(items.map((item) => [item.title, item.button.text, item.button.enabled]), [
    ['游玩结束时', '结束本轮', true],
    ['屏幕记录与现场不一致时', '撤回至等待顺序', true]
  ])
})

test('waiting registration order correction keeps the terminal alternative', () => {
  const registration = (id, extra = {}) => ({ registrationId: id, displayId: id, preference: 'OPEN_TO_JOIN', ...extra })
  const machine = {
    id: 'A', name: '机台 A', capacity: 2, operational: true,
    playing: [registration('甲')],
    waitingPositions: [{ registrations: [registration('own')] }, { registrations: [registration('later')] }]
  }
  const access = { allowed: true, reason: null, reasonText: '', operatorName: '北川', registrationId: null,
    operations: ['MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND'] }
  const first = registrationActions({ access, machine, registration: machine.waitingPositions[0].registrations[0], isPlaying: false,
    extras: new Map(), nowMillis: Date.now(), terminalOnline: true, busy: false })
  for (const kind of ['registration', 'position']) {
    const items = operationBandItems({ actions: first, kind, machine, registrations: machine.waitingPositions[0].registrations })
    assert.deepEqual(items.map(item => item.title), ['玩家不在现场时', '屏幕记录与现场不一致时'])
    assert.equal(items[0].icon, 'no-show')
    assert.equal(items[1].icon, null)
    assert.equal(items[1].button.icon, 'move-into-playing')
  }
  assert.equal(first.correction.title, '补入至游玩位置')
  assert.equal(first.correction.secondaryDescription, '或者在现场终端上调整这份登记在等待顺序中的先后。')
  const later = registrationActions({ access, machine, registration: machine.waitingPositions[1].registrations[0], isPlaying: false,
    extras: new Map(), nowMillis: Date.now(), terminalOnline: true, busy: false })
  assert.equal(later.correction.onlyOnTerminal, true)
  assert.equal(later.correction.description, '只能在现场终端上调整这份登记在等待顺序中的先后。')
  const position = positionActions({ access, machine, registrations: machine.waitingPositions[1].registrations,
    isPlaying: false, extras: new Map(), nowMillis: Date.now(), terminalOnline: true, busy: false })
  assert.equal(position.correction.onlyOnTerminal, true)
  assert.equal(position.correction.description, '在现场终端上拖动等待位置的标题，可交换两个位置的先后。')

  const single = {
    ...machine,
    waitingPositions: [{ registrations: [registration('only')] }]
  }
  const accessWithoutMove = { ...access, operations: [] }
  const singleActions = registrationActions({ access: accessWithoutMove, machine: single, registration: single.waitingPositions[0].registrations[0], isPlaying: false,
    extras: new Map(), nowMillis: Date.now(), terminalOnline: true, busy: false })
  assert.equal(singleActions.correction.onlyOnTerminal, true)
  assert.equal(singleActions.correction.description, '等待中的登记少于 2 份，不需要调整顺序。')

  const fixedPair = {
    ...machine,
    waitingPositions: [{ registrations: [registration('pair-a', { fixedPair: true, fixedPairId: 'pair' }), registration('pair-b', { fixedPair: true, fixedPairId: 'pair' })] }]
  }
  const pairActions = registrationActions({ access: accessWithoutMove, machine: fixedPair, registration: fixedPair.waitingPositions[0].registrations[0], isPlaying: false,
    extras: new Map(), nowMillis: Date.now(), terminalOnline: true, busy: false })
  assert.equal(pairActions.correction.onlyOnTerminal, true)
  assert.equal(pairActions.correction.description, '只能在现场终端上调整这份登记在等待顺序中的先后。')
})

test('停用机台的等待位置和登记不再追加换序指引', () => {
  const reg = registrationId => ({ registrationId, displayId: registrationId, preference: 'OPEN_TO_JOIN' })
  const nowMillis = 1800000000000
  const machine = {
    id: 'A', name: '机台 A', capacity: 2, operational: false, playing: [reg('p')],
    waitingPositions: ['a', 'b', 'c'].map(id => ({ registrations: [reg(id)] })),
    playingStartedAt: nowMillis - 45 * 60000
  }
  const access = { allowed: true, registrationId: 'a', operations: ['MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND'] }
  const base = { access, machine, isPlaying: false, extras: new Map(), nowMillis, terminalOnline: true, busy: false }
  for (const { registrations } of machine.waitingPositions) {
    const actions = positionActions({ ...base, registrations })
    const cells = operationBandItems({ actions, kind: 'position', machine, registrations })
    assert.doesNotMatch(JSON.stringify(cells), /拖动等待位置|调整这份登记/)
    if (registrations[0].registrationId !== 'a') {
      assert.equal(cells.at(-1).icon, null)
      assert.equal(cells.at(-1).button.enabled, false)
      assert.match(cells.at(-1).description, /停止使用/)
    }
    const details = registrationActions({ ...base, registration: registrations[0] })
    assert.doesNotMatch(JSON.stringify(details), /或者在现场终端/)
  }
  assert.doesNotMatch(JSON.stringify(ownActions({ ...base, registration: machine.waitingPositions[0].registrations[0] })), /或者在现场终端/)
})
