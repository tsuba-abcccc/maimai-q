<script setup>
// 与朋友共同游玩 as the terminal's first page (FriendPairFlowDialog, METHOD): the two ways as rows
// that open them, a grey one saying why; the note under them; 取消. Emits `step` with
// 'friendExisting' or 'friendCreate', and `back`.
import { computed } from 'vue'
import ChoiceList from '../../components/ChoiceList.vue'
import SheetText from '../../components/SheetText.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import { friendCandidates } from '../positionSheet.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registration: { type: Object, required: true }
})
const emit = defineEmits(['step', 'back'])

const candidates = computed(() => friendCandidates(props.machine, props.registration))
const createReason = computed(() => {
  if (!props.scope.overview.registrationOpen) return '当前不接收新的排队登记。'
  if (props.machine.registrationCount >= 20) return '当前机台已有 20 份登记，不能继续加入排队。'
  return ''
})
const selectReason = computed(() => (candidates.value.length ? '' : '当前没有可用于组成固定组合的其他等待登记。'))
const ways = computed(() => [
  {
    key: 'friendExisting',
    title: '选择朋友的登记',
    description: selectReason.value || '朋友已在当前机台排队时选择。',
    enabled: !selectReason.value,
    reason: selectReason.value,
    opensMore: true
  },
  {
    key: 'friendCreate',
    title: '为朋友加入排队',
    description: createReason.value || '朋友还没有在当前机台排队时选择。',
    enabled: !createReason.value,
    reason: createReason.value,
    opensMore: true
  }
])
</script>

<template>
  <SheetTitle title="与朋友共同游玩" icon="form-pair" />
  <SheetText :text="`组成固定组合后，“${registration.displayId}”和朋友会在同一轮游玩。`" />
  <div class="m-sheet-line"></div>
  <ChoiceList class="q-ways" :choices="ways" @select="(way) => emit('step', way.key)"
    @disabled="(way) => scope.explain(way.title, way.reason, null)" />
  <p class="m-dialog-note" style="margin-top: 8.6px">组成固定组合时，两份登记中较靠前的一份会后移，其他玩家不会因此延后。</p>
  <SheetTextButton text="取消" @click="emit('back')" />
</template>

<style scoped>
/* Rows that open a page: no ring, as the terminal's DialogNavItem. */
.q-ways :deep(.m-radio) { display: none; }
.q-ways :deep(.m-choice-item-title) { font-weight: 600; }
</style>
