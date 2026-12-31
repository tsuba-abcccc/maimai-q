<script setup>
// 调整等待顺序 (ManagementReorderPage; mockup m_reorder): two ways, chosen at the top. 整个位置:
// every waiting position of the machine as a row with its new and its former name; the three
// lines on the right drag the whole position (pointer events: mouse, pen and touch), so
// registrations of a position and fixed pairs stay together; 确认调整等待顺序 sends
// REPLACE_WAITING_POSITIONS. 单份登记 (1.4.0): every waiting registration as a row, numbered in the
// waiting order; the two of a fixed pair are one row, since the terminal keeps them side by side;
// 确认调整等待顺序 sends REPLACE_REGISTRATION_ORDER and the terminal groups the new order into
// positions again. 还原 puts either back. The way cannot be changed while an adjustment waits.
import DotText from '../../queue/DotText.vue'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import BarButton from '../components/BarButton.vue'
import FullPage from '../components/FullPage.vue'
import Icon from '../components/Icon.vue'
import PageNote from '../components/PageNote.vue'
import TextLink from '../components/TextLink.vue'
import { back, canOperate, isPending, queueAction, state } from '../store.js'
import { reorderReason } from '../operationAccess.js'
import { positionNameOf, preferenceLabel } from './queueTab.js'

const props = defineProps({ page: { type: Object, required: true } })

/** The terminal's notice for a screen that cannot tell in advance which registrations will be moved. */
const PAIRED_MACHINE_PLACE_GIVEN_UP_GENERAL_NOTICE = '已允许系统在两台机台之间安排的登记被移动后，游玩一轮之前不会被安排到另一机台。'

const overview = computed(() => state.overview)
const machine = computed(() => overview.value?.machines.find((item) => item.id === props.page.machineId) || null)
const positions = computed(() => (machine.value ? machine.value.waitingPositions.filter((position) => position.registrations.length) : []))
const units = computed(() => reorderUnits(positions.value))
// 单份登记 first: registrations have their own order, positions are made from it (maintainer
// 2026-12-22: “登记有固有顺序，位置是登记顺序基础上按实际状态和游玩偏好的一个组合”).
const solePair = computed(() => positions.value.length === 1 && positions.value[0].registrations.length === 2 && positions.value[0].registrations.every(r => r.fixedPair))
const mode = ref('REGISTRATIONS')
const items = computed(() => (mode.value === 'POSITIONS' ? positions.value : units.value))
// Starts again when the terminal's order changes underneath, or the way changes.
const signature = computed(() => mode.value + JSON.stringify(positions.value.map((position) => position.registrations.map((r) => [r.registrationId, r.fixedPair, r.fixedPairId]))))

/** The waiting registrations in their order, a fixed pair as one unit (managementReorderUnits). */
function reorderUnits(list) {
  const result = []
  for (const position of list) {
    let previous = null
    for (const registration of position.registrations) {
      const pairId = registration.fixedPair ? registration.fixedPairId : null
      const last = previous && previous.registrations[0]
      if (previous && pairId && previous.registrations.length === 1 && last.fixedPair && last.fixedPairId === pairId) {
        previous.registrations.push(registration)
      } else {
        previous = { registrations: [registration], formerPosition: position.index }
        result.push(previous)
      }
    }
  }
  if (result.length === 1 && result[0].registrations.length === 2) {
    return result[0].registrations.map(r => ({ registrations: [r], formerPosition: result[0].formerPosition }))
  }
  return result
}

/** The numbers in the waiting order the unit at [slot] takes: “3”, or “3、4” for a pair. */
function unitLabel(slot, sequence = order.value) {
  let first = 1
  for (let index = 0; index < slot; index++) first += units.value[sequence[index]].registrations.length
  const size = units.value[sequence[slot]].registrations.length
  return Array.from({ length: size }, (_, index) => first + index).join('、')
}
/** Its order as it was: the unit's place in the order before any move. */
function formerUnitLabel(original) {
  return unitLabel(original, units.value.map((_, index) => index))
}
/** The small line of a row, as a tile on the home says it: 固定组合, or the play preference. */
function rowLine(registrations) {
  if (registrations.length && registrations.every((registration) => registration.fixedPair)) return '固定组合'
  return [...new Set(registrations.map((registration) => (registration.fixedPair ? '固定组合' : preferenceLabel(registration.preference))))].join('、')
}

function selectMode(value) {
  if (value === mode.value || changed.value) return
  mode.value = value
}

const order = ref([])
const dragging = ref(null)
const offset = ref(0)
const slots = {}
let pointerId = null
let lastY = 0

function startOver() {
  stopFollowing()
  order.value = items.value.map((_, index) => index)
  dragging.value = null
  offset.value = 0
}
watch(signature, startOver, { immediate: true, flush: 'sync' })

