<script setup>
// 更改游玩偏好 (ManagementPreferenceContent), as the terminal's: the two play preferences as radio
// rows applied on tap, 单人游玩's tick box inside its row, the tick box for the two machines, then
// 与朋友共同游玩 under 其他方式. A tap sends at once: a new preference or the box for the two
// machines closes the sheet with the banner; the passing box stays and shows its new state once
// the terminal has it, as in the position menu. A member of a fixed pair is asked first, as on the
// terminal: the choice releases the pair.
import { computed, ref } from 'vue'
import QueueChoiceRow from '../../components/QueueChoiceRow.vue'
import RadioRow from '../../components/RadioRow.vue'
import RowGroup from '../../components/RowGroup.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import TickRow from '../../components/TickRow.vue'
import { QUEUE_WAITING_REASON, chainSuccess, fixedPairRetention, registrationShows, sendAllowsPassing, sendChain, shownTick, terminalStep } from '../queueFlows.js'
import {
  PAIRED_MACHINE_ARRANGEMENT_DETAILS_TITLE,
  PAIRED_MACHINE_ARRANGEMENT_FIXED_PAIR_REASON,
  PAIRED_MACHINE_ARRANGEMENT_HINT,
  PAIRED_MACHINE_ARRANGEMENT_STARTS_LATER_HINT,
  pairedMachineArrangementDetails,
  pairedMachineArrangementLabel
} from '../queueTexts.js'
import { preferenceLabel } from '../queueTab.js'
import { positionRules } from '../positionSheet.js'
import PassingTick from './PassingTick.vue'
import ReleasePair from './ReleasePair.vue'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registration: { type: Object, required: true },
  bannerSubject: { type: String, required: true }
})
const emit = defineEmits(['back'])

const pairedName = computed(() => props.scope.pairedMachineName(props.machine))
const playing = computed(() => props.registration.position === 'PLAYING')
const capabilities = computed(() => props.scope.overview.capabilities)
const partner = computed(() => {
  const registration = props.registration
  if (!registration.fixedPair) return null
  return [...props.machine.playing, ...props.machine.waiting].find((item) => item.registrationId !== registration.registrationId &&
    item.fixedPairId !== null && item.fixedPairId === registration.fixedPairId) || null
})
const isPair = computed(() => partner.value !== null)
const members = computed(() => (partner.value ? [props.registration, partner.value] : [props.registration]))
const ids = computed(() => members.value.map((item) => item.registrationId))
const solo = computed(() => !isPair.value && props.registration.preference === 'SOLO')
const open = computed(() => !isPair.value && props.registration.preference === 'OPEN_TO_JOIN')
// Nothing else is taken while an operation on the registration is with the terminal.
const waitingReason = computed(() => (props.scope.state.pending.some((operation) => operation.keys.some((key) => ids.value.includes(key)))
  ? QUEUE_WAITING_REASON
  : ''))
// Offered where the terminal carries out SET_ALLOWS_PASSING, on a machine for two: 单人游玩's own
// box, or the fixed pair's.
const passingOffered = computed(() => props.machine.capacity === 2 &&
  (isPair.value ? capabilities.value.fixedPairPassingEdit : solo.value && capabilities.value.allowsPassingEdit))
const passingChecked = computed(() => shownTick(ids.value[0], members.value.every((item) => item.allowsPassing)))
function togglePassing() {
  if (waitingReason.value) return
  sendAllowsPassing(props.machine.id, members.value, !passingChecked.value, props.bannerSubject)
}

const lead = computed(() => {
  const profile = props.registration.profileId !== null
  // In the playing position nothing changes this round, which can surprise the player.
  if (playing.value) return profile ? '新的选择只用于本次排队，本轮游玩结束后生效。' : '新的选择在本轮游玩结束后生效。'
  return profile
    ? '新的选择只用于本次排队。'
    : ''
})

function send(step) {
  if (!props.scope.claimSend()) return
  const keys = [...new Set([...ids.value, props.machine.id])]
  props.scope.close()
  sendChain('更改游玩偏好', props.bannerSubject, keys, [step], { success: chainSuccess([step]) })
}
function choose(preference) {
  if (waitingReason.value || (!isPair.value && props.registration.preference === preference)) return
  const id = props.registration.registrationId
  send(terminalStep(
    { action: 'CHANGE_PREFERENCE', machine: props.machine, registrationIds: [id], preference, reason: '管理端更改本次游玩偏好' },
    `本次游玩偏好改为“${preferenceLabel(preference)}”`,
    (_before, now) => registrationShows(now, id, (item) => item.preference === preference && !item.fixedPair)
  ))
}

// The preference a member of a fixed pair chose, asked about before the pair is released.
const releasing = ref(null)
function tap(preference) {
  if (waitingReason.value) return
  if (isPair.value) releasing.value = preference
  else choose(preference)
}

const paired = computed(() => props.registration.alsoQueuesAtPairedMachine)
const pairedReason = computed(() => {
  if (!paired.value) {
    if (isPair.value) return PAIRED_MACHINE_ARRANGEMENT_FIXED_PAIR_REASON
    if (props.registration.profileId === null) return '临时登记关联玩家资料后，才能选择这一项。'
  }
  return waitingReason.value
})
const pairedDescription = computed(() => pairedReason.value ||
  (!paired.value && !playing.value ? PAIRED_MACHINE_ARRANGEMENT_STARTS_LATER_HINT : PAIRED_MACHINE_ARRANGEMENT_HINT))
