<script setup>
// A full page of 设置 ({ kind: 'settings', section, itemId }; ManagementSettingsSectionPage):
// [section] is businessHours, machines (with [itemId] a machine's letter, or 'new'), groups,
// pairs, policy, capabilities, versions, terminalStatus, terminalNames, terminalSize,
// playerQueueActions or playerQueueActionsBlocked (玩家操作现场队列, 1.4.0). On wide screens the
// page stands in the middle (B2, B3).
import { computed } from 'vue'
import FullPage from '../components/FullPage.vue'
import PageNote from '../components/PageNote.vue'
import Spinner from '../components/Spinner.vue'
import { state } from '../store.js'
import BusinessHoursPage from './BusinessHoursPage.vue'
import CapabilitiesPage from './CapabilitiesPage.vue'
import GroupsPage from './GroupsPage.vue'
import MachinePage from './MachinePage.vue'
import MachinesPage from './MachinesPage.vue'
import PairsPage from './PairsPage.vue'
import PlayerQueueActionsBlockedPage from './PlayerQueueActionsBlockedPage.vue'
import PlayerQueueActionsPage from './PlayerQueueActionsPage.vue'
import PolicyPage from './PolicyPage.vue'
import TerminalNamesPage from './TerminalNamesPage.vue'
import TerminalSizePage from './TerminalSizePage.vue'
import TerminalStatusPage from './TerminalStatusPage.vue'
import VersionsPage from './VersionsPage.vue'

const props = defineProps({ page: { type: Object, default: null } })

const SECTIONS = {
  businessHours: BusinessHoursPage,
  machines: MachinesPage,
  groups: GroupsPage,
  pairs: PairsPage,
  capabilities: CapabilitiesPage,
  versions: VersionsPage,
  terminalStatus: TerminalStatusPage,
  terminalNames: TerminalNamesPage,
  terminalSize: TerminalSizePage,
  playerQueueActions: PlayerQueueActionsPage,
  playerQueueActionsBlocked: PlayerQueueActionsBlockedPage
}

const section = computed(() => props.page?.section ?? null)
const itemId = computed(() => props.page?.itemId ?? null)
/** Everything but 各端版本 needs the venue's data. */
const waiting = computed(() => !state.overview && section.value !== 'versions')
const component = computed(() => SECTIONS[section.value] || null)
</script>

<template>
  <div class="s-settings-page">
    <FullPage v-if="waiting" title="">
      <div class="s-wait">
        <span v-if="state.loading" class="s-wait-spinner"><Spinner :size="40" /></span>
        <PageNote v-else text="暂时无法连接服务端。" centred />
      </div>
    </FullPage>
    <MachinePage v-else-if="section === 'machines' && itemId != null" :key="itemId" :item-id="String(itemId)" />
    <PolicyPage v-else-if="section === 'policy'" :key="itemId" :rules="itemId === 'rules'" />
    <component :is="component" v-else-if="component" />
    <FullPage v-else title="" />
  </div>
</template>

<style scoped>
.s-wait { display: flex; justify-content: center; padding-top: 80px; }
.s-wait-spinner { color: var(--blue); }
@media (min-width: 900px) {
  .s-settings-page :deep(.m-page-wrap) { margin-left: auto; margin-right: auto; }
  .s-settings-page :deep(.m-bottom-bar > *) { margin-left: auto; margin-right: auto; }
}
</style>
