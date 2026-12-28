<script setup>
// A registration's log (ManagementRegistrationLog): the server filters the venue's log by
// registration_id; 查看更早的日志 reads the next page from nextCursor.
import DotText from '../../../queue/DotText.vue'
import { onMounted, ref } from 'vue'
import PageNote from '../../components/PageNote.vue'
import RowGroup from '../../components/RowGroup.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import SheetTitle from '../../components/SheetTitle.vue'
import TextLink from '../../components/TextLink.vue'
import * as api from '../../api.js'
import { logClock } from '../queueFlows.js'
import { registrationLogTitle } from '../../../queue/queueSnapshot.js'

const props = defineProps({
  scope: { type: Object, required: true },
  registration: { type: Object, required: true }
})
const emit = defineEmits(['back'])

const logs = ref([])
const loading = ref(true)
const failed = ref(false)
const cursor = ref(null)
const exhausted = ref(false)

async function load() {
  loading.value = true
  failed.value = false
  try {
    const page = await api.fetchLogs({
      queueId: props.scope.overview.queueId,
      before: cursor.value,
      limit: 50,
      registrationId: props.registration.registrationId
    })
    logs.value = [...logs.value, ...page.logs]
    cursor.value = page.nextCursor
    exhausted.value = page.nextCursor === null
  } catch {
    failed.value = true
  }
  loading.value = false
}

onMounted(load)

function more() {
  if (!loading.value) load()
}
</script>

<template>
  <SheetTitle :title="registrationLogTitle(registration.displayId)" />
  <div class="m-sheet-line"></div>
  <PageNote v-if="loading && !logs.length" text="正在读取日志" centred class="q-note-18" />
  <template v-else-if="failed && !logs.length">
    <PageNote text="暂时无法读取日志，请稍后重试。" centred class="q-note-18" />
    <TextLink text="重新读取" @click="load" />
  </template>
  <PageNote v-else-if="!logs.length" text="这份登记还没有日志" centred class="q-note-18" />
  <RowGroup v-else :top="12">
    <div v-for="(entry, index) in logs" :key="`${entry.cursor}-${entry.eventId}-${index}`" class="q-log-entry">
      <div class="q-log-head">
        <span class="q-log-title"><DotText :text="entry.title" /></span>
        <span class="q-log-clock">{{ logClock(entry.occurredAtMillis, scope.nowMillis) }}</span>
      </div>
      <div v-if="entry.detail.trim()" class="q-log-detail"><DotText :text="entry.detail" /></div>
    </div>
  </RowGroup>
  <TextLink v-if="!exhausted && !(failed && !logs.length) && !(loading && !logs.length)"
    :text="loading ? '正在读取' : '查看更早的日志'" @click="more" />
  <SheetTextButton text="返回" @click="emit('back')" />
</template>

<style scoped>
.q-note-18 { margin-top: 18px; }
.q-log-entry { padding: 10px 14px; }
.q-log-head { display: flex; align-items: center; gap: 8px; }
.q-log-title { flex: 1; min-width: 0; font-size: 12.9px; font-weight: 500; line-height: 20px; }
.q-log-clock { flex: none; font-size: 10.32px; color: var(--text3); }
.q-log-detail { font-size: 10.32px; color: var(--text2); line-height: 18px; margin-top: 2px; }
</style>
