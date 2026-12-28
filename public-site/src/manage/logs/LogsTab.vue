<script setup>
// 操作日志 of the management app (ManagementLogsTab.kt; docs/plans/management-redesign-2026-12.md,
// 三 操作日志; mockups m_logs, C7, R1), as the player app's: the title, what the log holds, the day
// (C7) and the source filter that open a sheet, the entries, 查看更早的操作日志. Pulling down reads
// it anew; when the queue changes or the terminal logs something new, its newest page is read
// again and put above what it holds. The server filters by source and pages by cursor, 50 at a
// time. An entry of the current queue the terminal kept the state of opens 回溯排队状态 (R1–R6,
// RollbackSheets.vue).
// Since the visual log (docs/plans/log-visualisation-2026-12.md 二.8, mockups M1–M3) the rows are
// those of the player app and the website (QueueLogList.vue: the time and the operation's icon,
// the title, the name tiles, the outcomes under their entry, machine and source), under the heading of their
// day, and every row opens its entry: what it cannot be rolled back to, it says why (M3).
import { computed, onActivated, onDeactivated, reactive, watch } from 'vue'
import QueueLogList from '../../queue/QueueLogList.vue'
import AppSheet from '../components/AppSheet.vue'
import Icon from '../components/Icon.vue'
import RadioRow from '../components/RadioRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import OfflineNotice from '../components/OfflineNotice.vue'
import TabHeader from '../components/TabHeader.vue'
import TextLink from '../components/TextLink.vue'
import * as api from '../api.js'
import { NOT_DONE_TITLE, closeSheet, fail, failureText, onRefresh, state } from '../store.js'
import { LOG_GROUPS, LOG_PAGE_SIZE, LOG_SOURCES, logMachineChoices, logMachineWord, logSourceRowWord } from './logsTab.js'
import {
  appendedLogs, distinctLogs, logDateLabel, logEntryRollbackable, operationsAfter, pastLogDates, refreshedLogs,
  rollbackBlockKind, venueToday
} from './rollback.js'
import { createRollbackFlow } from './rollbackFlow.js'
import RollbackSheets from './RollbackSheets.vue'

const DATE_SHEET = 'logDate'
const SOURCE_SHEET = 'logSource'
const MACHINE_SHEET = 'logMachine'
const GROUP_SHEET = 'logGroup'
const ROLLBACK_SHEET = 'rollback'

/** The list as the app's ManagementLogsList, made afresh for every queue and every visit of the tab. */
function newList() {
  return {
    logs: [],
    nextCursor: null,
    loading: false,
    loadingMore: false,
    failed: false,
    source: 'ALL',
    /** 机台 (a machine ID) and 类别 (log categories 一, 1.4.0); the server filters. */
    machine: 'ALL',
    group: 'ALL',
    /**
     * The day (YYYY-MM-DD, the venue's) whose log is read: every queue of that day, today by
     * default (C7; 功能审查后的调整: today too is read by date, no longer the current queue alone).
     */
    date: venueToday(),
    /** The newest page is to be read again once the reading under way ends. */
    refreshWanted: false
  }
}

const list = reactive(newList())
const rollback = createRollbackFlow()
const overview = computed(() => state.overview)
const queueId = computed(() => state.overview?.queueId ?? null)

/** Counts the fresh lists, so that a reading of an earlier one does not write into this one. */
let generation = 0

function setList(fresh) {
  generation += 1
  Object.assign(list, fresh)
}

/**
 * Reads the log: [reset] the first page anew, else the page after the last entry (查看更早的操作日志).
 */
async function load(reset) {
  if (list.loading || list.loadingMore) return
  if (reset) list.loading = true
  else list.loadingMore = true
  const { source, machine, group, date } = list
  const filters = filterKey()
  const mine = generation
  try {
    const page = await api.fetchLogs({ date, before: reset ? null : list.nextCursor, limit: LOG_PAGE_SIZE, source, machine, group })
    if (mine !== generation) return
    // A filter changed meanwhile reads again; this answer is of the old one.
    if (filters === filterKey()) {
      // By cursor: a day's log can hold the same event twice (the server's rows).
      list.logs = reset ? distinctLogs(page.logs) : appendedLogs(list.logs, page.logs)
      list.nextCursor = page.nextCursor
      list.failed = false
    }
  } catch (error) {
    if (mine !== generation) return
    if (reset && !list.logs.length) list.failed = true
    else fail(failureText(error, '暂时无法读取操作日志，请稍后重试。'), NOT_DONE_TITLE)
  }
  list.loading = false
  list.loadingMore = false
  if (filters !== filterKey()) load(true)
  else if (list.refreshWanted) readNewestAgain()
}

