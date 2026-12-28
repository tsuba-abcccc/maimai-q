<script setup>
// 结束本轮 on one page, as the terminal's (ManagementEndRoundSheet, 2026-12-22): the play time,
// the three ways as the radio list (结束本轮并开始下一轮 chosen at first), what will happen as a
// result list, 取消 beside 确认; during the closing grace period only removing, said in the
// amber reminder.
import { computed, ref } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import ChoiceList from '../components/ChoiceList.vue'
import ResultList from '../components/ResultList.vue'
import SheetActions from '../components/SheetActions.vue'
import SheetPrimary from '../components/SheetPrimary.vue'
import SheetText from '../components/SheetText.vue'
import SheetTitle from '../components/SheetTitle.vue'
import { evaluateBusinessHours } from '../model.js'
import QueueSheetChanged from './QueueSheetChanged.vue'
import { QUEUE_MACHINE_STOPPED_REASON, QUEUE_NO_EDIT_REASON } from './sheetScope.js'
import { nextWaitingGroup, playedMinutes, positionName, positionNameOf, roundPin, sameRoundPin } from './queueTab.js'

const props = defineProps({ sheet: { type: Object, required: true }, scope: { type: Object, required: true } })

// Who plays and who enters next when the sheet opened: the round is ended only while both are as
// they were (the terminal does not apply a plan made for an older queue).
const opened = props.scope.machine(props.sheet.machineId)
const pin = opened ? roundPin(opened) : null
const machine = computed(() => props.scope.machine(props.sheet.machineId))
const changed = computed(() => !machine.value || !pin || !pin.playing.length || !sameRoundPin(roundPin(machine.value), pin))

/** A round sheet over a machine that cannot act now (ManagementRoundRefusal): why, with 我知道了. */
const refusal = computed(() => {
  if (!props.scope.canEdit) return QUEUE_NO_EDIT_REASON
  if (!machine.value.operational) return QUEUE_MACHINE_STOPPED_REASON
  if (!machine.value.playing.length && !nextWaitingGroup(machine.value).length) return '当前没有可以进入游玩位置的登记。'
  return ''
})

const chosen = ref('next')
const label = computed(() => positionNameOf(machine.value, null))
const grace = computed(() => evaluateBusinessHours(props.scope.overview.terminalSettings.businessHours, props.scope.nowMillis).closingGracePeriod)
// The closing period can begin while the sheet is open: from then on only removal is allowed.
const selected = computed(() => (grace.value ? 'remove' : chosen.value))
const lead = computed(() => {
  const minutes = playedMinutes(machine.value, props.scope.nowMillis)
  const played = minutes ? `${label.value} 本轮已游玩 ${minutes} 分钟。` : `${label.value} 本轮刚刚开始。`
  return grace.value ? played : `${played}请选择结束方式。`
})
const choices = [
  { key: 'next', title: '结束本轮并开始下一轮' },
  { key: 'remove', title: '移除本轮玩家的登记并开始下一轮' },
  { key: 'only', title: '仅结束本轮' }
]
// The group that goes in next, as the terminal would let it in.
const next = computed(() => {
  const group = nextWaitingGroup(machine.value)
  return group.length ? group : null
})
const rows = computed(() => {
  const players = machine.value.playing.map((registration) => registration.displayId).join('、')
  const removing = selected.value === 'remove'
  const keepsPlayers = selected.value === 'next' && !next.value
  const list = []
  if (removing) list.push({ icon: 'remove-registration', iconColor: 'var(--red)', name: players, outcomes: [{ text: '从队列中移除', color: 'var(--red)' }] })
  else if (keepsPlayers) list.push({ icon: 'end-round', name: players, outcomes: [{ text: '继续游玩，游玩计时重新开始' }] })
  else list.push({ icon: 'end-round', name: players, outcomes: [{ text: '回到队尾' }] })
  const group = selected.value === 'only' ? null : next.value
  if (keepsPlayers) return list
  if (!group) {
    list.push({ icon: 'enter-playing', place: `${label.value} 会空出，需要手动开始下一轮。` })
    return list
  }
  const first = group[0]
  const index = machine.value.waitingPositions.find((position) =>
    position.registrations.some((registration) => registration.registrationId === first.registrationId))?.index ?? null
  const from = index === null ? null : positionName(props.scope.overview, machine.value, index)
  list.push({
    icon: 'enter-playing',
    iconColor: 'var(--blue)',
    name: group.map((registration) => registration.displayId).join('、'),
    outcomes: [{ text: from ? `从${from} 进入${label.value}` : `进入${label.value}`, color: 'var(--blue)' }]
  })
  return list
})

// Machine-level actions name no registration: the server refuses registration IDs for them. The
// machine equals the pin here, so its expected_playing_registration_ids are the pinned players
// and the terminal refuses if the round changed meanwhile.
function confirm() {
  const send = (action, reason, operation) => props.scope.send({ action, machine: machine.value, reason }, operation, machine.value.name)
  if (selected.value === 'next') send('FINISH_ROUND', '管理端结束本轮并开始下一轮', '结束本轮')
  else if (selected.value === 'only') send('END_ROUND_ONLY', '管理端仅结束本轮', '仅结束本轮')
  else send('REMOVE_CURRENT_ROUND_AND_START_NEXT', '管理端移除本轮登记并开始下一轮', '移除本轮玩家的登记并开始下一轮')
}
</script>

<template>
  <QueueSheetChanged v-if="changed" :scope="scope" />
  <AppSheet v-else-if="refusal" label="结束本轮" @close="scope.close()">
    <SheetTitle title="结束本轮" icon="end-round" />
    <SheetText :text="refusal" />
    <SheetPrimary text="我知道了" @click="scope.close()" />
  </AppSheet>
  <AppSheet v-else label="结束本轮" @close="scope.close()">
    <SheetTitle title="结束本轮" icon="end-round" />
    <SheetText :text="lead" />
    <div class="m-sheet-line"></div>
    <p v-if="grace" class="m-warning">闭店收尾期间，只能移除本轮玩家的登记并开始下一轮。</p>
    <template v-else>
      <p class="m-dialog-heading is-first">结束方式</p>
      <ChoiceList :choices="choices" :selected="selected" @select="(choice) => { chosen = choice.key }" />
    </template>
    <p class="m-dialog-heading" :class="{ 'is-first': grace }">确认后的变化</p>
    <ResultList :rows="rows" />
    <SheetActions :danger="selected === 'remove'" :icon="selected === 'remove' ? 'remove-registration' : 'end-round'"
      @cancel="scope.close()" @confirm="confirm" />
  </AppSheet>
</template>
