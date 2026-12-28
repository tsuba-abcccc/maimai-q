<script setup>
// 创建登记 第 2 步 确认 (CreateStepConfirm). [profileId] null: a temporary registration, whose
// name is typed here. 保存为默认游玩偏好 changes the profile after the terminal has created the
// registration (a chain of two commands under one banner).
import DotText from '../../queue/DotText.vue'
import { computed, nextTick, ref } from 'vue'
import Avatar from '../components/Avatar.vue'
import BarButton from '../components/BarButton.vue'
import FieldHelp from '../components/FieldHelp.vue'
import FullPage from '../components/FullPage.vue'
import InputField from '../components/InputField.vue'
import PageNote from '../components/PageNote.vue'
import ChoiceList from '../components/ChoiceList.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import TickRow from '../components/TickRow.vue'
import { back, canOperate, joinDetail, queueActionSuccess, sendChain, state, terminalStep } from '../store.js'
import { newRegistrationWait } from './machineSheets.js'
import GenderMark from '../../queue/GenderMark.vue'
import { REGISTRATION_NAME_LIMIT } from './queueSheets.js'
import { PAIRED_MACHINE_ARRANGEMENT_HINT, pairedMachineArrangementLabel } from './queueTexts.js'
import { limitCodePoints, preferenceLabel } from './queueTab.js'
import { createBlockedReason, createMachineReason, createNameTaken, profileRegistered, saveDefaultStep } from './createRegistration.js'

const props = defineProps({ profileId: { type: String, default: null } })

const overview = computed(() => state.overview)
const profile = computed(() => (props.profileId ? overview.value.profiles.find((item) => item.id === props.profileId) || null : null))

const available = (machine) => machine.operational && machine.registrationCount < 20
const startMachines = (state.overview?.machines || []).filter(available)
const machineId = ref(startMachines.length === 1 ? startMachines[0].id : null)
const choice = ref(null)
const saveDefault = ref(false)
const paired = ref(false)
const name = ref('')
// Set by the first tap: a second tap before the page closes sends nothing.
const sending = ref(false)

const machine = computed(() => overview.value.machines.find((item) => item.id === machineId.value) || null)
const singlePlayer = computed(() => machine.value?.capacity === 1)
const asks = computed(() => !profile.value || profile.value.defaultPreference === 'ASK_EVERY_TIME')
const pairedName = computed(() => {
  const id = machine.value?.pairedMachineId
  if (!id) return null
  return overview.value.machines.find((item) => item.id === id)?.name || `机台 ${id}`
})
const offersPaired = computed(() => Boolean(profile.value) && pairedName.value !== null)
const taken = computed(() => !profile.value && createNameTaken(overview.value, name.value))
const preference = computed(() => {
  if (singlePlayer.value) return 'SOLO'
  if (asks.value) return choice.value
  return profile.value.defaultPreference
})
const blockedReason = computed(() => createBlockedReason(overview.value, profile.value, name.value, machineId.value, preference.value))

function onName(value) {
  // Control characters dropped, at most 18 characters, as the terminal keeps a name.
  name.value = value
  const cleaned = limitCodePoints(value.replace(/[\u0000-\u001f\u007f-\u009f]/g, ''), REGISTRATION_NAME_LIMIT)
  if (cleaned !== value) nextTick(() => { name.value = cleaned })
}

function chooseMachine(candidate) {
  machineId.value = candidate.id
  paired.value = false
}

/** Closes 创建登记, both its steps. */
function closeCreate() {
  while (state.pages.length && state.pages[state.pages.length - 1].kind === 'createRegistration') back()
}

function submit() {
  if (sending.value || !canOperate()) return
  // Checked again against the newest queue: the machine may have stopped or filled up, or the
  // player joined, since the page last drew.
  const latest = state.overview
  if (!latest) return
  const chosen = profile.value
  const choicePreference = preference.value
  if (createBlockedReason(latest, chosen, name.value, machineId.value, choicePreference)) return
  const target = latest.machines.find((item) => item.id === machineId.value)
  if (!target) return
  sending.value = true
  const displayName = chosen ? chosen.nickname : name.value.trim()
  const savesDefault = Boolean(chosen) && asks.value && !singlePlayer.value && saveDefault.value && Boolean(choicePreference)
  const request = {
    action: chosen ? 'ADD_PROFILE_REGISTRATION' : 'ADD_TEMPORARY_REGISTRATION',
    machine: target,
    profileId: chosen ? chosen.id : null,
    displayId: chosen ? null : displayName,
    preference: choicePreference,
    alsoQueuesAtPairedMachine: offersPaired.value ? paired.value : null,
    reason: '管理端创建登记'
  }
  // Titled 已在 左侧·机台 A 创建…, the machine named as in the banner's detail.
  const subject = joinDetail(displayName, target.name)
  if (savesDefault) {
    // 保存为默认游玩偏好 after the terminal has created the registration and the server holds the
    // profile as the terminal used it (its use is counted). The green banner names what the
    // operator chose, 创建登记, as a whole.
    sendChain('加入排队', subject, [target.id, chosen.id], [
      terminalStep(request, '加入排队', (before, now) => profileRegistered(before, now, chosen.id)),
      saveDefaultStep(chosen.id, choicePreference)
    ], { success: queueActionSuccess(request) })
  } else {
    sendChain('加入排队', subject, [target.id], [terminalStep(request, '加入排队', null)])
  }
  closeCreate()
}