/** What the list is read for: a read that ends under other filters is of an old list. */
function filterKey() {
  return [list.source, list.machine, list.group, list.date].join('|')
}

/**
 * Reads the newest page again and puts it above what the list holds (the older pages read stay),
 * so that the counts of R2 come from the list as it now is. A failure keeps the list as it was;
 * the next change reads it again.
 */
async function readNewestAgain() {
  list.refreshWanted = false
  if (list.loading || list.loadingMore) {
    list.refreshWanted = true
    return
  }
  if (!list.logs.length) {
    load(true)
    return
  }
  list.loading = true
  const { source, machine, group, date } = list
  const filters = filterKey()
  const mine = generation
  try {
    const page = await api.fetchLogs({ date, before: null, limit: LOG_PAGE_SIZE, source, machine, group })
    if (mine !== generation) return
    if (filters === filterKey()) {
      const merged = refreshedLogs(list.logs, list.nextCursor, page)
      list.logs = merged.logs
      list.nextCursor = merged.nextCursor
    }
  } catch {
    if (mine !== generation) return
  }
  list.loading = false
  if (filters !== filterKey()) load(true)
  else if (list.refreshWanted) readNewestAgain()
}

// --- visits of the tab, the queue, refreshes ---------------------------------------------------

let stopListening = null

onActivated(() => {
  // As the app, which makes the tab afresh on every visit: 今天, 全部来源, the newest entries.
  setList(newList())
  readFor = readKey()
  load(true)
  // Pulled down: read anew, as the app's pull to refresh.
  stopListening = onRefresh(({ pulled }) => {
    if (pulled) load(true)
  })
})

onDeactivated(() => {
  stopListening?.()
  stopListening = null
  rollback.close()
})

watch(queueId, (id, previous) => {
  if (id === previous || stopListening === null) return
  rollback.close()
  setList(newList())
  readFor = readKey()
  load(true)
})

// The queue changed or the terminal logged something new (its newest entry for 回溯): the newest
// entries are read again, so that 撤回此后的 N 项操作 and 无需回溯 are not of an old list.
function readKey() {
  return `${overview.value?.rollback?.latestEventId ?? ''} ${overview.value?.queueRevision ?? 0}`
}
let readFor = null

watch(readKey, (key) => {
  if (stopListening === null || key === readFor) return
  readFor = key
  readNewestAgain()
})

// --- the day and the source (C7, .chips) -------------------------------------------------------

const today = computed(() => venueToday(state.now))
const pastDates = computed(() => pastLogDates(overview.value?.logDates || [], today.value))
// Today first, then the past days the server keeps (log_dates), and the day shown.
const dateChoices = computed(() => [...new Set([today.value, ...pastDates.value, list.date])].filter(Boolean)
  .sort().reverse())
const machineChoices = computed(() => logMachineChoices(overview.value?.machines))
const choiceOf = (choices, key) => choices.find(([value]) => value === key) || choices[0]
const sourceChoice = computed(() => choiceOf(LOG_SOURCES, list.source))
const machineChoice = computed(() => choiceOf(machineChoices.value, list.machine))
const groupChoice = computed(() => choiceOf(LOG_GROUPS, list.group))
const filtering = computed(() => list.source !== 'ALL' || list.machine !== 'ALL' || list.group !== 'ALL')

/** The three choice sheets (机台, 类别, 来源), by the sheet's kind. */
const filterSheets = computed(() => ({
  [MACHINE_SHEET]: { name: '机台', choices: machineChoices.value, key: 'machine' },
  [GROUP_SHEET]: { name: '类别', choices: LOG_GROUPS, key: 'group' },
  [SOURCE_SHEET]: { name: '来源', choices: LOG_SOURCES, key: 'source' }
}))
const openFilterSheet = computed(() => filterSheets.value[state.sheet?.kind] || null)

function showSheet(kind) {
  // Choosing what is shown is no operation: it stays possible without a network.
  state.sheet = { kind }
}

function chooseDate(day) {
  closeSheet()
  if (day === list.date) return
  rollback.close()
  list.date = day
  list.logs = []
  list.nextCursor = null
  list.failed = false
  load(true)
}

/** Chooses 机台, 类别 or 来源 ([field] of the list): the list is read again from the newest. */
function chooseFilter(field, key) {
  closeSheet()
  if (key === list[field]) return
  list[field] = key
  list.logs = []
  list.nextCursor = null
  list.failed = false
  load(true)
}

