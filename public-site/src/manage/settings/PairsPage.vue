<script setup>
// 一对机台 (ManagementPairsPage): the switch and the pairs, saved on their own. Hidden in 设置 where
// the terminal does not report the setting; the page then says so.
import DotText from '../../queue/DotText.vue'
import { computed, onBeforeUnmount, ref, watch } from 'vue'
import BarButton from '../components/BarButton.vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import NoticeBox from '../components/NoticeBox.vue'
import RowGroup from '../components/RowGroup.vue'
import SwitchRow from '../components/SwitchRow.vue'
import { canOperate, closeSheet, isPending, state } from '../store.js'
import AddPairSheet from './AddPairSheet.vue'
import SettingsActionRow from './SettingsActionRow.vue'
import SettingsKeyValueRow from './SettingsKeyValueRow.vue'
import SettingsLockNotice from './SettingsLockNotice.vue'
import { validMachinePairs } from './settingsDraft.js'
import {
  SETTINGS_PENDING_KEY, closeSettingsSheet, copyOf, openSettingsSheet, rememberPageCloser, rememberSettingsBase, sameValue,
  settingsAccess, settingsSheet, submitSettingsPart
} from './settingsTab.js'

const overview = computed(() => state.overview)
const saved = computed(() => overview.value.terminalSettings.pairedMachineQueue)
const access = computed(() => settingsAccess(overview.value))
const editable = computed(() => access.value.can(access.value.capabilities.pairedMachineQueueEdit) && canOperate())
const pending = computed(() => isPending(SETTINGS_PENDING_KEY))

function validSavedIn(from) {
  const paired = from.terminalSettings.pairedMachineQueue
  return paired ? { ...paired, pairs: validMachinePairs(paired.pairs, from.machines) } : null
}

const draft = ref(copyOf(validSavedIn(overview.value) ?? saved.value))
const base = rememberSettingsBase(
  (from) => Boolean(draft.value) && !sameValue(draft.value, validSavedIn(from)),
  (latest) => {
    const valid = validSavedIn(latest)
    if (valid) draft.value = copyOf(valid)
  }
)
// A terminal that starts reporting the setting while the page is open: the draft starts then.
watch(saved, (value) => {
  if (value && !draft.value) draft.value = copyOf(validSavedIn(overview.value) ?? value)
})
const machines = computed(() => base.value.machines)
const validSaved = computed(() => validSavedIn(base.value) ?? saved.value)
const close = rememberPageCloser()
const byStableId = computed(() => new Map(machines.value.filter((machine) => machine.stableId != null).map((machine) => [machine.stableId, machine])))
const available = computed(() => {
  const paired = new Set((draft.value?.pairs ?? []).flat())
  return machines.value.filter((machine) => machine.stableId != null && !paired.has(machine.stableId))
})
const adding = computed(() => settingsSheet()?.name === 'addPair')

onBeforeUnmount(closeSettingsSheet)

function pairName([first, second]) {
  return `${byStableId.value.get(first)?.name ?? ''} 与 ${byStableId.value.get(second)?.name ?? ''}`
}

function removePair(index) {
  draft.value = { ...draft.value, pairs: draft.value.pairs.filter((_, position) => position !== index) }
}

function addPair(first, second) {
  closeSheet()
  // Adding a pair is the reason to have the setting on.
  draft.value = { ...draft.value, enabled: true, pairs: [...draft.value.pairs, [first, second]] }
}

function save() {
  const sent = copyOf(draft.value)
  submitSettingsPart(
    { operation: '保存一对机台', subject: overview.value.venueName, success: '一对机台的设置已更新。' },
    '管理端更新一对机台',
    (current) => ({ ...current, pairedMachineQueue: sent }),
    { onDone: close, basedOn: base.value }
  )
}
</script>

<template>
  <FullPage v-if="!saved || !draft" title="一对机台">
    <NoticeBox text="当前终端版本不支持这项设置。" tone="warning" />
  </FullPage>
  <FullPage v-else title="一对机台">
    <SettingsLockNotice :access="access" :capability="access.capabilities.pairedMachineQueueEdit" />
    <RowGroup :top="14">
      <SwitchRow title="允许系统在一对机台之间安排登记" description="开启后，玩家可以允许系统在一对机台之间安排自己的登记。"
        :checked="draft.enabled" :enabled="editable" @change="draft = { ...draft, enabled: $event }" />
    </RowGroup>
    <RowGroup :top="14">
      <SettingsKeyValueRow v-if="!draft.pairs.length" label="尚未添加一对机台。" />
      <div v-for="(pair, index) in draft.pairs" :key="pair.join(':')" class="s-pair">
        <span class="s-pair-name"><DotText :text="pairName(pair)" /></span>
        <button v-if="editable" type="button" class="s-pair-remove" @click="removePair(index)">移除</button>
      </div>
      <SettingsActionRow text="添加一对机台" :enabled="editable && available.length >= 2" @click="openSettingsSheet('addPair')" />
    </RowGroup>
    <FieldHelp v-if="editable && available.length < 2" text="当前没有两台尚未设为一对的机台。" />
    <template #bottom>
      <BarButton text="保存" :enabled="editable && !pending && !sameValue(draft, validSaved)" @click="save" />
    </template>
  </FullPage>

  <AddPairSheet v-if="saved && draft && adding" :machines="available" @close="closeSheet" @add="addPair" />
</template>

<style scoped>
.s-pair { display: flex; align-items: center; min-height: 52px; padding: 0 4px 0 14px; }
.s-pair-name { flex: 1; font-size: 12.9px; color: var(--text); }
.s-pair-remove { min-height: 44px; padding: 0 10px; border-radius: 10px; font-size: 12.9px; color: var(--blue); }
</style>
