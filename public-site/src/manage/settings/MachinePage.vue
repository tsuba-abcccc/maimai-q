<script setup>
// A machine's page, or 添加机台 (ManagementMachinePage; mockup m_machine_edit): its remark,
// capacity, game and planned rounds saved on their own; 停止使用 / 恢复正常使用 as their own command;
import { withoutMachine } from './settingsDraft.js'
import { computed, onBeforeUnmount, ref } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import BarButton from '../components/BarButton.vue'
import DetailRow from '../components/DetailRow.vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import Icon from '../components/Icon.vue'
import InputField from '../components/InputField.vue'
import PageNote from '../components/PageNote.vue'
import RadioRow from '../components/RadioRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetActions from '../components/SheetActions.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import SwitchRow from '../components/SwitchRow.vue'
import {
  GAME_TYPES, MAX_GAME_VERSION_CHARACTERS, MAX_MACHINE_SERVER_CHARACTERS, MAX_MACHINE_TYPE_CHARACTERS,
  MAX_PLANNED_ROUND_MINUTES, MIN_PLANNED_ROUND_MINUTES, SERVERS
} from '../model.js'
import { canOperate, closeSheet, isPending, state } from '../store.js'
import SettingsActionRow from './SettingsActionRow.vue'
import SettingsKeyValueRow from './SettingsKeyValueRow.vue'
import SettingsLockNotice from './SettingsLockNotice.vue'
import StopMachineSheet from './StopMachineSheet.vue'
import {
  CLOSE_REGISTRATION_FIRST, NEW_MACHINE_ITEM, brokenPairPartner, gameTypeValue, gameVersionValue, limitMachineRemarkLength,
  limitSettingsCodePoints, machineGameTypeLabel, machineLetterName, machineServerLabel, newManagementMachine,
  sendMachineStatus, serverValue, stopReasonText, supportsServerConfiguration
} from './settingsMachines.js'
import {
  SETTINGS_PENDING_KEY, closeSettingsSheet, copyOf, openSettingsSheet, rememberPageCloser, rememberSettingsBase, sameValue,
  settingsAccess, settingsSheet, showKept, submitSettingsPart
} from './settingsTab.js'

const props = defineProps({ itemId: { type: String, required: true } })

const overview = computed(() => state.overview)
const adding = props.itemId === NEW_MACHINE_ITEM
// The machine as the page opened it: a new one is made once, with the next letter.
const original = adding
  ? newManagementMachine(overview.value)
  : overview.value.machines.find((machine) => machine.id === props.itemId) || null
const live = computed(() => (adding || !original ? null : overview.value.machines.find((machine) => machine.id === original.id && machine.stableId === original.stableId) || null))
const access = computed(() => settingsAccess(overview.value))
const editable = computed(() => access.value.can(access.value.capabilities.machineConfigurationEdit) && canOperate())
const behaviourEditable = computed(() => editable.value && !overview.value.registrationOpen)
const pending = computed(() => isPending(SETTINGS_PENDING_KEY))
const configuration = ref(original ? copyOf(original.configuration) : null)

function savedIn(from) {
  if (adding || !original) return null
  return from.machines.find((machine) => machine.id === original.id)?.configuration ?? null
}

function trimmed() {
  return { ...configuration.value, remark: configuration.value.remark.trim() }
}

const base = rememberSettingsBase(
  (from) => Boolean(original) && (adding || !sameValue(trimmed(), savedIn(from))),
  (latest) => {
    const saved = savedIn(latest)
    if (saved) configuration.value = copyOf(saved)
  }
)
const close = rememberPageCloser()
const name = original ? machineLetterName(original) : ''
const changed = computed(() => adding || !sameValue(trimmed(), savedIn(base.value) ?? original.configuration))
const sheet = computed(() => settingsSheet()?.name ?? null)
const statusEditable = computed(() => Boolean(live.value) && access.value.can(access.value.capabilities.machineStatusEdit) &&
  !isPending(live.value.id) && canOperate())
