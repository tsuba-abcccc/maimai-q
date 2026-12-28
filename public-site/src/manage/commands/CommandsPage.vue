<script setup>
// 等待执行的操作 (A2, A3; ManagementCommandQueue.kt): the operations sent to the terminal that it
// has not carried out yet, then the results of the last 10 minutes; 撤销 for what the terminal
// has not taken yet. The list is read again with every reading of the queue (the 30-second
// refresh, pulling down and the refresh after an operation).
import DotText from '../../queue/DotText.vue'
import { computed, onBeforeUnmount, onMounted, ref } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import FullPage from '../components/FullPage.vue'
import PageNote from '../components/PageNote.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetActions from '../components/SheetActions.vue'
import SheetTitle from '../components/SheetTitle.vue'
import PullRefresh from '../PullRefresh.vue'
import * as api from '../api.js'
import { parseListedCommand } from '../model.js'
import { canOperate, direct, joinDetail, onRefresh, state } from '../store.js'
import { cancelRefusal, commandCancellable, commandStatus, timeAgo } from './commands.js'

defineProps({ page: { type: Object, default: null } })

const list = ref(null)
const readAtMillis = ref(0)
const failed = ref(false)
const cancelling = ref(null)
/** The commands being withdrawn now: their 撤销 is grey, so that a second tap sends nothing. */
const withdrawing = ref(new Set())

async function read() {
  try {
    list.value = await api.listCommands(600)
    readAtMillis.value = Date.now()
    failed.value = false
  } catch {
    failed.value = true
  }
}

const stopListening = onRefresh(read)
onMounted(read)
onBeforeUnmount(stopListening)

/** Counted on the server's clock, moved on by the time since it was read. */
const now = computed(() => (list.value?.serverTimeMillis || state.now) + Math.max(0, state.now - readAtMillis.value))

function subLine(command) {
  return joinDetail(command.subject, command.sourceLabel, command.createdAtMillis ? timeAgo(command.createdAtMillis, now.value) : '')
}

function cancel() {
  const command = cancelling.value
  cancelling.value = null
  if (!command || withdrawing.value.has(command.commandId)) return
  withdrawing.value = new Set([...withdrawing.value, command.commandId])
  const done = () => {
    const rest = new Set(withdrawing.value)
    rest.delete(command.commandId)
    withdrawing.value = rest
    read()
  }
  direct(
    { operation: `撤销${command.title}`, subject: command.subject, success: `已撤销${command.title}` },
    async () => {
      try {
        await api.cancelCommand(command.commandId)
      } catch (error) {
        throw cancelRefusal(error, parseListedCommand)
      }
      return command.subject
    },
    { onFinished: done }
  )
}
</script>

<template>
  <PullRefresh>
    <FullPage title="等待执行的操作" subtitle="现场终端尚未取走的操作可以撤销。">
      <PageNote v-if="!list" :text="failed ? '暂时无法读取等待执行的操作，请稍后重试。' : '正在读取'" centred class="m-ops-note" />
      <PageNote v-else-if="!list.waiting.length && !list.recent.length" text="当前没有等待执行的操作。" centred class="m-ops-note" />
      <template v-else>
        <template v-for="section in [{ label: '等待执行', items: list.waiting, undo: true }, { label: '最近 10 分钟', items: list.recent, undo: false }]" :key="section.label">
          <template v-if="section.items.length">
            <SectionLabel :text="section.label" />
            <RowGroup>
              <div v-for="command in section.items" :key="command.commandId" class="m-op">
                <div class="m-op-main">
                  <div class="m-op-title"><DotText :text="command.title" /></div>
                  <div class="m-op-sub"><DotText :text="subLine(command)" /></div>
                  <div v-if="commandStatus(command)[0]" class="m-op-state" :class="`is-${commandStatus(command)[1]}`">{{ commandStatus(command)[0] }}</div>
                </div>
                <button v-if="section.undo && commandCancellable(command)" type="button" class="m-op-undo" :disabled="!canOperate() || withdrawing.has(command.commandId)"
                  @click="cancelling = command">撤销</button>
              </div>
            </RowGroup>
          </template>
        </template>
      </template>
    </FullPage>
  </PullRefresh>

  <AppSheet v-if="cancelling" :label="`撤销“${cancelling.title}”？`" @close="cancelling = null">
    <SheetTitle :title="`撤销“${cancelling.title}”？`" />
    <div class="m-undo-sub"><DotText :text="joinDetail(cancelling.subject, `${timeAgo(cancelling.createdAtMillis || now, now)}由${cancelling.sourceLabel}发出`)" /></div>
    <p class="m-undo-text">现场终端尚未取走这项操作。撤销后，这项操作将不会执行，当前的排队状态和设置保持不变。</p>
    <SheetActions confirm-text="撤销操作" :enabled="canOperate()" @confirm="cancel" @cancel="cancelling = null" />
  </AppSheet>
</template>

<style scoped>
.m-ops-note { margin-top: 34px; }
.m-op { display: flex; align-items: center; gap: 10px; padding: 11px 12px 11px 14px; min-height: 64px; }
.m-op-main { flex: 1; min-width: 0; }
.m-op-title { font-size: 14.62px; font-weight: 600; line-height: 20px; }
.m-op-sub { font-size: 10.32px; color: var(--text2); line-height: 15px; margin-top: 1px; }
.m-op-state { font-size: 10.32px; font-weight: 600; margin-top: 3px; line-height: 15px; }
.m-op-state.is-waiting { color: var(--blue); }
.m-op-state.is-done { color: var(--success); }
.m-op-state.is-notDone { color: var(--noshow); }
.m-op-state.is-cancelled { color: var(--text3); }
.m-op-undo { margin-left: auto; flex: none; height: 36px; padding: 0 12px; border-radius: 10px; background: #fff; box-shadow: inset 0 0 0 1px var(--outline); color: var(--blue); font-size: 12.9px; font-weight: 600; }
.m-op-undo:disabled { box-shadow: none; background: var(--disabled); color: var(--text3); }
.m-undo-sub { font-size: 12.04px; color: var(--text2); line-height: 17px; margin-top: 3px; }
.m-undo-text { font-size: 12.04px; color: var(--text2); line-height: 18px; margin: 10px 0 0; }
</style>
