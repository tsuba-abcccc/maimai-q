<script setup>
import { ChevronDown, ChevronRight } from '@lucide/vue'
import { nextTick, ref, watch } from 'vue'

const props = defineProps({
  directory: { type: Object, default: null },
  current: { type: Object, default: null },
  open: { type: Boolean, default: false },
  mode: { type: String, default: 'title' },
  disabled: { type: Boolean, default: false },
  listId: { type: String, default: 'player-venue-options' }
})

const emit = defineEmits(['toggle', 'select'])
const pickerRoot = ref(null)
const triggerButton = ref(null)

watch(() => props.open, async (open, wasOpen) => {
  await nextTick()
  if (open) {
    const selected = pickerRoot.value?.querySelector('[role="radio"][aria-checked="true"]')
    const first = pickerRoot.value?.querySelector('[role="radio"]')
    ;(selected || first)?.focus()
  } else if (wasOpen) {
    triggerButton.value?.focus()
  }
}, { immediate: true })

function displayName(venue) {
  return venue ? (venue.name || '未命名机厅') : '请选择机厅'
}

function handleVenueKeydown(event, index) {
  if (!['ArrowDown', 'ArrowRight', 'ArrowUp', 'ArrowLeft', 'Home', 'End'].includes(event.key)) return
  const rows = [...event.currentTarget.parentElement.querySelectorAll('[role="radio"]')]
  if (!rows.length) return
  event.preventDefault()
  const next = event.key === 'Home'
    ? 0
    : event.key === 'End'
      ? rows.length - 1
      : (index + (['ArrowDown', 'ArrowRight'].includes(event.key) ? 1 : -1) + rows.length) % rows.length
  rows[next].focus()
  rows[next].click()
}
</script>

<template>
  <div ref="pickerRoot" class="q-venue-picker" :class="[`is-${mode}`, { 'is-open': open }]">
    <button v-if="mode === 'title'" class="q-venue-title" type="button" :disabled="disabled"
      :aria-expanded="open ? 'true' : 'false'" :aria-controls="listId"
      :aria-label="`选择机厅，当前为${displayName(current)}`" ref="triggerButton" @click="emit('toggle')">
      <span>{{ displayName(current) }}</span>
      <ChevronDown v-if="open" class="q-venue-chevron" :size="20" aria-hidden="true" />
      <ChevronRight v-else class="q-venue-chevron" :size="20" aria-hidden="true" />
    </button>
    <button v-else class="q-r q-r-button q-venue-row" type="button" :disabled="disabled"
      :aria-expanded="open ? 'true' : 'false'" :aria-controls="listId"
      :aria-label="`选择机厅，当前为${displayName(current)}`" ref="triggerButton" @click="emit('toggle')">
      <span>当前机厅</span>
      <b>{{ displayName(current) }}</b>
      <ChevronDown v-if="open" class="q-r-chev" :size="16" aria-hidden="true" />
      <ChevronRight v-else class="q-r-chev" :size="16" aria-hidden="true" />
    </button>

    <div v-if="open" :id="listId" class="q-list q-venue-options" role="radiogroup" aria-label="选择机厅"
      @keydown.esc.stop.prevent="emit('toggle')">
      <button v-for="(venue, index) in directory?.venues || []" :key="venue.key" class="q-li q-choice" type="button"
        :class="{ 'is-on': current?.key === venue.key }" :aria-checked="current?.key === venue.key ? 'true' : 'false'"
        :tabindex="current?.key === venue.key || (!current && index === 0) ? 0 : -1"
        role="radio" @keydown="handleVenueKeydown($event, index)" @click="emit('select', venue)">
        <span class="q-radio" :class="{ 'is-on': current?.key === venue.key }" aria-hidden="true"></span>
        <span class="q-li-main">
          <b>{{ displayName(venue) }}</b>
          <span class="q-venue-code"><span>机厅 ID</span><b>{{ venue.code }}</b></span>
        </span>
      </button>
    </div>
  </div>
</template>
