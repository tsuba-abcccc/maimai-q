<script setup>
// 记录这名玩家未到场 / 记录这组玩家未到场 on one page, as the terminal's (ManagementNoShowChoices,
// 2026-12-22): the red top area with the lead; the three ways as the radio list; what will happen
// once one is chosen; 取消 beside 确认 (red with the icon for removal; grey until a way is chosen).
// Sends the choice itself.
import DotText from '../../../queue/DotText.vue'
import { computed, ref } from 'vue'
import ChoiceList from '../../components/ChoiceList.vue'
import MenuTop from '../../components/MenuTop.vue'
import ResultList from '../../components/ResultList.vue'
import SheetActions from '../../components/SheetActions.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { NO_SHOW_DEFER, NO_SHOW_DEFER_GROUP, NO_SHOW_MOVE_TO_TAIL, NO_SHOW_REMOVE, deferOneRoundUsed } from '../queueFlows.js'
import {
  DEFER_ONE_ROUND_USED_REASON,
  NO_SHOW_CLEARS_NOTE,
  ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE,
  ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY,
  PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE,
  noShowMoveToTailFits,
  noShowRemoveFits
} from '../queueTexts.js'
import { positionName as namePosition, positionNameOf } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true },
  playing: { type: Boolean, default: false },
  bannerSubject: { type: String, required: true }
})
const emit = defineEmits(['cancel'])

const group = computed(() => props.registrations.length > 1)
const removalOnly = computed(() => props.registrations.some((registration) => registration.onlineRegistrationNotPlayed))
const label = computed(() => positionNameOf(props.machine, null))
const deferKey = computed(() => (group.value ? NO_SHOW_DEFER_GROUP : NO_SHOW_DEFER))
const selected = ref(removalOnly.value ? NO_SHOW_REMOVE : null)
const refused = ref(false)

const lead = computed(() => {
  const registrations = props.registrations
  if (group.value) {
    const fixedPair = registrations.length === 2 && registrations.every((registration) => registration.fixedPair)
    const subject = registrations.map((registration) => `“${registration.displayId}”`).join('和')
    let text = fixedPair ? `${subject}是固定组合，轮到时都不在现场。` : `${subject}轮到时都不在现场。`
    text += '两份登记会一起处理。'
    if (removalOnly.value) {
      text += `组内有已完成签到、尚未游玩的线上登记。${ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY}`
      text += fixedPair ? '需要保留另一份登记时，请先解除固定组合，再分别对两份登记记录未到场。' : '需要保留另一份登记时，请分别对两份登记记录未到场。'
    } else {
      text += '请选择处理方式。'
    }
    return text
  }
  const registration = registrations[0]
  return `“${registration.displayId}”轮到时不在现场，这是第 ${registration.noShowCount + 1} 次未到场。` +
    (removalOnly.value ? ONLINE_REGISTRATION_NO_SHOW_REMOVAL_ONLY : '请选择处理方式。')
})

const choices = computed(() => {
  const players = group.value ? '这组玩家' : '玩家'
  const whole = group.value ? '整组' : ''
  const repeated = props.registrations.some((registration) => registration.noShowCount > 0)
  // Settling a no-show by deferring defers the whole fixed pair, as the engine checks it.
  let deferReason = ''
  if (removalOnly.value) deferReason = ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE
  else if (deferOneRoundUsed(props.registrations, props.scope.allRegistrations)) {
    deferReason = group.value ? '组内有登记已暂缓过一次，游玩一轮之后才能再次暂缓。' : DEFER_ONE_ROUND_USED_REASON
  } else if (!props.scope.overview.terminalPolicy.allowDeferOneRound) deferReason = '系统规则不允许暂缓一次。'
  return [
    {
      key: deferKey.value, title: `${whole}暂缓一次`, description: deferReason || `${players}暂时不在现场，预计很快回来。`,
      enabled: !deferReason, reason: deferReason
    },
    {
      key: NO_SHOW_MOVE_TO_TAIL, title: `${whole}移至队尾`,
      description: removalOnly.value ? ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE : noShowMoveToTailFits(players, repeated),
      enabled: !removalOnly.value, reason: ONLINE_REGISTRATION_NO_SHOW_CHOICE_UNAVAILABLE
    },
    { key: NO_SHOW_REMOVE, title: group.value ? '移除整组登记' : '移除登记', description: noShowRemoveFits(players, repeated || removalOnly.value) }
  ]
})

