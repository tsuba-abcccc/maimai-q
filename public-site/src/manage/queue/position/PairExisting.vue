<script setup>
// 选择朋友的登记, as the terminal's (PairExistingContent): the friend's registration chosen from a
// radio list, what changes, the consent of both, then 取消 and 确认 with the icon. From 组成固定
// 组合 of a position of two the other registration is chosen already ([preselected]).
import DotText from '../../../queue/DotText.vue'
import { computed, ref } from 'vue'
import ChoiceList from '../../components/ChoiceList.vue'
import SheetActions from '../../components/SheetActions.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import TickRow from '../../components/TickRow.vue'
import { joinDetail } from '../../store.js'
import { friendCandidates } from '../positionSheet.js'
import { positionName as namePosition, preferenceLabel } from '../queueTab.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  single: { type: Object, required: true },
  preselected: { type: String, default: null }
})
const emit = defineEmits(['back'])

const friendId = ref(props.preselected)
const consent = ref(false)
const candidates = computed(() => friendCandidates(props.machine, props.single))
const friend = computed(() => candidates.value.find((item) => item.registrationId === friendId.value) || null)

function positionOf(registration) {
  return props.machine.waitingPositions
    .find((position) => position.registrations.some((item) => item.registrationId === registration.registrationId))?.index ?? null
}
const choices = computed(() => candidates.value.map((candidate) => ({
  key: candidate.registrationId,
  title: candidate.displayId,
  description: joinDetail(namePosition(props.scope.overview, props.machine, positionOf(candidate)), preferenceLabel(candidate.preference))
})))
const change = computed(() => (friend.value && positionOf(friend.value) === positionOf(props.single)
  ? '两份登记的游玩轮次不变。其他允许他人加入的登记可能重新组合，游玩轮次不会推迟。'
  : '组成固定组合时，两份登记中较靠前的一份会后移，其他玩家不会因此延后。'))

function select(choice) {
  friendId.value = choice.key
  consent.value = false
}
function confirm() {
  const chosen = friend.value
  props.scope.send(
    {
      action: 'CREATE_FIXED_PAIR',
      machine: props.machine,
      registrationIds: [props.single.registrationId, chosen.registrationId],
      reason: '管理端组成固定组合'
    },
    '组成固定组合',
    joinDetail(`${props.single.displayId}、${chosen.displayId}`, props.machine.name)
  )
}
function refused() {
  props.scope.explain('确认', friend.value ? '请先确认双方都同意组成固定组合。' : '请先选择朋友的登记。', 'form-pair')
}
</script>

<template>
  <SheetTitle title="选择朋友的登记" icon="form-pair" />
  <SheetText :text="`选择朋友在 ${machine.name} 的登记，与“${single.displayId}”组成固定组合。`" />
  <div class="m-sheet-line"></div>
  <p class="m-dialog-heading is-first">朋友的登记</p>
  <ChoiceList :choices="choices" :selected="friendId" @select="select" />
  <template v-if="friend">
    <p class="m-dialog-heading">确认后的变化</p>
    <p class="m-dialog-note" style="margin-top: 0"><DotText :text="change" /></p>
    <p class="m-dialog-heading">双方同意</p>
    <div class="m-consent">
      <TickRow :checked="consent" title="双方已经明确同意组成固定组合。" @toggle="consent = !consent" />
    </div>
  </template>
  <SheetActions icon="form-pair" cancel-text="返回" :enabled="Boolean(friend && consent)" @cancel="emit('back')"
    @confirm="confirm" @disabled="refused" />
</template>
