<script setup>
// 操作日志, a page of its own from 更多 (1.2.0 redraw, docs/mockups/web-account-2026-12.html):
// three groups of filters (机台, 类别, 来源; log-categories-titles-2026-12.md 一), each with its small heading, as capsules that scroll sideways where a
// row does not fit. The entries are drawn as the visual log (1.4.0, mockup W1 of
// tmp/claude-work/ui-review/log-visualisation-2026-12.html): under the heading of their day, the
// time and the operation's icon, the title and the name tiles, with 与我有关 on the player's own;
// a row opens its entry ('open'; the dialog is the panel's, QueueLogEntryDialog.vue).
import { ArrowLeft } from '@lucide/vue'
import OperationIcon from './OperationIcon.vue'
import QueueLogList from './QueueLogList.vue'

defineProps({
  logs: { type: Array, required: true },
  loading: { type: Boolean, default: false },
  loadingMore: { type: Boolean, default: false },
  error: { type: Boolean, default: false },
  hasMore: { type: Boolean, default: false },
  machineFilters: { type: Array, required: true },
  groupFilters: { type: Array, required: true },
  sourceFilters: { type: Array, required: true },
  machineFilter: { type: String, required: true },
  groupFilter: { type: String, required: true },
  sourceFilter: { type: String, required: true },
  allLogsCount: { type: Number, default: 0 },
  nowMillis: { type: Number, required: true },
  // Functions of the page: rowMeta (左侧·机台 A　移动端), isSelf (与我有关), isSelfSubject (the blue
  // outline of a name tile).
  text: { type: Object, required: true }
})

const emit = defineEmits(['back', 'machine-filter', 'group-filter', 'source-filter', 'reload', 'more', 'open'])
</script>

<template>
  <div class="q-nav">
    <button class="q-back" type="button" @click="emit('back')"><ArrowLeft :size="18" aria-hidden="true" />返回</button>
  </div>
  <div class="q-page">
    <h1 class="q-page-title"><span class="q-title-icon"><OperationIcon name="log" :size="22" /></span>操作日志</h1>
    <p class="q-group-label">机台</p>
    <div class="q-chip-row" role="group" aria-label="按机台筛选操作日志">
      <button v-for="filter in machineFilters" :key="filter.value" class="q-fchip" :class="{ 'is-on': machineFilter === filter.value }"
        type="button" :aria-pressed="machineFilter === filter.value" @click="emit('machine-filter', filter.value)">{{ filter.label }}</button>
    </div>
    <p class="q-group-label">类别</p>
    <div class="q-chip-row" role="group" aria-label="按类别筛选操作日志">
      <button v-for="group in groupFilters" :key="group.value" class="q-fchip" :class="{ 'is-on': groupFilter === group.value }"
        type="button" :aria-pressed="groupFilter === group.value" @click="emit('group-filter', group.value)">{{ group.label }}</button>
    </div>
    <p class="q-group-label">来源</p>
    <div class="q-chip-row" role="group" aria-label="按操作来源筛选操作日志">
      <button v-for="source in sourceFilters" :key="source.value" class="q-fchip" :class="{ 'is-on': sourceFilter === source.value }"
        type="button" :aria-pressed="sourceFilter === source.value" @click="emit('source-filter', source.value)">{{ source.label }}</button>
    </div>

    <div v-if="loading" class="q-card q-center" aria-live="polite">
      <div class="q-spinner"></div>
      <p>正在读取操作日志</p>
    </div>
    <div v-else-if="error" class="q-card q-center">
      <p>暂时无法读取操作日志，请稍后重试。</p>
      <button class="q-secondary" type="button" @click="emit('reload')">重新读取</button>
    </div>
    <div v-else-if="logs.length === 0" class="q-card q-center">
      <OperationIcon name="log" :size="22" />
      <h4>{{ allLogsCount ? '这个筛选范围内没有操作日志' : '还没有可显示的操作日志' }}</h4>
      <p>{{ allLogsCount && hasMore ? '已读取的操作日志中没有符合筛选的记录，可以继续查看更早的操作日志。' : '现场终端同步后发生的队列变动会显示在这里。' }}</p>
    </div>
    <div v-else class="lv-list">
      <QueueLogList :logs="logs" :now-millis="nowMillis" :meta="text.rowMeta" :mine="text.isSelf"
        :is-self="text.isSelfSubject" @open="(event) => emit('open', event)" />
    </div>
    <!-- Shown when the filter leaves this page empty too: older pages may hold its entries. -->
    <button v-if="hasMore && !error && !loading" class="q-secondary" style="margin-top: 14px" type="button"
      :disabled="loadingMore" @click="emit('more')">{{ loadingMore ? '正在读取' : '查看更早的操作日志' }}</button>
  </div>
</template>