const result = computed(() => {
  const choice = selected.value
  if (!choice) return null
  const registrations = props.registrations
  let rows
  if (choice === NO_SHOW_REMOVE) {
    rows = [{
      icon: 'remove-registration', iconColor: 'var(--red)', name: registrations.map((item) => item.displayId).join('、'),
      outcomes: [{ text: '从队列中移除', color: 'var(--red)' }]
    }]
  } else {
    const firstWaiting = props.machine.waitingPositions[0]
    const front = firstWaiting ? namePosition(props.scope.overview, props.machine, firstWaiting.index) : '队首'
    let moved
    if (choice === deferKey.value && props.playing) moved = `暂缓一次，离开${label.value}，回到${front}`
    else if (choice === deferKey.value) moved = '暂缓一次，等待顺序不变'
    else if (props.playing) moved = `离开${label.value}，移至队尾`
    else moved = '移至队尾'
    const byCount = new Map()
    for (const registration of registrations) {
      byCount.set(registration.noShowCount, [...(byCount.get(registration.noShowCount) || []), registration])
    }
    rows = [...byCount.entries()].map(([count, same]) => ({
      name: same.map((item) => item.displayId).join('、'),
      outcomes: [{ text: moved, color: 'var(--absence)' }, { text: `未到场次数变为 ${count + 1} 次`, color: 'var(--red)' }]
    }))
  }
  // Whoever else is in the playing position plays on; left empty, it stays so until someone starts
  // the next round.
  if (props.playing) {
    const absent = new Set(registrations.map((item) => item.registrationId))
    const stillPlaying = props.machine.playing.filter((item) => !absent.has(item.registrationId))
    if (stillPlaying.length) rows.push(...stillPlaying.map((item) => ({ name: item.displayId, outcomes: [{ text: '继续本轮游玩' }] })))
    else rows.push({ icon: 'enter-playing', place: `${label.value} 会空出，需要手动开始下一轮。` })
  }
  let note
  if (choice === deferKey.value) note = `跳过一次后自动解除，游玩一轮之前不能再次暂缓。${NO_SHOW_CLEARS_NOTE}`
  else if (choice === NO_SHOW_MOVE_TO_TAIL) note = NO_SHOW_CLEARS_NOTE
  else note = '玩家如需继续游玩，须重新加入排队。'
  return { rows, note }
})

function select(choice) {
  selected.value = choice.key
  refused.value = false
}
function confirm() {
  props.scope.send(
    {
      action: 'MARK_NO_SHOW',
      machine: props.machine,
      registrationIds: props.registrations.map((registration) => registration.registrationId),
      noShowResolution: selected.value,
      startNextWhenPlayingBecomesEmpty: !props.playing,
      reason: '管理端处理未到场'
    },
    '记录未到场',
    props.bannerSubject
  )
}
</script>

<template>
  <MenuTop tone="noshow">
    <SheetTitle :title="group ? '记录这组玩家未到场' : '记录这名玩家未到场'" icon="no-show" />
    <SheetText :text="lead" />
    <SheetText v-if="registrations.some((registration) => registration.alsoQueuesAtPairedMachine)" :text="PAIRED_MACHINE_ARRIVAL_NO_SHOW_GENERAL_NOTICE" />
  </MenuTop>
  <p class="m-dialog-heading">处理方式</p>
  <ChoiceList :choices="choices" :selected="selected" @select="select"
    @disabled="(choice) => scope.explain(choice.title, choice.reason, 'no-show')" />
  <template v-if="result">
    <p class="m-dialog-heading">确认后的变化</p>
    <ResultList :rows="result.rows" />
    <p class="m-dialog-note"><DotText :text="result.note" /></p>
  </template>
  <p v-if="refused && !selected" class="m-dialog-note is-warn" style="margin-top: 12px">请先选择处理方式。</p>
  <SheetActions :danger="selected === NO_SHOW_REMOVE" :icon="selected === NO_SHOW_REMOVE ? 'remove-registration' : null"
    :enabled="Boolean(selected)" @cancel="emit('cancel')" @confirm="confirm" @disabled="refused = true" />
</template>
