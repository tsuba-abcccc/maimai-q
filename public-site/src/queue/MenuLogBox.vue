<script setup>
// The log rows of a registration's menu (MenuParts.kt MenuLogBox): the operation's icon, the title,
// when it happened (one time only, menuLogTime) and ›. Any row opens the whole log (maintainer
// 2026-12-22: “点击登记详情里的一个日志时弹出的是日志首页”). Without rows (still being read, or it
// could not be read) one row 查看日志 stands in: the log's page has the way to try again.
import { ChevronRight } from '@lucide/vue'
import DotText from './DotText.vue'
import OperationIcon from './OperationIcon.vue'
import { menuLogTime } from './menuLogRows.js'

defineProps({
  /** Rows of menuLogRows: { item: { title, clock, icon, time }, gapAbove }. */
  rows: { type: Array, required: true },
  now: { type: Number, required: true }
})
const emit = defineEmits(['open'])
</script>

<template>
  <div class="menu-log-box">
    <button v-if="!rows.length" type="button" class="menu-log-row is-alone" @click="emit('open')">
      <OperationIcon name="log" :size="18" /><span class="menu-log-title">查看日志</span>
      <ChevronRight class="menu-log-chev" :size="16" aria-hidden="true" />
    </button>
    <button v-for="(row, index) in rows" :key="index" type="button" class="menu-log-row"
      :class="{ 'has-line': index > 0, 'has-gap': row.gapAbove }" @click="emit('open')">
      <span class="menu-log-icon"><OperationIcon v-if="row.item.icon" :name="row.item.icon" :size="18" /></span>
      <span class="menu-log-title"><DotText :text="row.item.title" /></span>
      <span class="menu-log-time">{{ menuLogTime(row.item, now) }}</span>
      <ChevronRight class="menu-log-chev" :size="16" aria-hidden="true" />
    </button>
  </div>
</template>

<style scoped>
.menu-log-box { margin-top: 12px; border-radius: 12px; box-shadow: inset 0 0 0 1px var(--q-sep, #d2d2d7); overflow: hidden; }
.menu-log-row {
  position: relative; display: flex; align-items: center; gap: 12px; width: 100%; min-height: 40px;
  padding: 10px 12px 10px 14px; text-align: left; font: inherit; color: var(--q-text, #1d1d1f);
  background: transparent; border: 0; cursor: pointer;
}
.menu-log-row.is-alone { gap: 8px; }
/* The line starts at the title; dashed over hidden entries. */
.menu-log-row.has-line::before {
  content: ""; position: absolute; top: 0; left: 46px; right: 0; border-top: 1px solid var(--q-line, #e5e5ea);
}
.menu-log-row.has-gap::before { border-top: 1.5px dashed var(--q-radio, #c7c7cc); }
.menu-log-icon { flex: none; width: 20px; display: flex; align-items: center; justify-content: center; }
.menu-log-title {
  flex: 1; min-width: 0; font-size: var(--fs-control); font-weight: 600; line-height: 20px;
  overflow: hidden; white-space: nowrap; text-overflow: ellipsis;
}
.menu-log-time { flex: none; font-variant-numeric: tabular-nums; font-size: var(--fs-label); font-weight: 500; color: var(--q-tert, #8e8e93); }
.menu-log-chev { flex: none; color: var(--q-tert, #8e8e93); opacity: .6; }
</style>