const canRemove = computed(() => live.value && overview.value.machines.length > 1)
const removalText = computed(() => {
  const machine = live.value
  if (!machine) return ''
  const shifted = overview.value.machines.some(m => m.id > machine.id)
  const paired = overview.value.terminalSettings.pairedMachineQueue?.pairs.some(pair => pair.includes(machine.stableId))
  return (shifted ? '后续机台的编号将依次前移，机台详情、分组和运行状态保持不变。' : '这台机台将从当前配置中移除。') +
    (paired ? '这台机台的配对将解除。' : '')
})
const deleteReason = computed(() => {
  if (overview.value.registrationOpen) return CLOSE_REGISTRATION_FIRST
  if (live.value?.registrationCount > 0) return '请先移除这台机台的登记。'
  if (live.value && !live.value.operational) return '请先恢复正常使用这台机台，再删除。'
  return null
})
const partner = computed(() => (original ? brokenPairPartner(overview.value, original, configuration.value.capacity) : null))
const minuteRows = computed(() => (configuration.value?.capacity === 2
  ? [['单人游玩', 'soloRoundMinutes'], ['两人共同游玩', 'sharedRoundMinutes']]
  : [['单人游玩', 'soloRoundMinutes']]))

onBeforeUnmount(closeSettingsSheet)

function set(change) {
  configuration.value = { ...configuration.value, ...change }
}

function openIfEditable(name) {
  if (editable.value) openSettingsSheet(name)
}

function chooseGameType(type) {
  // As the terminal: a game type without servers clears the server.
  const servers = supportsServerConfiguration(type)
  set({
    gameType: type,
    server: servers ? configuration.value.server : 'HIDDEN',
    customServer: servers ? configuration.value.customServer : ''
  })
}

function setVersion(value) {
  const version = limitSettingsCodePoints(value, MAX_GAME_VERSION_CHARACTERS)
  set({ gameVersion: version, showGameVersion: configuration.value.showGameVersion && Boolean(version.trim()) })
}

function save() {
  const saved = trimmed()
  const from = original
  submitSettingsPart(
    {
      operation: adding ? '添加机台' : '修改机台',
      subject: name,
      success: adding ? `已添加${name}。` : `${name}的设置已更新。`
    },
    adding ? '管理端添加机台' : '管理端修改机台',
    (draft) => ({
      ...draft,
      machines: draft.machines.some((machine) => machine.id === from.id)
        ? draft.machines.map((machine) => (machine.id === from.id ? { ...machine, configuration: saved } : machine))
        : [...draft.machines, { ...from, groupId: draft.defaultMachineGroupId, configuration: saved }]
    }),
    { keys: [from.id], onDone: close, basedOn: base.value }
  )
}

function resume() {
  const machine = live.value
  closeSheet()
  if (machine) sendMachineStatus(machine, true, null, null)
}

function remove() {
  const machine = live.value
  closeSheet()
  if (!machine || !canRemove.value || !editable.value || pending.value || deleteReason.value) return
  submitSettingsPart(
    { operation: '删除机台', subject: name, success: `已删除${name}。` },
    '管理端删除机台',
    (draft) => ({ ...draft, machines: withoutMachine(draft.machines, machine) }),
    { keys: [machine.id], onDone: close }
  )
}
</script>

