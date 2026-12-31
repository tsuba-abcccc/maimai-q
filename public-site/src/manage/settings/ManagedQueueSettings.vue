<script setup>
import { computed, ref } from 'vue'
import { canOperate, closeSheet, isPending, open, state } from '../store.js'
import AppSheet from '../components/AppSheet.vue'
import DetailRow from '../components/DetailRow.vue'
import NoticeBox from '../components/NoticeBox.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetActions from '../components/SheetActions.vue'
import SheetText from '../components/SheetText.vue'
import SheetTitle from '../components/SheetTitle.vue'
import SwitchRow from '../components/SwitchRow.vue'
import SettingsPlainSwitchRow from './SettingsPlainSwitchRow.vue'
import { PLAYER_QUEUE_ACTIONS_TITLE, playerQueueActionsSummary } from './playerQueueActions.js'
import {
  REGISTRATION_KEY, SETTINGS_PENDING_KEY, businessHoursSummary, machinesSummary, openSettingsSheet, pairsSummary,
  sendRegistrationOpen, settingsAccess, settingsSheet, submitSettingsPart
} from './settingsTab.js'

const props = defineProps({ takeover: Boolean })
const overview = computed(() => state.overview)
const access = computed(() => (overview.value ? settingsAccess(overview.value) : null))
const settings = computed(() => overview.value?.terminalSettings ?? null)
const registrationTarget = ref(null)
const previewTarget = ref(null)
const registrationPending = computed(() => isPending(REGISTRATION_KEY))
const hasRegistrations = computed(() => overview.value.machines.some((machine) => machine.registrationCount > 0))
const registrationOpen = computed(() => (registrationPending.value && registrationTarget.value !== null
  ? registrationTarget.value
  : overview.value.registrationOpen))
const settingsPending = computed(() => isPending(SETTINGS_PENDING_KEY))
const previewShown = computed(() => (settingsPending.value && previewTarget.value !== null
  ? previewTarget.value
  : settings.value.showCommonPlayPreview))
const confirmingClose = computed(() => settingsSheet()?.name === (props.takeover ? 'closeManagedRegistration' : 'closeRegistration'))
function changeRegistration(openIt) {
  if (openIt) {
    registrationTarget.value = true
    sendRegistrationOpen(true)
  } else {
    openSettingsSheet(props.takeover ? 'closeManagedRegistration' : 'closeRegistration')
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
</script>

<template>
  <NoticeBox v-if="access.lockReason" :text="access.lockReason" tone="warning" />

  <SectionLabel text="登记排队" />
  <RowGroup>
    <SwitchRow title="开启登记排队" :checked="registrationOpen"
      :description="registrationOpen ? '关闭登记排队时，所有机台的登记都将移除。' : '登记排队已关闭，开启后将开始新的空队列。'"
      :enabled="access.can(access.capabilities.registrationControl) && !registrationPending && canOperate()"
      @change="changeRegistration" />
    <DetailRow label="营业时间" :value="businessHoursSummary(settings.businessHours)" @click="settingsPage('businessHours')" />
    <!-- 玩家操作现场队列 (1.4.0, M1): kept by the server; hidden where it does not have it. -->
    <DetailRow v-if="!takeover && overview.playerQueueActions" :label="PLAYER_QUEUE_ACTIONS_TITLE"
      :value="playerQueueActionsSummary(overview.playerQueueActions)" @click="settingsPage('playerQueueActions')" />
    <SettingsPlainSwitchRow title="显示共同游玩预览" :checked="previewShown"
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

  <AppSheet v-if="confirmingClose && overview" @close="closeSheet">
    <SheetTitle title="关闭登记排队？" />
    <SheetText :text="hasRegistrations
      ? '现场终端将移除所有机台的登记。之后开启登记排队时，将开始新的空队列。此操作需要现场终端在线。'
      : '当前没有登记。之后开启登记排队时，将开始新的空队列。此操作需要现场终端在线。'" />
    <SheetActions :confirm-text="hasRegistrations ? '清空并关闭登记排队' : '关闭登记排队'" danger @confirm="confirmClose" @cancel="closeSheet" />
  </AppSheet>
</template>