const changed = computed(() => order.value.some((original, slot) => original !== slot))
const busy = computed(() => Boolean(machine.value) && isPending(machine.value.id))
const reason = computed(() => {
  if (!overview.value) return ''
  if (!overview.value.capabilities.queueReorder) return reorderReason(overview.value.capabilities, units.value.length)
  if (mode.value === 'POSITIONS' && positions.value.length < 2) return '等待位置少于 2 个，不需要调整顺序。'
  if (mode.value === 'REGISTRATIONS' && units.value.length < 2) {
    return '等待中的登记少于 2 份，不需要调整顺序。'
  }
  return ''
})
const pairedNotice = computed(() => positions.value.some((position) =>
  position.registrations.some((registration) => registration.alsoQueuesAtPairedMachine)))

function height(original) {
  return slots[original]?.offsetHeight ?? Number.MAX_SAFE_INTEGER
}

function move(from, to) {
  if (reason.value || busy.value || !canOperate()) return
  const next = [...order.value]
  next.splice(to, 0, next.splice(from, 1)[0])
  order.value = next
}

// The move and the release are followed on the window: the dragged row moves in the page as
// the order changes, which may cost its handle the pointer capture.
function onDown(event, original) {
  if (pointerId !== null || (event.pointerType === 'mouse' && event.button !== 0)) return
  event.preventDefault()
  pointerId = event.pointerId
  lastY = event.clientY
  dragging.value = original
  offset.value = 0
  window.addEventListener('pointermove', onMove)
  window.addEventListener('pointerup', onEnd)
  window.addEventListener('pointercancel', onEnd)
}

function onMove(event) {
  const original = dragging.value
  if (original === null || event.pointerId !== pointerId) return
  event.preventDefault()
  offset.value += event.clientY - lastY
  lastY = event.clientY
  const current = order.value.indexOf(original)
  if (offset.value > 0 && current < order.value.length - 1) {
    const below = height(order.value[current + 1])
    if (offset.value > below / 2) {
      move(current, current + 1)
      offset.value -= below
    }
  } else if (offset.value < 0 && current > 0) {
    const above = height(order.value[current - 1])
    if (-offset.value > above / 2) {
      move(current, current - 1)
      offset.value += above
    }
  }
}

function stopFollowing() {
  window.removeEventListener('pointermove', onMove)
  window.removeEventListener('pointerup', onEnd)
  window.removeEventListener('pointercancel', onEnd)
  pointerId = null
}

function onEnd(event) {
  if (event.pointerId !== pointerId) return
  stopFollowing()
  dragging.value = null
  offset.value = 0
}
onBeforeUnmount(stopFollowing)

/** The arrow keys on a focused handle move its position by one, for a keyboard. */
function onKey(event, original) {
  const current = order.value.indexOf(original)
  if (event.key === 'ArrowUp' && current > 0) move(current, current - 1)
  else if (event.key === 'ArrowDown' && current < order.value.length - 1) move(current, current + 1)
  else return
  event.preventDefault()
}

function restore() {
  startOver()
}

function confirm() {
  if (!changed.value || reason.value || busy.value || !canOperate() || !machine.value) return
  queueAction(
    mode.value === 'POSITIONS'
      ? {
          action: 'REPLACE_WAITING_POSITIONS',
          machine: machine.value,
          desiredWaitingPositions: order.value.map((index) => positions.value[index].registrations.map((registration) => registration.registrationId)),
          reason: '管理端调整等待位置顺序'
        }
      : {
          // The playing registrations stay in front, as the terminal and the server require.
          action: 'REPLACE_REGISTRATION_ORDER',
          machine: machine.value,
          desiredRegistrationOrder: [
            ...machine.value.playing.map((registration) => registration.registrationId),
            ...order.value.flatMap((index) => units.value[index].registrations.map((registration) => registration.registrationId))
          ],
          reason: '管理端调整登记顺序'
        },
    '调整等待顺序',
    machine.value.name
  )
  back()
}
</script>

