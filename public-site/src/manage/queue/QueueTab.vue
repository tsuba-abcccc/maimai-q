<script setup>
// The tab 排队登记 (ManagementQueueTab; plan docs/plans/management-redesign-2026-12.md, 二 排队状态,
// mockup m_queue; A1 and B2 of management-additions): the venue and its terminal, the operations
// waiting for the terminal, the notices, and the machine cards drawn as the player app draws
// them. A registration, a position or a machine opens its own sheet (QueueSheetHost);
// 创建登记 and 调整等待顺序 are full pages. From 900 px the cards stand in two columns (B2).
// The 30-second refresh runs in store.js, for every tab; pulling the page
// down (PullRefresh in the shell) reads at once.
import { computed, ref } from 'vue'
import HeaderButton from '../components/HeaderButton.vue'
import OfflineNotice from '../components/OfflineNotice.vue'
import TabHeader from '../components/TabHeader.vue'
import PendingCommandsRow from '../commands/PendingCommandsRow.vue'
import { canOperate, fail, open, state } from '../store.js'
import { isWide } from '../wide.js'
import QueueGroupSwitcher from './QueueGroupSwitcher.vue'
import QueueMachineCard from './QueueMachineCard.vue'
import QueueNotices from './QueueNotices.vue'
import QueueVenueLines from './QueueVenueLines.vue'
import { createRegistrationReason, registrationNames } from './queueTab.js'

const overview = computed(() => state.overview)
// The current time, renewed every 15 seconds: enough for 已游玩 N 分钟 (rememberManagementQueueClock).
const nowMillis = computed(() => Math.floor(state.now / 15000) * 15000)
const selectedGroupId = ref(null)

const createReason = computed(() => (overview.value ? createRegistrationReason(overview.value) : ''))
const createEnabled = computed(() => Boolean(overview.value) && !createReason.value && canOperate())

function onCreate() {
  if (!overview.value || !canOperate()) return
  if (!createReason.value) open({ kind: 'createRegistration' })
  else fail(createReason.value, '暂不能加入排队')
}

const groups = computed(() => {
  const current = overview.value
  if (!current) return []
  return current.terminalSettings.machineGroups.filter((group) => current.machines.some((machine) => machine.groupId === group.id))
})
const groupId = computed(() => {
  const ids = groups.value.map((group) => group.id)
  if (selectedGroupId.value && ids.includes(selectedGroupId.value)) return selectedGroupId.value
  const defaultId = overview.value?.terminalSettings.defaultMachineGroupId
  if (defaultId && ids.includes(defaultId)) return defaultId
  return ids[0] ?? null
})
const machines = computed(() => {
  const all = overview.value?.machines || []
  return groups.value.length > 1 ? all.filter((machine) => machine.groupId === groupId.value) : all
})
const names = computed(() => (overview.value ? registrationNames(overview.value) : {}))

const emptyText = computed(() => {
  if (state.loading) return '正在读取'
  // Without pulling on a wide screen, the sentence of the narrow app less 下拉可重新读取.
  return isWide.value ? '暂时无法读取排队状态。' : '暂时无法读取排队状态，下拉可重新读取。'
})
</script>

<template>
  <div class="q-tab">
    <TabHeader title="排队登记">
      <HeaderButton text="加入排队" icon="join-queue" secondary :enabled="createEnabled" @click="onCreate" />
    </TabHeader>
    <p v-if="!overview" class="q-tab-empty">{{ emptyText }}</p>
    <template v-else>
      <QueueVenueLines :overview="overview" :server-unreachable="state.serverUnreachable" />
      <OfflineNotice />
      <!-- A1 of management-additions: operations waiting for the terminal. -->
      <PendingCommandsRow />
      <QueueNotices :overview="overview" :now-millis="nowMillis" :server-unreachable="state.serverUnreachable" />
      <QueueGroupSwitcher v-if="groups.length > 1" :groups="groups" :selected-id="groupId" :machines="overview.machines"
        @select="selectedGroupId = $event" />
      <div class="q-tab-cards">
        <QueueMachineCard v-for="machine in machines" :key="machine.id" :overview="overview" :machine="machine"
          :now-millis="nowMillis" :names="names" />
      </div>
    </template>
  </div>
</template>

<style scoped>
.q-tab { padding-bottom: 24px; }
.q-tab-empty { margin: 0; padding-top: 40px; font-size: 12.04px; line-height: 20px; color: var(--text3); text-align: center; }
/* B2: the machine cards side by side, two columns 16 apart. */
@media (min-width: 900px) {
  .q-tab-cards { display: grid; grid-template-columns: 1fr 1fr; gap: 16px; align-items: start; }
}
</style>