<template>
  <FullPage v-if="!original || (!adding && !live)" title="">
    <PageNote text="这台机台已不在当前配置中。" centred class="s-gone" />
  </FullPage>
  <FullPage v-else :title="adding ? '添加机台' : name"
    :subtitle="overview.registrationOpen ? '关闭登记排队后才能修改游玩容量和计划游玩时间。' : null">
    <SettingsLockNotice :access="access" :capability="access.capabilities.machineConfigurationEdit" />
    <SectionLabel text="机台备注" />
    <InputField :model-value="configuration.remark" :placeholder="name" label="机台备注" :enabled="editable"
      :error="!configuration.remark.trim()"
      @update:model-value="set({ remark: limitMachineRemarkLength($event) })"
      @input="showKept($event, configuration.remark)" @compositionend="showKept($event, configuration.remark)" />

    <SectionLabel text="游玩容量" />
    <!-- 游玩容量 as the mockup's segmented cells: the chosen one blue on light blue, with a tick. -->
    <div class="s-cells" :class="{ 'is-off': !behaviourEditable }" role="radiogroup" aria-label="游玩容量">
      <button v-for="capacity in [1, 2]" :key="capacity" type="button" class="s-cell" :class="{ 'is-on': capacity === configuration.capacity }"
        role="radio" :aria-checked="capacity === configuration.capacity ? 'true' : 'false'"
        :disabled="!behaviourEditable || capacity === configuration.capacity" @click="set({ capacity })">
        <Icon v-if="capacity === configuration.capacity" name="check" :size="16" />{{ capacity }} 人
      </button>
    </div>
    <FieldHelp v-if="configuration.capacity === 1" text="这台机台仅能容纳一人游玩，登记会统一使用“单人游玩”。玩家资料中的默认游玩偏好不会改变。" />
    <!-- A pair needs the same capacity on both machines; saving a different one ends the pair. -->
    <FieldHelp v-if="partner" error
      :text="`保存后将取消${name}与${machineLetterName(partner)}这一对机台：两台机台的游玩容量不同，不能设为一对机台。`" />

    <SectionLabel text="游戏" />
    <RowGroup>
      <DetailRow label="游戏类型" :value="gameTypeValue(configuration)" @click="openIfEditable('gameType')" />
      <DetailRow v-if="supportsServerConfiguration(configuration.gameType)" label="游戏服务器" :value="serverValue(configuration)"
        @click="openIfEditable('server')" />
      <DetailRow label="游戏版本" :value="gameVersionValue(configuration)" @click="openIfEditable('version')" />
    </RowGroup>

    <SectionLabel text="计划游玩时间" />
    <RowGroup>
      <div v-for="[label, key] in minuteRows" :key="key" class="s-minutes">
        <span class="s-minutes-label">{{ label }}</span>
        <button type="button" class="s-step" :disabled="!behaviourEditable || configuration[key] <= MIN_PLANNED_ROUND_MINUTES"
          :aria-label="`${label} −`" @click="set({ [key]: configuration[key] - 1 })"><span>−</span></button>
        <span class="s-minutes-value" :class="{ 'is-off': !behaviourEditable }">{{ configuration[key] }} 分钟</span>
        <button type="button" class="s-step" :disabled="!behaviourEditable || configuration[key] >= MAX_PLANNED_ROUND_MINUTES"
          :aria-label="`${label} +`" @click="set({ [key]: configuration[key] + 1 })"><span>+</span></button>
      </div>
    </RowGroup>

    <template v-if="live">
      <SectionLabel text="使用状态" />
      <RowGroup>
        <SettingsActionRow v-if="live.operational" text="停止使用" danger :enabled="statusEditable" @click="openSettingsSheet('stop')" />
        <template v-else>
          <SettingsKeyValueRow label="停止原因" :value="stopReasonText(live.stopReason, live.stopReasonDetail)" value-color="var(--warn)" />
          <SettingsActionRow text="恢复正常使用" :enabled="statusEditable" @click="openSettingsSheet('resume')" />
        </template>
      </RowGroup>
      <template v-if="canRemove">
        <RowGroup :top="18">
          <SettingsActionRow text="删除机台" danger centred :enabled="editable && !pending && deleteReason === null"
            @click="openSettingsSheet('delete')" />
        </RowGroup>
        <FieldHelp v-if="editable && deleteReason" :text="deleteReason" />
      </template>
    </template>

    <template #bottom>
      <BarButton text="保存" :enabled="editable && !pending && changed && Boolean(configuration.remark.trim()) &&
        (!adding || !overview.registrationOpen)" @click="save" />
    </template>
  </FullPage>

  <template v-if="original && (adding || live)">
    <AppSheet v-if="sheet === 'gameType'" @close="closeSheet">
      <SheetTitle title="游戏类型" />
      <RowGroup :top="14" style="--m-divider-inset: 48px">
        <RadioRow v-for="type in GAME_TYPES" :key="type" :selected="configuration.gameType === type" :title="machineGameTypeLabel(type)"
          @click="chooseGameType(type)" />
      </RowGroup>
      <template v-if="configuration.gameType === 'OTHER'">
        <SectionLabel text="自定义游戏类型" />
        <InputField :model-value="configuration.customGameType" placeholder="其他" label="自定义游戏类型"
          @update:model-value="set({ customGameType: limitSettingsCodePoints($event, MAX_MACHINE_TYPE_CHARACTERS) })"
          @input="showKept($event, configuration.customGameType)" @compositionend="showKept($event, configuration.customGameType)" />
      </template>
      <div class="s-sheet-gap"></div>
      <SheetTextButton text="关闭" @click="closeSheet" />
    </AppSheet>
    <AppSheet v-else-if="sheet === 'server'" @close="closeSheet">
      <SheetTitle title="游戏服务器" />
      <RowGroup :top="14" style="--m-divider-inset: 48px">
        <RadioRow v-for="server in SERVERS" :key="server" :selected="configuration.server === server" :title="machineServerLabel(server)"
          @click="set({ server })" />
      </RowGroup>
      <template v-if="configuration.server === 'OTHER'">
        <SectionLabel text="自定义游戏服务器" />
        <InputField :model-value="configuration.customServer" placeholder="其他" label="自定义游戏服务器"
          @update:model-value="set({ customServer: limitSettingsCodePoints($event, MAX_MACHINE_SERVER_CHARACTERS) })"
          @input="showKept($event, configuration.customServer)" @compositionend="showKept($event, configuration.customServer)" />
      </template>
      <div class="s-sheet-gap"></div>
      <SheetTextButton text="关闭" @click="closeSheet" />
    </AppSheet>
    <AppSheet v-else-if="sheet === 'version'" @close="closeSheet">
      <SheetTitle title="游戏版本" />
      <InputField :model-value="configuration.gameVersion" placeholder="未填写" label="游戏版本"
        @update:model-value="setVersion" @input="showKept($event, configuration.gameVersion)"
        @compositionend="showKept($event, configuration.gameVersion)" />
      <RowGroup :top="14">
        <SwitchRow title="在机台详情中显示游戏版本" :checked="configuration.showGameVersion" :enabled="Boolean(configuration.gameVersion.trim())"
          :description="configuration.gameVersion.trim() ? '关闭后，仍保留填写的版本，不会向玩家显示。' : '填写游戏版本后可以开启显示。'"
          @change="set({ showGameVersion: $event })" />
      </RowGroup>
      <div class="s-sheet-gap"></div>
      <SheetTextButton text="关闭" @click="closeSheet" />
    </AppSheet>
    <StopMachineSheet v-else-if="sheet === 'stop' && live" :machine="live" @close="closeSheet" />
    <AppSheet v-else-if="sheet === 'resume' && live" @close="closeSheet">
      <SheetTitle :title="`恢复正常使用 ${live.name}？`" />
      <SheetText text="恢复后，现场终端会保留这台机台的排队登记。该机台的游玩计时和待签到计时会从头开始。" />
      <SheetActions @confirm="resume" @cancel="closeSheet" />
    </AppSheet>
    <AppSheet v-else-if="sheet === 'delete' && live" @close="closeSheet">
      <SheetTitle :title="`删除 ${live.name}？`" />
      <SheetText :text="removalText" />
      <SheetActions confirm-text="删除机台" danger @confirm="remove" @cancel="closeSheet" />
    </AppSheet>
  </template>
