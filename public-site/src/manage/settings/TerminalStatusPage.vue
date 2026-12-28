<script setup>
// 终端状态 (C2; ManagementTerminalStatusPage): what the terminal reported last, today's connection
// as bars over the business hours, and 让现场终端检查更新.
import DotText from '../../queue/DotText.vue'
import { computed } from 'vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import * as api from '../api.js'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { DONE_SUFFIX, canOperate, fail, isPending, joinDetail, showBanner, state, track } from '../store.js'
import SettingsActionRow from './SettingsActionRow.vue'
import {
  CONNECTION_SLOT, OFFLINE_RED, UPDATE_CHECK_KEY, connectionAxis, connectionSlots, connectionWindow, statusTime, terminalSubject
} from './settingsTerminal.js'

const overview = computed(() => state.overview)
const status = computed(() => overview.value.terminalStatus)

/** The rows of the status, each [label, value, value colour]: an offline terminal in red words, no dot. */
const rows = computed(() => {
  const current = status.value
  const list = [['连接', current.online ? '在线' : '离线', current.online ? null : OFFLINE_RED]]
  if (current.lastSuccessfulSyncAtMillis != null) list.push(['最近一次成功同步', statusTime(current.lastSuccessfulSyncAtMillis, state.now), null])
  if (current.batteryPercent != null) list.push(['电量', joinDetail(`${current.batteryPercent}%`, current.charging === true ? '正在充电' : ''), null])
  if (current.appVersion != null) list.push(['终端版本', current.appVersion + (current.appBuild != null ? `（构建 ${current.appBuild}）` : ''), null])
  if (current.deviceModel != null || current.androidVersion != null) {
    list.push(['设备', joinDetail(current.deviceModel ?? '', current.androidVersion != null ? `安卓 ${current.androidVersion}` : ''), null])
  }
  return list
})

const span = computed(() => connectionWindow(overview.value.terminalSettings.businessHours, state.now))
const slots = computed(() => connectionSlots(span.value[0], span.value[1], status.value.todayOffline, state.now))
const axis = computed(() => connectionAxis(span.value[0], span.value[1]))

function slotColour(slot) {
  if (slot === CONNECTION_SLOT.ONLINE) return 'var(--online)'
  if (slot === CONNECTION_SLOT.OFFLINE) return OFFLINE_RED
  return 'var(--disabled)'
}

// The check needs a terminal that carries it out (TERMINAL_UPDATE_CHECK); 终端状态 itself stays.
const updateCheckUpdated = computed(() => overview.value?.capabilities?.terminalUpdateCheck === true)

function checkUpdate() {
  if (isPending(UPDATE_CHECK_KEY)) return
  if (!updateCheckUpdated.value) {
    fail(TERMINAL_NOT_UPDATED, '暂不能让现场终端检查更新')
    return
  }
  const label = { operation: '让现场终端检查更新', subject: terminalSubject(overview.value), success: '现场终端已检查更新。' }
  // The green banner takes the terminal's own sentence where it gives one.
  track(label, [UPDATE_CHECK_KEY], (result) => {
    if (result?.detail?.trim()) showBanner('SUCCESS', result.detail.trim().replace(/。$/, ''), joinDetail(label.subject, DONE_SUFFIX))
  }, () => api.checkTerminalUpdate())
}
</script>

<template>
  <FullPage title="终端状态" subtitle="现场终端离线时，这里显示其最后一次报告的内容。">
    <template v-if="status">
      <RowGroup :top="14">
        <div v-for="[label, value, colour] in rows" :key="label" class="s-status-row">
          <span class="s-status-label">{{ label }}</span>
          <span class="s-status-value" :style="colour ? { color: colour } : null"><DotText :text="value" /></span>
        </div>
      </RowGroup>
      <!-- The terminal's own words for a failed sync (queueCloudSyncLabel). -->
      <FieldHelp v-if="status.lastSyncError" :text="`同步失败，等待重试：${status.lastSyncError}`" error />

      <SectionLabel text="今天的连接" />
      <RowGroup>
        <div class="s-connection">
          <div class="s-connection-text">离线 {{ status.todayOfflineCount }} 次，共 {{ status.todayOfflineMinutes }} 分钟</div>
          <div class="s-bars">
            <i v-for="(slot, index) in slots" :key="index" :class="{ 'is-short': slot === CONNECTION_SLOT.OFFLINE }"
              :style="{ background: slotColour(slot) }"></i>
          </div>
          <div class="s-axis"><span v-for="(time, index) in axis" :key="index">{{ time }}</span></div>
        </div>
      </RowGroup>

      <SectionLabel text="操作" />
      <RowGroup>
        <SettingsActionRow text="让现场终端检查更新" :enabled="!isPending(UPDATE_CHECK_KEY) && canOperate()" :off="!updateCheckUpdated"
          @click="checkUpdate" />
      </RowGroup>
      <FieldHelp text="现场终端将检查新版本，结果显示在现场终端的“机厅与系统”中；安装更新需要在现场点按确认。" />
    </template>
  </FullPage>
</template>

<style scoped>
.s-status-row { display: flex; align-items: center; gap: 10px; min-height: 52px; padding: 0 14px; font-size: 12.9px; color: var(--text); }
.s-status-value { flex: 1; display: flex; align-items: center; justify-content: flex-end; text-align: right; }
.s-connection { padding: 12px 14px; }
.s-connection-text { font-size: 12.9px; line-height: 18.06px; color: var(--text); }
.s-bars { display: flex; gap: 3px; align-items: flex-end; height: 26px; margin-top: 6px; }
.s-bars i { flex: 1; height: 100%; border-radius: 2px; }
.s-bars i.is-short { height: 40%; }
.s-axis { display: flex; justify-content: space-between; margin-top: 3px; font-size: 9.46px; line-height: 12.04px; color: var(--text3); }
</style>
