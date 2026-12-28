<script setup>
// 延后游玩 on one page, as the terminal's (ManagementPostponeChoices, 2026-12-22): the three ways as
// the radio list, nothing chosen at first; what will happen once one is chosen; 取消 beside 确认
// with the icon (grey until a way is chosen). Sends the choice itself.
import DotText from '../../../queue/DotText.vue'
import { computed, ref } from 'vue'
import ChoiceList from '../../components/ChoiceList.vue'
import ResultList from '../../components/ResultList.vue'
import SheetActions from '../../components/SheetActions.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { deferOneRoundUsed } from '../queueFlows.js'
import { fixedPartner } from '../queueSheets.js'
import { DEFER_ONE_ROUND_USED_REASON } from '../queueTexts.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registration: { type: Object, required: true },
  bannerSubject: { type: String, required: true }
})
const emit = defineEmits(['back'])

const policy = computed(() => props.scope.overview.terminalPolicy)
const partner = computed(() => fixedPartner(props.registration, props.scope.allRegistrations))
const deferReason = computed(() => {
  if (!policy.value.allowDeferOneRound) return '系统规则不允许暂缓一次。'
  // As the engine: a fixed pair defers together, so either one's earlier deferral counts.
  if (deferOneRoundUsed([props.registration], props.scope.allRegistrations)) return DEFER_ONE_ROUND_USED_REASON
  return ''
})
const leaveReason = computed(() => (policy.value.allowTemporaryLeave ? '' : '系统规则不允许暂时离开。'))
const choice = ref(null)
const refused = ref(false)

const lead = computed(() => (partner.value
  ? `“${props.registration.displayId}”和“${partner.value.displayId}”是固定组合，两份登记会一起处理。`
  : '') + '暂不能游玩时，请选择延后方式。')
const choices = computed(() => [
  {
    key: 'DEFER_ONE_ROUND', title: '暂缓一次', description: deferReason.value || '仍在现场，只是这一次轮到时还没有准备好。',
    enabled: !deferReason.value, reason: deferReason.value
  },
  { key: 'SKIP_ONE_TURN', title: '轮空一次', description: '需要延后游玩，预计能在再次轮到前返回。' },
  {
    key: 'TEMPORARILY_LEAVE', title: '暂时离开', description: leaveReason.value || '需要离开现场一段时间。',
    enabled: !leaveReason.value, reason: leaveReason.value
  }
])

const skipped = computed(() => props.registration.temporaryAwaySkippedTurns)
const result = computed(() => {
  const selected = choice.value
  if (!selected) return null
  const count = skipped.value
  let outcomes
  if (selected === 'DEFER_ONE_ROUND') outcomes = ['跳过这一次进入游玩位置的机会，等待顺序不变', '跳过一次后自动解除']
  // Few skip three times in a row, so the limit is only stressed once it is near.
  else if (selected === 'SKIP_ONE_TURN') {
    if (count >= 3) outcomes = ['下一次轮到时自动移除，不会移至队尾', '轮到之前可以取消']
    else if (count === 2) outcomes = ['轮到时移至队尾，计第 3 次轮空', '移至队尾后自动解除；轮到之前可以取消']
    else outcomes = ['轮到时移至队尾，计一次轮空', '移至队尾后自动解除；轮到之前可以取消']
  } else outcomes = [count >= 3 ? '下一次轮到时仍未取消，自动移除' : '每次轮到时移至队尾，计一次轮空', '离开期间不参与游玩组合']
  const removedAtLimit = count >= 3 && selected !== 'DEFER_ONE_ROUND'
  const rows = [{
    icon: 'postpone',
    iconColor: 'var(--absence)',
    name: [props.registration.displayId, partner.value?.displayId].filter(Boolean).join('、'),
    outcomes: [
      ...(count > 0 && selected !== 'DEFER_ONE_ROUND' ? [{ text: `已轮空 ${count} 次`, color: 'var(--absence)' }] : []),
      ...outcomes.map((text, index) => ({ text, color: index === 0 && removedAtLimit ? 'var(--red)' : 'var(--text2)' }))
    ]
  }]
  let note = null
  if (selected === 'SKIP_ONE_TURN') {
    note = (count === 2 ? '此后再轮到时，如果仍设置了轮空一次或暂时离开，登记会自动移除。' : '') +
      '轮空一次和暂时离开期间的轮空次数合并计算，游玩一轮后清零。'
  } else if (selected === 'TEMPORARILY_LEAVE') {
    note = '返回后，请手动取消暂时离开。' + (count < 3 ? '累计轮空 3 次后，再次轮到时仍未取消，登记会自动移除。' : '') +
      '轮空一次和暂时离开期间的轮空次数合并计算，游玩一轮后清零。'
  }
  return { rows, note }
})

function select(item) {
  choice.value = item.key
  refused.value = false
}
function confirm() {
  const [operation, reason] = {
    DEFER_ONE_ROUND: ['暂缓一次', '管理端暂缓一次'],
    SKIP_ONE_TURN: ['轮空一次', '管理端设置轮空一次'],
    TEMPORARILY_LEAVE: ['暂时离开', '管理端设置暂时离开']
  }[choice.value]
  props.scope.send(
    { action: choice.value, machine: props.machine, registrationIds: [props.registration.registrationId], reason },
    operation,
    props.bannerSubject
  )
}
</script>

<template>
  <SheetTitle title="延后游玩" icon="postpone" />
  <SheetText :text="lead" />
  <div class="m-sheet-line"></div>
  <p class="m-dialog-heading is-first">延后方式</p>
  <ChoiceList :choices="choices" :selected="choice" @select="select" @disabled="(item) => scope.explain(item.title, item.reason, 'postpone')" />
  <template v-if="result">
    <p class="m-dialog-heading">确认后的变化</p>
    <ResultList :rows="result.rows" />
    <p v-if="result.note" class="m-dialog-note"><DotText :text="result.note" /></p>
  </template>
  <p v-if="refused && !choice" class="m-dialog-note is-warn" style="margin-top: 12px">请先选择延后方式。</p>
  <SheetActions icon="postpone" :enabled="Boolean(choice)" @cancel="emit('back')" @confirm="confirm" @disabled="refused = true" />
</template>