</template>

<style scoped>
.s-gone { margin-top: 80px; }
.s-cells {
  display: flex; height: 56px; margin-top: 10px; border-radius: 14px; overflow: hidden; background: var(--card);
  box-shadow: inset 0 0 0 1px var(--sep);
}
.s-cells.is-off { opacity: .55; }
.s-cell {
  position: relative; flex: 1; display: flex; align-items: center; justify-content: center; gap: 6px; height: 100%;
  font-size: 12.9px; color: var(--text); background: var(--card);
}
.s-cell + .s-cell::before { content: ""; position: absolute; left: 0; top: 12px; bottom: 12px; width: 1px; background: var(--hair); }
.s-cell.is-on { background: var(--soft); color: var(--blue); font-weight: 600; }
.s-cell:disabled { cursor: default; }
.s-minutes { display: flex; align-items: center; min-height: 52px; padding: 0 8px 0 14px; }
.s-minutes-label { flex: 1; font-size: 12.9px; color: var(--text); }
.s-minutes-value { padding: 0 8px; font-size: 12.9px; color: var(--text); }
.s-minutes-value.is-off { color: var(--text3); }
.s-step { width: 44px; height: 44px; border-radius: 50%; display: flex; align-items: center; justify-content: center; flex: none; }
.s-step span {
  width: 30px; height: 30px; border-radius: 50%; display: flex; align-items: center; justify-content: center;
  box-shadow: inset 0 0 0 1px var(--sep); color: var(--blue); font-size: 14.62px; font-weight: 500; line-height: 1;
}
.s-step:disabled span { box-shadow: inset 0 0 0 1px var(--hair); color: var(--text3); }
.s-sheet-gap { height: 8px; }
</style>