/** A machine's line, as the terminal's: its wait for a new registration. */
function machineDescription(candidate) {
  if (candidate.registrationCount === 0) return '当前没有登记，可以直接开始。'
  const wait = newRegistrationWait(candidate)
  if (wait === '很快可以游玩') return '新登记很快可以游玩。'
  if (wait === '暂时无法估算') return '新登记预计等待时间暂时无法估算。'
  return `新登记预计等待${wait}。`
}
</script>

<template>
  <!-- The chosen profile was deleted meanwhile: said so, never turned into a temporary registration under another name. -->
  <!-- As the terminal's two pages: both named 加入排队, no steps (maintainer 2026-12-22). -->
  <FullPage v-if="profileId && !profile" title="加入排队" icon="join-queue">
    <PageNote text="玩家资料已不存在。" centred style="margin-top: 60px" />
  </FullPage>
  <FullPage v-else title="加入排队" icon="join-queue">
    <div v-if="profile" class="q-cf-card">
      <Avatar :profile="profile" :size="44" />
      <div class="q-cf-card-text">
        <div class="q-cf-name">
          <span class="q-cf-name-text">{{ profile.nickname }}</span>
          <GenderMark :gender="profile.gender" />
        </div>
        <div class="q-cf-detail">
          <DotText :text="joinDetail(profile.publicPlayerId ? `玩家编号 ${profile.publicPlayerId}` : '', `默认游玩偏好：${preferenceLabel(profile.defaultPreference)}`)" />
        </div>
      </div>
      <button type="button" class="q-cf-change" @click="back()">更换</button>
    </div>
    <template v-else>
      <SectionLabel text="本次排队使用的昵称" />
      <InputField :model-value="name" placeholder="例如：Rin" :error="taken" autofocus label="本次排队使用的昵称"
        @update:model-value="onName" />
      <FieldHelp :text="taken ? '这个昵称已有一份有效登记。' : '最多 18 个字符，不能与其他登记的昵称重复。'" :error="taken" />
    </template>

    <!-- The terminal's confirm page (JoinConfirmScreen): one radio everywhere, the sections headed as there. -->
    <SectionLabel text="机台" />
    <ChoiceList :choices="overview.machines.map((candidate) => ({
      key: candidate.id,
      title: candidate.name,
      description: createMachineReason(candidate) ?? machineDescription(candidate),
      enabled: createMachineReason(candidate) === null,
      reason: createMachineReason(candidate),
      machine: candidate
    }))" :selected="machineId" @select="(choice) => chooseMachine(choice.machine)" />

    <SectionLabel text="本次游玩偏好" />
    <template v-if="singlePlayer">
      <PageNote style="margin-top: 10px" text="本次将使用“单人游玩”。" />
      <PageNote style="margin-top: 4px"
        :text="`${machine ? machine.name : '所选机台'} 仅能容纳一人游玩。${profile ? '玩家资料中的默认游玩偏好不会改变。' : ''}`" />
    </template>
    <template v-else-if="asks">
      <ChoiceList :choices="[
        { key: 'SOLO', title: '单人游玩', description: '这份登记将独自占用一个等待位置。' },
        { key: 'OPEN_TO_JOIN', title: '允许他人加入', description: '与其他允许他人加入的登记组成共同游玩，通常可以缩短等待时间；每轮最多两人。' }
      ]" :selected="choice" @select="(item) => { choice = item.key }" />
      <RowGroup v-if="profile && overview.capabilities.profileEditAll" :top="12">
        <TickRow :checked="saveDefault" title="将本次选择保存为默认游玩偏好，以后不再询问。" @toggle="saveDefault = !saveDefault" />
      </RowGroup>
    </template>
    <template v-else>
      <PageNote :text="`本次将使用“${preferenceLabel(profile.defaultPreference)}”。`" color="var(--text)" style="margin-top: 10px" />
      <PageNote text="这是玩家资料中的默认游玩偏好；加入排队以后，可以在登记详情中更改游玩偏好。" style="margin-top: 4px" />
    </template>

    <RowGroup v-if="offersPaired" :top="12">
      <TickRow :checked="paired" named :title="pairedMachineArrangementLabel(pairedName)" :description="PAIRED_MACHINE_ARRANGEMENT_HINT"
        @toggle="paired = !paired" />
    </RowGroup>

    <template #bottom>
      <div>
        <!-- As the terminal's footer: why the button is grey, in amber, before it. -->
        <p v-if="blockedReason" class="q-cf-reason"><DotText :text="blockedReason" /></p>
        <BarButton text="加入排队" icon="join-queue" :enabled="!blockedReason && !sending && canOperate()" @click="submit" />
      </div>
    </template>
  </FullPage>
</template>

<style scoped>
.q-cf-card {
  display: flex; align-items: center; gap: 12px; margin-top: 16px; padding: 12px 14px; border-radius: 14px; background: #fff;
  box-shadow: inset 0 0 0 1px var(--sep);
}
.q-cf-card-text { flex: 1; min-width: 0; }
.q-cf-name { display: flex; align-items: baseline; font-size: 14.62px; font-weight: 600; line-height: 22px; color: var(--text); }
.q-cf-name-text { min-width: 0; white-space: nowrap; overflow: hidden; text-overflow: ellipsis; }
.q-cf-detail { font-size: 10.32px; color: var(--text2); line-height: 18px; margin-top: 2px; }
.q-cf-change { flex: none; padding: 8px; border-radius: 8px; color: var(--blue); font-size: 12.04px; font-weight: 500; }
.q-cf-reason { margin: 0 0 8px 4px; font-size: 12.04px; line-height: 20px; color: var(--warn); }
</style>
