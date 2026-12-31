<script setup>
// 设置 (ManagementSettingsTab; mockups m_settings, C1, B4): 现场终端 first, then 登记排队, 机台,
// 管理端 and 版本信息. The web console has no 连接 (it signs in on its own page); its 管理端 group
// has 通知, 添加到主屏幕 (not when opened from the home screen) and 退出登录 instead (B4). On
// wide screens the list stands in the middle (B2, B3).
import { computed, onActivated, onDeactivated, ref, watch } from 'vue'
import ManagedQueueSettings from './ManagedQueueSettings.vue'
import DetailRow from '../components/DetailRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import { rememberVersionList, versionsSummary } from './settingsTab.js'
import Spinner from '../components/Spinner.vue'
import OfflineNotice from '../components/OfflineNotice.vue'
import TabHeader from '../components/TabHeader.vue'
import { isStandalone } from '../pwa.js'
import { open, signOut, state } from '../store.js'
import { forgetNotifications, loadNotifications, notificationSummary } from './notifications.js'
import TerminalSettingsGroup from './TerminalSettingsGroup.vue'
const overview = computed(() => state.overview)
const versions = rememberVersionList()
const standalone = isStandalone()

// What the app reads each time the tab is composed: the version list, and here the notifications.
const active = ref(false)
onActivated(() => { active.value = true })
onDeactivated(() => { active.value = false })
watch(() => active.value && !state.pages.length && state.session === 'signedIn', (shown) => {
  if (!shown) return
  versions.read()
  loadNotifications()
})

const policyValue = computed(() => {
  const policy = overview.value.terminalPolicy
  if (!policy.supported) return ''
  return policy.managementAppBound ? '已接管' : '未接管'
})

function settingsPage(section) {
  open({ kind: 'settings', section })
}

async function leave() {
  // Where it could not sign out, the banner says so and the notifications stay.
  if (await signOut()) forgetNotifications()
}
</script>

<template>
  <div class="s-tab">
    <TabHeader title="设置" />
    <OfflineNotice />
    <template v-if="state.instance && !state.testSessionId">
      <SectionLabel text="机厅" />
      <RowGroup><DetailRow label="机厅管理" @click="open({kind:'venues'})" /></RowGroup>
      <p v-if="state.unsynced" class="m-page-note">现场终端尚未同步。首次同步后可在这里调整设置。</p>
    </template>
    <template v-if="!overview">
      <div v-if="state.loading" class="s-loading"><Spinner :size="40" /></div>
      <!-- Without data only what concerns this device and its sign-in can be looked at. -->
      <SectionLabel text="管理端" />
      <RowGroup>
        <DetailRow label="通知" :value="notificationSummary" @click="open({ kind: 'notifications' })" />
        <DetailRow v-if="!standalone" label="添加到主屏幕" @click="open({ kind: 'install' })" />
        <DetailRow label="退出登录" @click="leave" />
      </RowGroup>
    </template>
    <template v-else>
      <!-- C1 of management-additions: 现场终端 comes first; takeover does not concern it. -->
      <TerminalSettingsGroup :overview="overview" />
      <ManagedQueueSettings />
      <SectionLabel text="管理端" />
      <RowGroup>
        <DetailRow label="由管理端接管的设置" :value="policyValue" @click="settingsPage('policy')" />
        <DetailRow label="管理权限" @click="settingsPage('capabilities')" />
        <DetailRow label="通知" :value="notificationSummary" @click="open({ kind: 'notifications' })" />
        <DetailRow v-if="!standalone" label="添加到主屏幕" @click="open({ kind: 'install' })" />
        <DetailRow label="退出登录" @click="leave" />
      </RowGroup>

      <SectionLabel text="版本信息" />
      <RowGroup>
        <DetailRow label="各端版本" :value="versionsSummary(versions.result.value?.list ?? null)" @click="settingsPage('versions')" />
      </RowGroup>
    </template>
  </div>

</template>

<style scoped>
.s-loading { display: flex; justify-content: center; padding-top: 48px; color: var(--blue); }
@media (min-width: 900px) {
  .s-tab { max-width: 760px; margin: 0 auto; }
}
</style>
