<script setup>
// 玩家操作现场队列 in the menus of a position, of another player's registration and of 我的排队, laid
// out as the terminal's menus (2026-12-22): the information is the slot; under it the gate (在现场扫码后可以操作 with 扫码, or why nothing can be done now) beside what it holds
// back, and the grey folding band. [actions] is positionActions() or registrationActions() of
// playerQueueActions.js; without it only the information is shown.
//
// Under 在现场扫码后可以操作 every grey button still answers a tap (`gated`), and the page asks for
// the scan (1.4.1 spec 二.4); other grey buttons say why in their sentence. [notice] is the result
// of that scan ({ ok, title, text }, spec 二.5), shown where the gate was.
import { computed } from 'vue'
import OperationBand from './OperationBand.vue'
import OperationIcon from './OperationIcon.vue'
import { operationBandItems } from './operationDialogs.js'

const props = defineProps({
  actions: { type: Object, default: null },
  /** position, registration (another player's) or own (我的排队). */
  kind: { type: String, default: 'position' },
  machine: { type: Object, required: true },
  registrations: { type: Array, required: true },
  notice: { type: Object, default: null }
})
const emit = defineEmits(['scan', 'gated', 'end-round', 'remove', 'correction', 'no-show'])

const scanGated = computed(() => props.actions?.gate?.kind === 'scan')
const items = computed(() => operationBandItems(props))
const gateShown = computed(() => Boolean(props.actions?.gate) && items.value.length > 0)
</script>

<template>
  <slot />
  <div v-if="notice" class="pq-gate" role="status">
    <div class="pq-gate-text"><b v-if="notice.ok">{{ notice.title }}</b><span>{{ notice.text }}</span></div>
  </div>
  <template v-else-if="gateShown">
    <div v-if="scanGated" class="pq-gate">
      <div class="pq-gate-text"><b>{{ actions.gate.title }}</b><span>{{ actions.gate.text }}</span></div>
      <button class="pq-gate-btn" type="button" @click="emit('scan')"><OperationIcon name="scan" :size="16" />扫码</button>
    </div>
    <p v-else class="q-note-line pq-gate-reason" role="status">{{ actions.gate.text }}</p>
  </template>
  <OperationBand :items="items" :scan-gated="scanGated" @gated="emit('gated')" @action="(event) => emit(event)" />
</template>

<style scoped>
.pq-gate { display: flex; align-items: center; gap: 12px; margin: 16px 0 0; padding: 10px 12px 10px 16px; border-radius: 14px; background: var(--q-card); box-shadow: inset 0 0 0 1px var(--q-sep); }
.pq-gate-text { flex: 1; min-width: 0; }
.pq-gate b { display: block; font-size: var(--fs-control); font-weight: 600; line-height: 20px; color: var(--q-text); }
.pq-gate span { display: block; font-size: var(--fs-caption); line-height: 17px; color: var(--q-muted); }
.pq-gate-btn { flex: none; display: flex; align-items: center; gap: 4px; height: 36px; padding: 0 12px; border-radius: 10px; background: var(--q-blue-fill); color: #fff; font-size: var(--fs-body); font-weight: 600; }
.pq-gate-reason { text-align: center; }
</style>
