<script setup>
// 设置 (ManagementSettingsTab; mockups m_settings, C1, B4): 现场终端 first, then 登记排队, 机台,
// 管理端 and 版本信息. The web console has no 连接 (it signs in on its own page); its 管理端 group
// has 通知, 添加到主屏幕 (not when opened from the home screen) and 退出登录 instead (B4). On
// wide screens the list stands in the middle (B2, B3).
import { computed, onActivated, onDeactivated, ref, watch } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import DetailRow from '../components/DetailRow.vue'
import NoticeBox from '../components/NoticeBox.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetActions from '../components/SheetActions.vue'
import SheetText from '../components/SheetText.vue'
import SheetTitle from '../components/SheetTitle.vue'
import Spinner from '../components/Spinner.vue'
import SwitchRow from '../components/SwitchRow.vue'
import OfflineNotice from '../components/OfflineNotice.vue'
import TabHeader from '../components/TabHeader.vue'
import { isStandalone } from '../pwa.js'
import { canOperate, closeSheet, isPending, open, signOut, state } from '../store.js'
import { forgetNotifications, loadNotifications, notificationSummary } from './notifications.js'
import SettingsPlainSwitchRow from './SettingsPlainSwitchRow.vue'
import TerminalSettingsGroup from './TerminalSettingsGroup.vue'
import { PLAYER_QUEUE_ACTIONS_TITLE, playerQueueActionsSummary } from './playerQueueActions.js'
import {
  REGISTRATION_KEY, SETTINGS_PENDING_KEY, businessHoursSummary, machinesSummary, openSettingsSheet, pairsSummary,
  rememberVersionList, sendRegistrationOpen, settingsAccess, settingsSheet, submitSettingsPart, versionsSummary
} from './settingsTab.js'

const overview = computed(() => state.overview)
const access = computed(() => (overview.value ? settingsAccess(overview.value) : null))
const settings = computed(() => overview.value?.terminalSettings ?? null)
const registrationTarget = ref(null)
const previewTarget = ref(null)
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

const registrationPending = computed(() => isPending(REGISTRATION_KEY))
const hasRegistrations = computed(() => overview.value.machines.some((machine) => machine.registrationCount > 0))
const registrationOpen = computed(() => (registrationPending.value && registrationTarget.value !== null
  ? registrationTarget.value
  : overview.value.registrationOpen))
const settingsPending = computed(() => isPending(SETTINGS_PENDING_KEY))
const previewShown = computed(() => (settingsPending.value && previewTarget.value !== null
  ? previewTarget.value
  : settings.value.showCommonPlayPreview))
const confirmingClose = computed(() => settingsSheet()?.name === 'closeRegistration')
const policyValue = computed(() => {
  const policy = overview.value.terminalPolicy
  if (!policy.supported) return ''
  return policy.managementAppBound ? '已接管' : '未接管'
})

function changeRegistration(openIt) {
  if (openIt) {
    registrationTarget.value = true
    sendRegistrationOpen(true)
  } else {
    openSettingsSheet('closeRegistration')
  }
}

function confirmClose() {
  closeSheet()
  registrationTarget.value = false
  sendRegistrationOpen(false)
}

function changePreview(shown) {
  previewTarget.value = shown
  submitSettingsPart(
    {
      operation: shown ? '开启共同游玩预览' : '关闭共同游玩预览',
      subject: overview.value.venueName,
      success: shown ? '共同游玩预览已开启。' : '共同游玩预览已关闭。'
    },
    shown ? '管理端开启共同游玩预览' : '管理端关闭共同游玩预览',
    (draft) => ({ ...draft, showCommonPlayPreview: shown })
  )
}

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
      <NoticeBox v-if="access.lockReason" :text="access.lockReason" tone="warning" />

      <SectionLabel text="登记排队" />
      <RowGroup>
        <SwitchRow title="开启登记排队" :checked="registrationOpen"
          :description="registrationOpen ? '关闭登记排队时，所有机台的登记都将移除。' : '登记排队已关闭，开启后将开始新的空队列。'"
          :enabled="access.can(access.capabilities.registrationControl) && !registrationPending && canOperate()"
          @change="changeRegistration" />
        <DetailRow label="营业时间" :value="businessHoursSummary(settings.businessHours)" @click="settingsPage('businessHours')" />
        <!-- 玩家操作现场队列 (1.4.0, M1): kept by the server; hidden where it does not have it. -->
        <DetailRow v-if="overview.playerQueueActions" :label="PLAYER_QUEUE_ACTIONS_TITLE"
          :value="playerQueueActionsSummary(overview.playerQueueActions)" @click="settingsPage('playerQueueActions')" />
        <SettingsPlainSwitchRow title="共同游玩预览" :checked="previewShown"
          :enabled="access.can(access.capabilities.commonPlayPreviewEdit) && !settingsPending && canOperate()"
          @change="changePreview" />
      </RowGroup>

      <SectionLabel text="机台" />
      <RowGroup>
        <DetailRow label="机台" :value="machinesSummary(overview.machines)" @click="settingsPage('machines')" />
        <DetailRow label="机台分组" :value="`${Math.max(settings.machineGroups.length, 1)} 个分组`" @click="settingsPage('groups')" />
        <!-- Hidden where the terminal does not report the setting. -->
        <DetailRow v-if="settings.pairedMachineQueue" label="一对机台" :value="pairsSummary(settings.pairedMachineQueue, overview.machines)"
          @click="settingsPage('pairs')" />
      </RowGroup>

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

  <AppSheet v-if="confirmingClose && overview" @close="closeSheet">
    <SheetTitle title="关闭登记排队？" />
    <SheetText :text="hasRegistrations
      ? '现场终端将移除所有机台的登记。之后开启登记排队时，将开始新的空队列。此操作需要现场终端在线。'
      : '当前没有登记。之后开启登记排队时，将开始新的空队列。此操作需要现场终端在线。'" />
    <SheetActions :confirm-text="hasRegistrations ? '清空并关闭登记排队' : '关闭登记排队'" danger @confirm="confirmClose" @cancel="closeSheet" />
  </AppSheet>
</template>

<style scoped>
.s-loading { display: flex; justify-content: center; padding-top: 48px; color: var(--blue); }
@media (min-width: 900px) {
  .s-tab { max-width: 760px; margin: 0 auto; }
}
</style>