// A machine that is gone from the venue takes its filter back to 全部, and the list is read again
// (not only shown as 全部 while still filtered by the old machine).
watch(machineChoices, (choices) => {
  if (!overview.value || list.machine === 'ALL') return
  if (!choices.some(([value]) => value === list.machine)) chooseFilter('machine', 'ALL')
})

// --- the entries and 回溯排队状态 (R1) ------------------------------------------------------------

/** R1 of management-rollback: a sentence only where entries can be rolled back. */
const intro = computed(() => (rollbackOffered.value ? '点按本次开启登记排队之后的一项操作，可以将排队状态回溯到这项操作刚完成时。' : ''))

/**
 * Rolling back is offered where the terminal keeps states (available_since), as the app; a
 * terminal that does not carry it out yet (QUEUE_ROLLBACK) says so in R2 (RollbackSheets).
 */
const rollbackOffered = computed(() => Boolean(overview.value?.rollback?.availableSinceMillis))

/** An entry of the current queue, public, not before available_since, whatever day is shown. */
function rollbackable(entry) {
  return rollbackOffered.value && logEntryRollbackable(entry, overview.value.rollback, overview.value.queueId)
}

/**
 * How many operations came after [entry], from the list shown (managementOperationsAfter): the
 * list counts them only where it starts at the newest (all sources, today); 0 only where the
 * terminal's newest entry is this one; null where it cannot tell.
 */
function afterEntry(entry) {
  const index = list.logs.findIndex((item) => item.cursor === entry.cursor)
  const newestFirst = !filtering.value && list.date === today.value
  return operationsAfter(list.logs, index, newestFirst, overview.value?.rollback?.latestEventId)
}

/** machine and source of a row (M1): an entry of no machine is the venue's (机厅). */
function rowMeta(entry) {
  return `${logMachineWord(entry) || '机厅'}　${logSourceRowWord(entry.operationSource)}`
}

/**
 * The time the day headings (今天, 昨天) are counted from. Not the 1-s clock (state.now) itself:
 * the list would be drawn again every second for headings that change once a day; this changes
 * with the venue's day only.
 */
const headingNow = computed(() => {
  void today.value
  return Date.now()
})

/** Null where [entry] can be rolled back to, else why not (M3): asked anew as the queue changes. */
function blockedKind(entry) {
  return rollbackable(entry) ? null : rollbackBlockKind(entry, overview.value ?? null)
}

/**
 * Every row opens its entry (decision 5 of the visual log): reading it is no operation, so it
 * opens without a network too; 查看回溯后的变化 stays unavailable there (RollbackSheets).
 */
function openEntry(entry) {
  rollback.open(entry, afterEntry(entry))
  state.sheet = { kind: ROLLBACK_SHEET, eventId: entry.eventId }
}

// The list or the terminal's newest entry changed: the open rollback counts anew.
watch([() => list.logs, () => overview.value?.rollback?.latestEventId], () => {
  if (rollback.entry && !rollback.reading && !rollback.preview) rollback.after = afterEntry(rollback.entry)
})

// The sheet slot and the rollback's own state close together (返回, a tap beside, 关闭, 取消).
watch(() => state.sheet, (sheet) => {
  if (sheet?.kind !== ROLLBACK_SHEET && rollback.entry) rollback.close()
})
watch(() => rollback.entry, (entry) => {
  if (!entry && state.sheet?.kind === ROLLBACK_SHEET) closeSheet()
})
</script>

