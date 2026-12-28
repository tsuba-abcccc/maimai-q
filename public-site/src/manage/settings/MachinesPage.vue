<script setup>
// 机台 (ManagementMachinesPage): the machines, each opening its page, and 添加机台.
import { computed } from 'vue'
import DetailRow from '../components/DetailRow.vue'
import FullPage from '../components/FullPage.vue'
import NoticeBox from '../components/NoticeBox.vue'
import RowGroup from '../components/RowGroup.vue'
import { MACHINE_IDS } from '../model.js'
import { canOperate, isPending, open, state } from '../store.js'
import SettingsActionRow from './SettingsActionRow.vue'
import SettingsLockNotice from './SettingsLockNotice.vue'
import { CLOSE_REGISTRATION_FIRST, NEW_MACHINE_ITEM } from './settingsMachines.js'
import { SETTINGS_PENDING_KEY, settingsAccess } from './settingsTab.js'

const overview = computed(() => state.overview)
const access = computed(() => settingsAccess(overview.value))
const editable = computed(() => access.value.can(access.value.capabilities.machineConfigurationEdit) && canOperate())
const canAdd = computed(() => editable.value && !overview.value.registrationOpen &&
  overview.value.machines.length < MACHINE_IDS.length && !isPending(SETTINGS_PENDING_KEY))
</script>

<template>
  <FullPage title="机台" subtitle="机台编号始终从 A 开始连续排列，最多支持到 J。">
    <SettingsLockNotice :access="access" :capability="access.capabilities.machineConfigurationEdit" />
    <NoticeBox v-if="overview.registrationOpen" :text="CLOSE_REGISTRATION_FIRST" tone="warning" />
    <RowGroup :top="14">
      <DetailRow v-for="machine in overview.machines" :key="machine.id" :label="machine.name"
        :value="machine.operational ? `${machine.configuration.capacity} 人` : '已停止使用'"
        @click="open({ kind: 'settings', section: 'machines', itemId: machine.id })" />
      <SettingsActionRow text="添加机台" :enabled="canAdd" @click="open({ kind: 'settings', section: 'machines', itemId: NEW_MACHINE_ITEM })" />
    </RowGroup>
  </FullPage>
</template>
