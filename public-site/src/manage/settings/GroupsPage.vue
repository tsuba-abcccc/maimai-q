<script setup>
// 机台分组 (ManagementGroupsPage): the groups' names, which group each machine is in and the group
// shown first; saved on their own.
import { computed, onBeforeUnmount, ref } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import BarButton from '../components/BarButton.vue'
import DetailRow from '../components/DetailRow.vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import InputField from '../components/InputField.vue'
import NoticeBox from '../components/NoticeBox.vue'
import RadioRow from '../components/RadioRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import { DEFAULT_MACHINE_GROUP_ID, DEFAULT_MACHINE_GROUP_NAME } from '../model.js'
import { canOperate, closeSheet, isPending, state } from '../store.js'
import SettingsActionRow from './SettingsActionRow.vue'
import SettingsLockNotice from './SettingsLockNotice.vue'
import { limitMachineGroupNameLength, newMachineInternalId, pairsAcrossGroups } from './settingsMachines.js'
import {
  SETTINGS_PENDING_KEY, closeSettingsSheet, copyOf, openSettingsSheet, rememberPageCloser, rememberSettingsBase, sameValue,
  settingsAccess, settingsSheet, showKept, submitSettingsPart
} from './settingsTab.js'

const overview = computed(() => state.overview)
const access = computed(() => settingsAccess(overview.value))
const editable = computed(() => access.value.can(access.value.capabilities.machineConfigurationEdit) && canOperate())
const pending = computed(() => isPending(SETTINGS_PENDING_KEY))

function groupsIn(from) {
  const groups = from.terminalSettings.machineGroups
  return groups.length ? groups : [{ id: DEFAULT_MACHINE_GROUP_ID, name: DEFAULT_MACHINE_GROUP_NAME }]
}

function assignmentIn(from) {
  return Object.fromEntries(from.machines.map((machine) => [machine.id, machine.groupId]))
}

const groups = ref(copyOf(groupsIn(overview.value)))
const defaultGroupId = ref(overview.value.terminalSettings.defaultMachineGroupId)
const assignment = ref(assignmentIn(overview.value))
const base = rememberSettingsBase(
  (from) => !sameValue(groups.value, groupsIn(from)) || defaultGroupId.value !== from.terminalSettings.defaultMachineGroupId ||
    from.machines.some((machine) => (assignment.value[machine.id] ?? machine.groupId) !== machine.groupId),
  (latest) => {
    groups.value = copyOf(groupsIn(latest))
    defaultGroupId.value = latest.terminalSettings.defaultMachineGroupId
    assignment.value = assignmentIn(latest)
  }
)
const settings = computed(() => base.value.terminalSettings)
const machines = computed(() => base.value.machines)
const close = rememberPageCloser()

function groupOf(machine) {
  return assignment.value[machine.id] ?? machine.groupId
}

const usedGroups = computed(() => new Set(machines.value.map(groupOf)))
const changed = computed(() => !sameValue(groups.value, settings.value.machineGroups) ||
  defaultGroupId.value !== settings.value.defaultMachineGroupId ||
  machines.value.some((machine) => groupOf(machine) !== machine.groupId))
const groupLimit = computed(() => Math.max(machines.value.length, 1))
const acrossGroups = computed(() => pairsAcrossGroups(overview.value, groupOf))
const shownFirst = computed(() => groups.value.filter((group) => usedGroups.value.has(group.id)))
const sheet = computed(() => settingsSheet())
const choosingFor = computed(() => (sheet.value?.name === 'group'
  ? machines.value.find((machine) => machine.id === sheet.value.machineId) || null
  : null))

onBeforeUnmount(closeSettingsSheet)

function rename(groupId, value) {
  groups.value = groups.value.map((group) => (group.id === groupId ? { ...group, name: limitMachineGroupNameLength(value) } : group))
}

/** The name kept for [groupId] now (the item of the list rendered last may be an older copy). */
function currentName(groupId) {
  return groups.value.find((group) => group.id === groupId)?.name ?? ''
}

function remove(groupId) {
  groups.value = groups.value.filter((group) => group.id !== groupId)
  if (defaultGroupId.value === groupId) defaultGroupId.value = groups.value[0].id
}

function create() {
  groups.value = [...groups.value, { id: newMachineInternalId(), name: `分组 ${groups.value.length + 1}` }]
}