<template>
  <div class="m-logs">
    <TabHeader title="操作日志" icon="log" />
    <OfflineNotice />
    <!-- The server's queue log plus the terminal's own records (contract 八). -->
    <p v-if="intro" class="m-logs-intro">{{ intro }}</p>
    <div class="m-logs-chips">
      <!-- C7: the day (today first, then the days the server keeps); the chip that is on. -->
      <button type="button" class="m-logs-chip is-date" @click="showSheet(DATE_SHEET)">
        {{ logDateLabel(list.date, today) }}<Icon name="chevron-down" :size="18" />
      </button>
      <!-- 机台：… 类别：… 来源：… (log categories 一), each blue while it filters. -->
      <button type="button" class="m-logs-chip" :class="{ 'is-on': list.machine !== 'ALL' }" @click="showSheet(MACHINE_SHEET)">
        机台：{{ machineChoice[1] }}<Icon name="chevron-down" :size="18" />
      </button>
      <button type="button" class="m-logs-chip" :class="{ 'is-on': list.group !== 'ALL' }" @click="showSheet(GROUP_SHEET)">
        类别：{{ groupChoice[1] }}<Icon name="chevron-down" :size="18" />
      </button>
      <button type="button" class="m-logs-chip" :class="{ 'is-on': list.source !== 'ALL' }" @click="showSheet(SOURCE_SHEET)">
        来源：{{ sourceChoice[1] }}<Icon name="chevron-down" :size="18" />
      </button>
    </div>

    <div v-if="list.loading && !list.logs.length" class="m-logs-empty">
      <p class="m-logs-empty-text">正在读取操作日志</p>
    </div>
    <template v-else-if="list.failed && !list.logs.length">
      <div class="m-logs-empty">
        <p class="m-logs-empty-text">暂时无法读取操作日志，请稍后重试。</p>
      </div>
      <TextLink text="重新读取" @click="load(true)" />
    </template>
    <div v-else-if="!list.logs.length" class="m-logs-empty">
      <p class="m-logs-empty-title">{{ filtering ? '这个筛选范围内没有操作日志' : '还没有可显示的操作日志' }}</p>
      <p v-if="!filtering" class="m-logs-empty-text">现场终端同步后发生的队列变动会显示在这里。</p>
    </div>
    <template v-else>
      <!-- M1: the rows under their day, each a white card (.lv); every row opens its entry. -->
      <div class="m-logs-list">
        <QueueLogList :logs="list.logs" :now-millis="headingNow" :meta="rowMeta" :icon-size="15" @open="openEntry" />
      </div>
      <div v-if="list.nextCursor !== null" class="m-logs-more">
        <TextLink :text="list.loadingMore ? '正在读取' : '查看更早的操作日志'" @click="list.loadingMore || load(false)" />
      </div>
    </template>
    <div class="m-logs-end"></div>
  </div>

  <AppSheet v-if="state.sheet?.kind === DATE_SHEET" label="日期" @close="closeSheet">
    <SheetTitle title="日期" />
    <RowGroup class="m-logs-choices">
      <RadioRow v-for="day in dateChoices" :key="day" :selected="day === list.date"
        :title="logDateLabel(day, today)" @click="chooseDate(day)" />
    </RowGroup>
    <SheetTextButton text="取消" @click="closeSheet" />
  </AppSheet>

  <AppSheet v-if="openFilterSheet" :label="openFilterSheet.name" @close="closeSheet">
    <SheetTitle :title="openFilterSheet.name" />
    <RowGroup class="m-logs-choices">
      <RadioRow v-for="[key, word, line] in openFilterSheet.choices" :key="key"
        :selected="key === choiceOf(openFilterSheet.choices, list[openFilterSheet.key])[0]" :title="word" :description="line"
        @click="chooseFilter(openFilterSheet.key, key)" />
    </RowGroup>
    <SheetTextButton text="取消" @click="closeSheet" />
  </AppSheet>

  <RollbackSheets v-if="state.sheet?.kind === ROLLBACK_SHEET" :flow="rollback" :after-apply="readNewestAgain"
    :blocked="blockedKind" />
</template>

<style scoped>
/* From 900 px the list stands in the middle, as the other tabs and pages (760 px). */
@media (min-width: 900px) {
  .m-logs { max-width: 760px; margin: 0 auto; }
}
.m-logs-intro { margin: 1px 0 0; font-size: 10.32px; color: var(--text2); line-height: 15.48px; }
.m-logs-chips { display: flex; flex-wrap: wrap; gap: 8px; padding-top: 8px; }
.m-logs-chip {
  height: 36px; padding: 0 8px 0 14px; border-radius: 18px; display: inline-flex; align-items: center; gap: 2px;
  background: var(--card); box-shadow: inset 0 0 0 1px var(--sep); font-size: 10.32px; color: var(--text); white-space: nowrap;
}
.m-logs-chip .m-icon { color: var(--text2); }
.m-logs-chip.is-on { background: var(--soft); box-shadow: none; color: var(--blue); font-weight: 600; }
.m-logs-chip.is-date { background: var(--soft); box-shadow: inset 0 0 0 1px var(--outline); color: var(--blue); font-weight: 600; }
.m-logs-chip.is-on .m-icon, .m-logs-chip.is-date .m-icon { color: var(--blue); }
.m-logs-empty { padding: 60px 24px; text-align: center; }
.m-logs-empty-title { margin: 0; font-size: 12.04px; font-weight: 600; color: var(--text); }
.m-logs-empty-text { margin: 6px 0 0; font-size: 9.46px; color: var(--text2); line-height: 14.19px; }
/* The rows, their day headings and white cards are the visual log's (manage.css, .lv-). */
.m-logs-list { margin-top: 2px; }
.m-logs-more { padding-top: 8px; }
.m-logs-end { height: 16px; }
.m-logs-choices { --m-divider-inset: 48px; }
</style>