<template>
  <FullPage v-if="!overview || !machine" title="调整等待顺序">
    <PageNote :text="overview ? '这台机台已不在当前配置中。' : '正在读取'" centred style="margin-top: 40px" />
  </FullPage>
  <FullPage v-else title="调整等待顺序" :subtitle="reason ? machine.name : mode === 'POSITIONS'
    ? `${machine.name}。按住右侧的横线拖动整个位置；位置中的登记和固定组合不会拆开。`
    : solePair
      ? `${machine.name}。拖动右侧的横线可交换两份登记的先后，固定组合不会解除。`
      : `${machine.name}。按住右侧的横线拖动单份登记；固定组合的两份登记一起移动。确认后，现场终端将按新的顺序重新分为等待位置。`">
    <div class="q-ro-seg" role="radiogroup" aria-label="调整方式">
      <button v-for="[value, label] in [['REGISTRATIONS', '单份登记'], ['POSITIONS', '整个位置']]" :key="value" type="button"
        role="radio" :aria-checked="mode === value" :class="{ 'is-on': mode === value }"
        :disabled="mode !== value && changed" @click="selectMode(value)">{{ label }}</button>
    </div>
    <PageNote v-if="changed" text="切换调整方式前，请先确认调整或点按“还原”。" style="margin-top: 8px" />
    <div v-if="pairedNotice" class="q-ro-space"></div>
    <PageNote v-if="pairedNotice" :text="PAIRED_MACHINE_PLACE_GIVEN_UP_GENERAL_NOTICE" style="margin-top: 8px" />
    <div class="q-ro-space"></div>
    <div class="q-ro-list" :class="{ 'is-dragging': dragging !== null }">
      <div v-for="(original, slot) in order" :key="mode + original" :ref="(element) => { if (element) slots[original] = element }"
        class="q-ro-slot" :class="{ 'is-lifted': dragging === original }"
        :style="dragging === original ? { transform: `translateY(${offset}px)` } : null">
        <div class="q-ro-row" :class="{ 'is-lifted': dragging === original }">
          <!-- As the terminal's row (ReorderRegistrationRow): the order or the position, what it was
               under it once moved; the nicknames and their line; no name chips. -->
          <div v-if="mode === 'POSITIONS'" class="q-ro-key">
            <b :class="{ 'is-moved': slot !== original }">{{ positionNameOf(machine, positions[slot].index) }}</b>
            <span v-if="slot !== original">原为{{ positionNameOf(machine, positions[original].index) }}</span>
          </div>
          <div v-else class="q-ro-key">
            <b :class="{ 'is-moved': slot !== original }">顺序 {{ unitLabel(slot) }}</b>
            <span v-if="slot !== original">原为顺序 {{ formerUnitLabel(original) }}</span>
          </div>
          <div class="q-ro-names">
            <b>{{ items[original].registrations.map((registration) => registration.displayId).join('、') }}</b>
            <span><DotText :text="rowLine(items[original].registrations)" /></span>
          </div>
          <button type="button" class="q-ro-handle" :disabled="!!reason || busy || !canOperate()" :aria-label="mode === 'POSITIONS'
            ? `拖动${positionNameOf(machine, positions[slot].index)}`
            : `拖动${items[original].registrations.map((registration) => `“${registration.displayId}”`).join('、')}`"
            @pointerdown="onDown($event, original)" @keydown="onKey($event, original)">
            <Icon name="drag" :size="22" />
          </button>
        </div>
      </div>
    </div>
    <template #bottom>
      <div>
        <p v-if="reason" class="q-ro-reason"><DotText :text="reason" /></p>
        <BarButton text="确认调整等待顺序" :enabled="changed && !reason && !busy && canOperate()" @click="confirm" />
        <TextLink v-if="changed" text="还原" @click="restore" />
      </div>
    </template>
  </FullPage>
</template>

<style scoped>
.q-ro-space { height: 4px; }
.q-ro-seg { margin-top: 12px; display: flex; width: 100%; border-radius: 14px; background: var(--disabled); padding: 3px; }
.q-ro-seg button {
  flex: 1 1 0; min-width: 0; border-radius: 11px; padding: 6px 4px; text-align: center;
  font-size: 12.9px; font-weight: 600; line-height: 20px; color: var(--text); white-space: nowrap;
}
.q-ro-seg button.is-on { background: #fff; }
.q-ro-seg button:disabled:not(.is-on) { color: var(--text3); cursor: default; }
.q-ro-list.is-dragging { user-select: none; -webkit-user-select: none; }
.q-ro-slot { position: relative; padding-top: 8px; }
.q-ro-slot.is-lifted { z-index: 1; }
.q-ro-row {
  display: flex; align-items: center; min-height: 58.48px; padding: 8.6px 4px 8.6px 14.62px; border-radius: 13.76px; background: #fff;
  box-shadow: inset 0 0 0 1px var(--sep);
}
.q-ro-row.is-lifted { background: var(--soft); box-shadow: 0 10px 24px rgba(0, 0, 0, .16), inset 0 0 0 1px var(--outline); }
.q-ro-key { width: 58.48px; flex: none; }
.q-ro-key b { display: block; font-size: 10.32px; font-weight: 400; line-height: 17px; color: var(--text3); }
.q-ro-key b.is-moved { color: var(--blue); font-weight: 500; }
.q-ro-key span { display: block; font-size: 9.46px; line-height: 15px; color: var(--text3); }
.q-ro-names { flex: 1; min-width: 0; margin-left: 8px; }
.q-ro-names b { display: block; font-size: 12.9px; font-weight: 500; line-height: 19px; color: var(--text); overflow-wrap: anywhere; }
.q-ro-names span { display: block; margin-top: 2px; font-size: 10.32px; line-height: 17px; color: var(--text2); }
.q-ro-handle {
  flex: none; width: 44px; height: 44px; border-radius: 10px; display: flex; align-items: center; justify-content: center;
  color: var(--text3); touch-action: none; cursor: grab; user-select: none; -webkit-user-select: none;
}
.q-ro-slot.is-lifted .q-ro-handle { cursor: grabbing; }
.q-ro-reason { margin: 0 0 8px 4px; font-size: 12.04px; line-height: 20px; color: var(--warn); }
</style>