function choose(machine) {
  if (editable.value) openSettingsSheet('group', { machineId: machine.id })
}

function assign(machine, groupId) {
  assignment.value = { ...assignment.value, [machine.id]: groupId }
  closeSheet()
}

function groupName(group) {
  return group.name.trim() ? group.name : `分组 ${groups.value.indexOf(group) + 1}`
}

function save() {
  const sentGroups = copyOf(groups.value)
  const sentDefault = defaultGroupId.value
  const sentAssignment = { ...assignment.value }
  submitSettingsPart(
    { operation: '保存机台分组', subject: overview.value.venueName, success: '机台分组已更新。' },
    '管理端更新机台分组',
    (draft) => ({
      ...draft,
      machineGroups: sentGroups,
      defaultMachineGroupId: sentDefault,
      machines: draft.machines.map((machine) => ({ ...machine, groupId: sentAssignment[machine.id] ?? machine.groupId }))
    }),
    { onDone: close, basedOn: base.value }
  )
}
</script>

<template>
  <FullPage title="机台分组" subtitle="分组只改变首页的分页显示，不改变各机台的独立队列。每台机台属于一个分组；只有一个分组时，首页不显示分组栏。">
    <SettingsLockNotice :access="access" :capability="access.capabilities.machineConfigurationEdit" />
    <template v-for="(group, index) in groups" :key="group.id">
      <SectionLabel :text="`分组 ${index + 1}`"
        :action="editable && groups.length > 1 && !usedGroups.has(group.id) ? '删除' : null" @action="remove(group.id)" />
      <InputField :model-value="group.name" :placeholder="`分组 ${index + 1}`" :label="`分组 ${index + 1}`" :enabled="editable"
        :error="!group.name.trim()" @update:model-value="rename(group.id, $event)"
        @input="showKept($event, currentName(group.id))" @compositionend="showKept($event, currentName(group.id))" />
      <FieldHelp v-if="!usedGroups.has(group.id)" text="这个分组还没有机台。" />
    </template>
    <RowGroup :top="14">
      <SettingsActionRow text="创建分组" :enabled="editable && groups.length < groupLimit" @click="create" />
    </RowGroup>
    <FieldHelp v-if="editable && groups.length >= groupLimit" text="分组数量不能超过机台数量。" />
    <!-- With one group every machine is in it and it is the one shown first. -->
    <template v-if="groups.length > 1">
      <SectionLabel text="机台所属的分组" />
      <RowGroup>
        <DetailRow v-for="machine in machines" :key="machine.id" :label="machine.name"
          :value="groups.find((group) => group.id === groupOf(machine))?.name ?? ''" @click="choose(machine)" />
      </RowGroup>
      <NoticeBox v-for="[first, second] in acrossGroups" :key="`${first.id}-${second.id}`" tone="absence"
        :text="`机台 ${first.id} 和机台 ${second.id} 是一对机台，但分在不同分组。玩家在一个分组的页面上看不到另一机台的队列，建议放在同一分组。`" />
      <template v-if="shownFirst.length > 1">
        <SectionLabel text="默认显示的分组" />
        <RowGroup style="--m-divider-inset: 48px">
          <RadioRow v-for="group in shownFirst" :key="group.id" :selected="defaultGroupId === group.id" :title="groupName(group)"
            :enabled="editable" @click="defaultGroupId = group.id" />
        </RowGroup>
        <FieldHelp text="应用启动或 30 秒无操作后，首页回到默认显示的分组。" />
      </template>
    </template>
    <template #bottom>
      <BarButton text="保存" :enabled="editable && !pending && changed && groups.every((group) => Boolean(group.name.trim()))" @click="save" />
    </template>
  </FullPage>

  <AppSheet v-if="choosingFor" @close="closeSheet">
    <SheetTitle :title="choosingFor.name" />
    <RowGroup :top="14" style="--m-divider-inset: 48px">
      <RadioRow v-for="(group, index) in groups" :key="group.id" :selected="groupOf(choosingFor) === group.id"
        :title="group.name.trim() ? group.name : `分组 ${index + 1}`" @click="assign(choosingFor, group.id)" />
    </RowGroup>
    <div class="s-sheet-gap"></div>
    <SheetTextButton text="取消" @click="closeSheet" />
  </AppSheet>
</template>

<style scoped>
.s-sheet-gap { height: 8px; }
</style>
