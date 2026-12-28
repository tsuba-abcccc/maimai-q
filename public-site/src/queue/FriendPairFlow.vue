<script setup>
import TickMark from './TickMark.vue'
import { computed, ref } from 'vue'
import DotText from './DotText.vue'
import OperationIcon from './OperationIcon.vue'
import OperationResultList from './OperationResultList.vue'
import SoloPassTickBox from './SoloPassTickBox.vue'
import { CHANGES_TITLE, friendPairDialog } from './operationDialogs.js'
import { FRIEND_PAIR_NO_CANDIDATE_REASON, FRIEND_PAIR_TEXT } from './queueActionAvailability.js'

// 与朋友共同游玩 with a registration that already waits at the same machine, on one page as the
// terminal's 选择现有登记 (2026-12-22): the friends' registrations as a radio list, each with its
// place and preference or why it cannot be chosen; for the chosen one the pair's passing tick box,
// what changes and that both have agreed; then 取消 and 确认. No consent of the friend is collected
// online: 确认 stays grey until the box is ticked, as on the terminal.
const props = defineProps({
  // The player's own registration as the account API reports it.
  registration: { type: Object, required: true },
  // The machine's own waiting positions, for what changes.
  positions: { type: Array, default: () => [] },
  // The rows of the friends' registrations (friendPairCandidateRows).
  rows: { type: Array, required: true },
  disabled: { type: Boolean, default: false },
  // What the host has to say about the request, in the place of the page's own reasons.
  error: { type: String, default: '' },
  // Whether the pair's passing tick box is offered: the terminal lets a fixed pair allow passing.
  passingOffered: { type: Boolean, default: false },
  // For the tick box's first explanation (SoloPassTickBox.vue).
  passingExplanationShown: { type: Boolean, default: false },
  passingExplanationKey: { type: String, default: '' }
})
// `confirm` carries { partnerRegistrationId, allowsPassing }; allowsPassing is null where the
// tick box was not offered.
const emit = defineEmits(['back', 'confirm'])

const selectedId = ref('')
const consent = ref(false)
const pairPassing = ref(false)
const reason = ref('')

// The chosen row as the page shows it now; one that has gone or cannot be chosen any more since
// is no longer chosen, and the page says so.
const chosenRow = computed(() => props.rows.find((row) => row.id === selectedId.value) || null)
const friend = computed(() => (chosenRow.value && !chosenRow.value.reason ? chosenRow.value : null))
const selectionChanged = computed(() => Boolean(selectedId.value) && !friend.value)
const outcome = computed(() => (friend.value
  ? friendPairDialog({
      registration: props.registration,
      positions: props.positions,
      friendId: friend.value.id,
      friendName: friend.value.name
    })
  : null))

function choose(row) {
  if (props.disabled) return
  if (row.reason) {
    reason.value = row.reason
    return
  }
  reason.value = ''
  if (row.id === selectedId.value) return
  selectedId.value = row.id
  consent.value = false
  pairPassing.value = false
}

function confirm() {
  if (props.disabled) return
  if (!friend.value) reason.value = selectionChanged.value ? '' : '请先选择朋友的登记。'
  else if (!consent.value) reason.value = '请先确认双方都同意组成固定组合。'
  else {
    reason.value = ''
    emit('confirm', {
      partnerRegistrationId: friend.value.id,
      allowsPassing: props.passingOffered ? pairPassing.value : null
    })
  }
}
</script>

<template>
  <div class="friend-pair-flow">
    <h1 class="q-page-title"><span class="q-title-icon"><OperationIcon name="form-pair" :size="22" /></span>{{ FRIEND_PAIR_TEXT.selectTitle }}</h1>
    <p class="q-intro"><DotText :text="`选择朋友在 ${registration.machine_name} 的登记，与“${registration.display_id}”组成固定组合。`" /></p>
    <span class="q-label">朋友的登记</span>
    <div v-if="rows.length" class="q-list" role="radiogroup" aria-label="朋友的登记">
      <button v-for="row in rows" :key="row.id" type="button" class="q-li q-choice" role="radio"
        :class="{ 'is-on': friend?.id === row.id, 'is-off': row.reason }"
        :aria-checked="friend?.id === row.id ? 'true' : 'false'" :aria-disabled="row.reason ? 'true' : 'false'"
        :disabled="disabled" @click="choose(row)">
        <span class="q-radio" :class="{ 'is-on': friend?.id === row.id }"></span>
        <span class="q-li-main"><b>{{ row.name }}</b><span><DotText :text="row.reason || row.description.replace(/。$/, '')" /></span></span>
      </button>
    </div>
    <p v-else class="q-note-line">{{ FRIEND_PAIR_NO_CANDIDATE_REASON }}</p>
    <template v-if="friend">
      <SoloPassTickBox v-if="passingOffered" v-model="pairPassing" fixed-pair short :disabled="disabled"
        :explanation-shown="passingExplanationShown" :explanation-key="passingExplanationKey" />
      <span class="q-label">{{ CHANGES_TITLE }}</span>
      <OperationResultList v-if="outcome.rows.length" :rows="outcome.rows" />
      <p class="q-note-line" :class="{ 'is-first': !outcome.rows.length }">{{ outcome.note }}</p>
      <span class="q-label">双方同意</span>
      <div class="q-consent" style="margin-top: 0">
        <button type="button" class="q-tick" role="checkbox" :aria-checked="consent ? 'true' : 'false'" :disabled="disabled"
          @click="consent = !consent; reason = ''">
          <span class="q-box" :class="{ 'is-on': consent }"><TickMark v-if="consent" :size="15" :stroke-width="3" aria-hidden="true" /></span>
          <span class="q-tick-text"><b>{{ FRIEND_PAIR_TEXT.consent }}</b></span>
        </button>
      </div>
    </template>
    <p v-if="reason || error || selectionChanged" class="q-hint is-warn" role="alert">{{ reason || error || '等待顺序或登记状态已发生变化，请重新选择朋友的登记。' }}</p>
    <div class="q-confirm-row">
      <button type="button" class="q-secondary" @click="emit('back')">取消</button>
      <button type="button" class="q-primary" :class="{ 'is-off': !friend || !consent }"
        :aria-disabled="friend && consent ? 'false' : 'true'" :disabled="disabled" @click="confirm">
        <OperationIcon name="form-pair" :size="18" />确认
      </button>
    </div>
  </div>
</template>
