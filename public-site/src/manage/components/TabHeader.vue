<script setup>
import { computed } from 'vue'
import { open, state } from '../store.js'
import { venueCaption } from '../venueSelection.js'
import { isWide } from '../wide.js'
import DotText from '../../queue/DotText.vue'
import Icon from './Icon.vue'
// The heading of a tab page (TabPageHeader): its title (操作日志 with its icon) and, on the right,
// one button.
const list = computed(() => state.venues.filter(v => v.status === 'ACTIVE'))
const active = computed(() => list.value.find(v => v.id === state.venueId))
defineProps({ title: { type: String, required: true }, icon: { type: String, default: null } })
</script>

<template>
  <div class="m-tab-header">
    <h1 class="m-tab-header-title" :class="{ 'has-icon': icon }"><Icon v-if="icon" :name="icon" :size="22" /><DotText :text="title" /></h1>
    <div v-if="$slots.default" class="m-tab-header-action"><slot /></div>
  </div>
  <button v-if="!isWide && !state.testSessionId && active && list.length > 1" class="m-venue-line venue-open"
    @click="open({kind:'choose'})">{{ venueCaption(active, state.venues) }}<Icon name="chevron-down" :size="15" /></button>
  <div v-else-if="!isWide && active && state.unsynced" class="m-venue-line">{{ venueCaption(active, state.venues) }}</div>
</template>
