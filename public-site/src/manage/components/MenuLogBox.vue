<script setup>
// The log rows of a registration's menu (MenuLogBox): the operation's icon, the title, when it
// happened (one time only, menuLogTime) and ›; a dashed line over entries left out. Tapping any row
// opens the whole log ('open', maintainer 2026-12-22: “点击登记详情里的一个日志时弹出的是日志首页”).
// Without rows (still being read, or it could not be read) one row 查看日志 stands in.
import Icon from './Icon.vue'
import DotText from '../../queue/DotText.vue'
import { menuLogTime } from '../queue/menuLog.js'

defineProps({
  rows: { type: Array, required: true },
  nowMillis: { type: Number, required: true }
})
const emit = defineEmits(['open'])
</script>

<template>
  <div class="m-menu-log">
    <button v-if="!rows.length" type="button" class="m-menu-log-row is-alone" @click="emit('open')">
      <Icon name="log" :size="15.48" /><span class="m-menu-log-title">查看日志</span>
      <Icon name="chevron" :size="13.76" class="m-menu-log-go" />
    </button>
    <button v-for="(row, index) in rows" :key="index" type="button" class="m-menu-log-row"
      :class="{ 'has-line': index > 0, 'has-gap': row.gapAbove }" @click="emit('open')">
      <span class="m-menu-log-icon"><Icon v-if="row.item.icon" :name="row.item.icon" :size="15.48" /></span>
      <span class="m-menu-log-title"><DotText :text="row.item.title" /></span>
      <span class="m-menu-log-time">{{ menuLogTime(row.item, nowMillis) }}</span>
      <Icon name="chevron" :size="13.76" class="m-menu-log-go" />
    </button>
  </div>
</template>