function togglePaired() {
  const id = props.registration.registrationId
  const wants = !paired.value
  // A machine name is set off by spaces (the player app's preferenceChangeText).
  const machines = `当前机台和 ${pairedName.value} `
  send(terminalStep(
    {
      action: 'SET_PAIRED_MACHINE_QUEUEING',
      machine: props.machine,
      registrationIds: [id],
      alsoQueuesAtPairedMachine: wants,
      reason: wants ? '管理端允许系统在两台机台之间安排' : '管理端取消系统在两台机台之间安排'
    },
    wants ? `允许系统在${machines}之间安排登记` : `不再允许系统在${machines}之间安排登记`,
    (_before, now) => registrationShows(now, id, (item) => item.alsoQueuesAtPairedMachine === wants)
  ))
}
function explainPaired() {
  props.scope.explain(PAIRED_MACHINE_ARRANGEMENT_DETAILS_TITLE, pairedMachineArrangementDetails(pairedName.value).join('\n\n'), null)
}

// The pair is looked at, or formed, in its position's menu. A registration in the round or a
// postponed one cannot form one (the terminal's reasons), nor one the position's menu refuses.
const position = computed(() => props.machine.waitingPositions.find((item) =>
  item.registrations.some((registration) => registration.registrationId === props.registration.registrationId)) || null)
const friendReason = computed(() => {
  const registration = props.registration
  if (isPair.value) return ''
  if (playing.value) return '这份登记处于游玩位置。请在本轮结束、这份登记回到等待顺序后，再组成固定组合。'
  const ending = '与朋友共同游玩'
  if (registration.temporarilyAway) return `这份登记处于暂时离开状态，取消后才能${ending}。`
  if (registration.skipsOneTurn) return `这份登记将轮空一次，取消后才能${ending}。`
  if (registration.deferredOnce) return `这份登记将暂缓一次，取消后才能${ending}。`
  if (position.value?.registrations.length !== 1) return ''
  return positionRules(props.scope, props.machine, position.value.index, position.value.registrations).pairReason || ''
})
function openFriend() {
  if (friendReason.value) {
    props.scope.explain('与朋友共同游玩', friendReason.value, 'form-pair')
    return
  }
  props.scope.go({ kind: 'position', machineId: props.machine.id, index: position.value ? position.value.index : null, friend: !isPair.value })
}
</script>

<template>
  <ReleasePair v-if="releasing && isPair" :registrations="members" :preference="releasing" :playing="playing" :enabled="!waitingReason"
    @cancel="releasing = null" @confirm="choose(releasing)" @disabled="scope.explain('解除固定组合', waitingReason, 'dissolve-pair')" />
  <template v-else>
    <SheetTitle title="更改游玩偏好" icon="change-preference" />
    <SheetText v-if="lead" :text="lead" />
    <SheetText v-if="isPair" :text="`改为单人游玩或允许他人加入时，双方的固定组合会同时解除。${fixedPairRetention(registration)}`" />
    <div class="m-sheet-line"></div>
    <template v-if="machine.capacity > 1">
      <p class="m-dialog-heading is-first">本次游玩偏好</p>
      <RowGroup :top="0">
        <RadioRow :selected="solo" title="单人游玩" description="这份登记将独自占用一个等待位置。" :enabled="!waitingReason" @click="tap('SOLO')" />
        <PassingTick v-if="solo && passingOffered" class="m-no-divider" nested :scope="scope" :checked="passingChecked"
          :reason="waitingReason" @toggle="togglePassing" />
        <RadioRow :selected="open" title="允许他人加入" style="--m-divider-inset: 39.56px" :enabled="!waitingReason"
          description="与其他允许他人加入的登记组成共同游玩，通常可以缩短等待时间；每轮最多两人。" @click="tap('OPEN_TO_JOIN')" />
      </RowGroup>
    </template>
    <SheetText v-else text="当前机台仅能容纳一人游玩，这份登记使用“单人游玩”。" />
    <!-- The only group on a machine for one player: no heading there. -->
    <p v-if="pairedName !== null && machine.capacity > 1" class="m-dialog-heading">机台</p>
    <RowGroup v-if="pairedName !== null" :top="machine.capacity > 1 ? 0 : 10.32">
      <TickRow :checked="paired" named :title="pairedMachineArrangementLabel(pairedName)" :description="pairedDescription"
        :enabled="!pairedReason" help @help="explainPaired" @toggle="togglePaired" />
    </RowGroup>
    <template v-if="machine.capacity > 1">
      <p class="m-dialog-heading">其他方式</p>
      <RowGroup :top="0">
        <QueueChoiceRow title="与朋友共同游玩" icon="form-pair" :greyed="!!friendReason" :class="{ 'is-selected': isPair }"
          :description="partner ? `当前与“${partner.displayId}”组成固定组合。` : (friendReason || '与朋友组成固定组合，其他玩家不会因此延后。')"
          @click="openFriend" />
        <PassingTick v-if="isPair && passingOffered" class="m-no-divider" nested fixed-pair :scope="scope" :checked="passingChecked"
          :reason="waitingReason" @toggle="togglePassing" />
      </RowGroup>
    </template>
    <SheetTextButton text="返回" @click="emit('back')" />
  </template>
</template>
