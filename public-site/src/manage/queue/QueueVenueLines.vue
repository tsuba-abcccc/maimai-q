<script setup>
// The venue, and whether its terminal is online (QueueVenueLines). While the server cannot be
// reached the queue shown is the last one read and the terminal's state is not known: the line
// says so instead. On wide screens the side bar names the venue, so only the second line shows (B2).
// The terminal being offline is said here once, in red words with no dot (maintainer 2026-12-22:
// “这圆点是什么，不要滥用”), with what it means for the operations sent from here.
import { computed } from 'vue'
import DotText from '../../queue/DotText.vue'
import { state, joinDetail } from '../store.js'
import { isWide } from '../wide.js'

const props = defineProps({
  overview: { type: Object, required: true },
  serverUnreachable: { type: Boolean, default: false }
})

const offline = computed(() => props.serverUnreachable || !props.overview.terminalOnline)
const status = computed(() => {
  if (props.serverUnreachable) return '暂时无法连接服务端。'
  return props.overview.terminalOnline ? '现场终端在线' : '现场终端离线'
})
const rest = computed(() => {
  if (props.serverUnreachable) return ''
  const registrations = props.overview.machines.reduce((sum, machine) => sum + machine.registrationCount, 0)
  return `·${joinDetail(`${props.overview.machines.length} 台机台`, `当前共 ${registrations} 份登记`)}`
})
</script>

<template>
  <div v-if="!isWide && (state.testSessionId || state.venues.filter(v => v.status === 'ACTIVE').length < 2)" class="m-venue-line">{{ overview.venueName }}</div>
  <div class="m-count-line"><span :class="{ 'q-offline': offline }">{{ status }}</span><DotText v-if="rest" :text="rest" /></div>
  <p v-if="!serverUnreachable && !overview.terminalOnline" class="q-offline-text">页面显示上次同步时的队列状态。现场终端恢复连接后才会处理在管理端提交的操作。</p>
</template>

<style scoped>
.q-offline { color: var(--red); }
.q-offline-text { margin: 4px 0 0; font-size: 10.32px; color: var(--text2); line-height: 17px; }
</style>
