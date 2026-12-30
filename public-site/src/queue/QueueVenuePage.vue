<script setup>
// 机厅与系统, a page of its own (1.2.0 redraw, docs/mockups/web-account-2026-12.html): the venue
// first, then one row for each part of the system; a row opens to show its lines, its notice and
// what can be done (刷新页面, 下载安卓移动端). Opened from 信息 i on the home page since 1.4.0, which
// also moved 添加到主屏幕 and 刷新页面 here from ⋮ 更多, under 这台设备
// (docs/mockups/web-home-actions-2026-12.html).
import { ArrowLeft, ChevronDown, ChevronRight } from '@lucide/vue'
import { ref } from 'vue'
import DotText from './DotText.vue'
import PlayerVenuePicker from './PlayerVenuePicker.vue'

defineProps({
  venue: { type: Object, default: null },
  venueDetails: { type: Object, default: null },
  venueDirectory: { type: Object, default: null },
  currentVenue: { type: Object, default: null },
  venuePickerOpen: { type: Boolean, default: false },
  disabled: { type: Boolean, default: false },
  terminalStatus: { type: String, required: true },
  lastReport: { type: String, default: '' },
  machineCount: { type: Number, default: 0 },
  closesAt: { type: String, default: '' },
  caption: { type: String, default: null },
  rows: { type: Array, required: true },
  loading: { type: Boolean, default: false },
  error: { type: Boolean, default: false },
  hasVersions: { type: Boolean, default: false },
  mobileDownloadUrl: { type: String, default: '' },
  // 这台设备: 添加到主屏幕 where the browser offers it, 刷新页面 when opened from the home screen.
  installOffered: { type: Boolean, default: false },
  fromHomeScreen: { type: Boolean, default: false }
})

const emit = defineEmits(['back', 'reload-page', 'reload', 'install', 'toggle-venue', 'select-venue'])
const openRow = ref('')

function currentVersion(row) {
  return row.lines.find(([label]) => label === '当前版本')?.[1] || ''
}

function toggle(row) {
  openRow.value = openRow.value === row.key ? '' : row.key
}
</script>

<template>
  <div class="q-nav">
    <button class="q-back" type="button" @click="emit('back')"><ArrowLeft :size="18" aria-hidden="true" />返回</button>
  </div>
  <div class="q-page">
    <h1 class="q-page-title">机厅与系统</h1>
    <p class="q-group-label">机厅信息</p>
    <div class="q-rows is-framed">
      <PlayerVenuePicker v-if="venueDirectory?.venues?.length" :directory="venueDirectory" :current="currentVenue || venue"
        :open="venuePickerOpen" :disabled="disabled" mode="row" @toggle="emit('toggle-venue')" @select="emit('select-venue', $event)" />
      <div v-else-if="venueDirectory?.venues" class="q-r">
        <span>当前机厅</span><b>当前没有可用的机厅</b>
      </div>
      <div v-else class="q-r"><span>机厅名称</span><b>{{ venue?.name || '未命名机厅' }}</b></div>
      <div v-if="venueDetails?.city" class="q-r"><span>城市</span><b>{{ venueDetails.city }}</b></div>
      <div v-if="venueDetails?.description" class="q-r q-r-multiline"><span>机厅简介</span><b>{{ venueDetails.description }}</b></div>
      <div v-if="closesAt" class="q-r"><span>今日闭店</span><b>{{ closesAt }}</b></div>
      <div class="q-r"><span>机台</span><b>{{ machineCount }} 台</b></div>
      <div class="q-r"><span>现场终端</span><b><DotText :text="lastReport ? `${terminalStatus}·最后上报 ${lastReport}` : terminalStatus" /></b></div>
      <div class="q-r"><span>机厅 ID</span><b>{{ venue?.code || '尚未分配' }}</b></div>
    </div>

    <p class="q-group-label">版本信息</p>
    <p v-if="caption" class="q-hint" style="margin: 0 0 6px">{{ caption }}</p>
    <div v-if="loading && !hasVersions" class="q-card q-center" aria-live="polite">
      <div class="q-spinner"></div>
      <p>正在读取版本信息</p>
    </div>
    <template v-else>
      <p v-if="error" class="q-hint is-warn" role="status">
        {{ hasVersions ? '更新失败，以下为上次读取的结果。' : '暂时无法读取版本信息，请稍后重试。' }}
      </p>
      <div class="q-rows is-framed">
        <template v-for="row in rows" :key="row.key">
          <button class="q-r q-r-button" type="button" :aria-expanded="openRow === row.key" @click="toggle(row)">
            <span>{{ row.name }}</span>
            <b>{{ currentVersion(row) }}<i class="q-vtag" :class="[`is-${row.tone}`, { 'is-under': currentVersion(row) }]">{{ row.statusLabel }}</i></b>
            <ChevronDown class="q-r-chev" :class="{ 'is-open': openRow === row.key }" :size="16" aria-hidden="true" />
          </button>
          <div v-if="openRow === row.key" class="q-r-more">
            <div v-for="[label, value] in row.lines" :key="label" class="q-r-line"><span>{{ label }}</span><b>{{ value }}</b></div>
            <p v-if="row.notice">{{ row.notice }}</p>
            <button v-if="row.refresh" class="q-secondary" type="button" @click="emit('reload-page')">刷新页面</button>
            <a v-if="row.key === 'mobile' && mobileDownloadUrl" class="q-secondary" :href="mobileDownloadUrl" download>下载安卓移动端</a>
          </div>
        </template>
      </div>
      <p class="q-hint">点按各项可查看详情，移动端安装包也可在其中下载。</p>
      <button v-if="error" class="q-secondary" style="margin-top: 12px" type="button" :disabled="loading" @click="emit('reload')">重新获取</button>
    </template>

    <template v-if="installOffered || fromHomeScreen">
      <p class="q-group-label">这台设备</p>
      <div class="q-rows is-framed">
        <button v-if="installOffered" class="q-r q-r-action" type="button" @click="emit('install')">
          <span>添加到主屏幕<small>从主屏幕打开，断网时也能打开页面。</small></span>
          <ChevronRight class="q-r-chev" :size="16" aria-hidden="true" />
        </button>
        <button v-if="fromHomeScreen" class="q-r q-r-action" type="button" @click="emit('reload-page')">
          <span>刷新页面</span>
          <ChevronRight class="q-r-chev" :size="16" aria-hidden="true" />
        </button>
      </div>
    </template>
  </div>
</template>
