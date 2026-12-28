<script setup>
// 机厅与终端名称 (C3; ManagementTerminalNamesPage): saved on its own, as the other settings pages.
import { computed, ref } from 'vue'
import BarButton from '../components/BarButton.vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import InputField from '../components/InputField.vue'
import SectionLabel from '../components/SectionLabel.vue'
import * as api from '../api.js'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { canOperate, isPending, state, track } from '../store.js'
import { limitCodePoints } from '../queue/queueTab.js'
import { withoutControlCharacters } from './settingsMachines.js'
import { rememberPageCloser, showKept } from './settingsTab.js'
import { NAMES_KEY, NAME_LIMIT, TERMINAL_NAME_LIMIT, validName } from './settingsTerminal.js'

const overview = computed(() => state.overview)
const savedVenue = computed(() => overview.value.terminalStatus?.venueName ?? overview.value.venueName)
const savedTerminal = computed(() => overview.value.terminalStatus?.terminalName ?? overview.value.terminalName ?? '')
const venue = ref(savedVenue.value)
const terminal = ref(savedTerminal.value)
const pending = computed(() => isPending(NAMES_KEY))
const close = rememberPageCloser()
// Only the name that changed is checked and sent (功能审查后的调整): a saved name the terminal
// took before the limits were known is left as it is.
const venueChanged = computed(() => venue.value.trim() !== savedVenue.value.trim())
const terminalChanged = computed(() => terminal.value.trim() !== savedTerminal.value.trim())
const validVenue = computed(() => (venueChanged.value ? validName(venue.value, NAME_LIMIT) : savedVenue.value.trim()))
const validTerminal = computed(() => (terminalChanged.value ? validName(terminal.value, TERMINAL_NAME_LIMIT) : savedTerminal.value.trim()))
const changed = computed(() => venueChanged.value || terminalChanged.value)
// Saving the names needs a terminal that carries it out (VENUE_NAMES_EDIT).
const terminalUpdated = computed(() => overview.value.capabilities?.venueNamesEdit === true)
const limit = (value, max = NAME_LIMIT) => limitCodePoints(withoutControlCharacters(value), max)

function save() {
  const newVenue = validVenue.value
  const newTerminal = validTerminal.value
  if (newVenue == null || newTerminal == null || !changed.value || pending.value) return
  track({ operation: '保存机厅与终端名称', subject: newVenue, success: '机厅与终端名称已修改。' }, [NAMES_KEY], close,
    () => api.updateTerminalNames({
      venueName: venueChanged.value ? newVenue : null,
      terminalName: terminalChanged.value ? newTerminal : null
    }))
}
</script>

<template>
  <FullPage title="机厅与终端名称">
    <SectionLabel text="机厅名称" />
    <InputField :model-value="venue" label="机厅名称" :error="validVenue == null"
      @update:model-value="venue = limit($event)" @input="showKept($event, venue)" @compositionend="showKept($event, venue)" />
    <SectionLabel text="终端名称" />
    <InputField :model-value="terminal" label="终端名称" :error="validTerminal == null"
      @update:model-value="terminal = limit($event, TERMINAL_NAME_LIMIT)" @input="showKept($event, terminal)" @compositionend="showKept($event, terminal)" />
    <FieldHelp v-if="validVenue == null || validTerminal == null" text="请填写机厅名称和终端名称。" error />
    <FieldHelp v-else-if="!terminalUpdated" :text="TERMINAL_NOT_UPDATED" error />
    <FieldHelp v-else text="终端名称仅在管理端和终端状态中显示，用于区分设备。" />
    <template #bottom>
      <BarButton text="保存" :enabled="!pending && validVenue != null && validTerminal != null && changed && terminalUpdated && canOperate()" @click="save" />
    </template>
  </FullPage>
</template>
