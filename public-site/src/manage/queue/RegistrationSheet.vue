<script setup>
// The registration sheet (ManagementRegistrationSheet): the registration menu and every step it
// leads to (修改登记昵称, 认领, 查看日志, 延后游玩, 更改游玩偏好, 转至, 移除, 未到场, 撤回, 补入)
// inside the same sheet, each confirmation ending in 取消 and 确认 with the operation's icon, as
// the terminal's dialogs (2026-12-22). The registration is looked up anew on every refresh and followed to
// another machine; a registration that is gone, or a step that no longer applies, says that the
// queue changed, once and for good, instead of closing under the operator's finger.
// sheet = { kind: 'registration', machineId, registrationId }.
import { computed, ref, watch } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import ResultList from '../components/ResultList.vue'
import SheetActions from '../components/SheetActions.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import { canOperate, joinDetail, open } from '../store.js'
import { preferenceLabel } from './queueTab.js'
import QueueSheetChanged from './QueueSheetChanged.vue'
import { claimPreference, fixedPartner } from './queueSheets.js'
import { removalReminder } from './queueTexts.js'
import { registrationPositionName } from './queueTab.js'
import MoveContent from './flows/MoveContent.vue'
import NoShowChoices from './flows/NoShowChoices.vue'
import PostponeChoices from './flows/PostponeChoices.vue'
import PreferenceContent from './flows/PreferenceContent.vue'
import QueueProfileChooser from './flows/QueueProfileChooser.vue'
import RegistrationLog from './flows/RegistrationLog.vue'
import TransferContent from './flows/TransferContent.vue'
import ClaimPreferenceChoice from './registration/ClaimPreferenceChoice.vue'
import RegistrationMenu from './registration/RegistrationMenu.vue'
import RemovalNoShowPanel from './registration/RemovalNoShowPanel.vue'
import RenameContent from './registration/RenameContent.vue'
import { registrationRules, registrationStepAllowed } from './registration/registrationRules.js'

const props = defineProps({
  sheet: { type: Object, required: true },
  scope: { type: Object, required: true }
})

// Looked up anew on every refresh; a registration moved to another machine is followed there.
const found = computed(() => {
  for (const machine of props.scope.overview?.machines || []) {
    const registration = [...machine.playing, ...machine.waiting].find((item) => item.registrationId === props.sheet.registrationId)
    if (registration) return { machine, registration }
  }
  return null
})
const machine = computed(() => found.value?.machine || null)
const registration = computed(() => found.value?.registration || null)
const playing = computed(() => registration.value?.position === 'PLAYING')
const index = computed(() => {
  if (!found.value || playing.value) return null
  const position = machine.value.waitingPositions
    .find((item) => item.registrations.some((entry) => entry.registrationId === registration.value.registrationId))
  return position ? position.index : null
})

/** The step shown: { kind: 'menu' | 'rename' | 'claim' | 'claimConfirm' (profileId) | 'log' | 'postpone' | 'postponeConfirm' (action) | 'preference' | 'transfer' | 'remove' | 'noShow' | 'noShowConfirm' (resolution) | 'withdraw' | 'moveIntoPlaying' }. */
const chosen = ref({ kind: 'menu' })
// The folded band stays open when the operator comes back from one of its operations.
const bandOpen = ref(null)
// Where the registration stood when a step was chosen: a step chosen for the playing position or
// for one machine is not carried out once the registration is elsewhere; nor one that no longer
// applies (a stopped machine, a registration that is no longer next). The sheet then says that
// the queue changed (the terminal's showStalePositionActionNotApplied).
const place = computed(() => (machine.value ? `${machine.value.id}:${playing.value}` : null))
const chosenAt = ref(null)
const changed = ref(false)

const rules = computed(() => (found.value ? registrationRules(props.scope, machine.value, registration.value, index.value) : null))
const stale = computed(() => {
  if (changed.value || !found.value) return true
  const step = chosen.value
  if (step.kind === 'menu') return false
  return chosenAt.value !== place.value || !registrationStepAllowed(rules.value, step, props.scope, registration.value)
})
watch(stale, (value) => { if (value) changed.value = true }, { immediate: true })

// Without a network every operation is unavailable (plan 二): the sheet closes, as it cannot be opened then.
watch(() => canOperate(), (ok) => { if (!ok) props.scope.close() }, { immediate: true })

// Named as the terminal's home screen names it (with the previews of a pair counted).
const positionName = computed(() => (found.value ? registrationPositionName(props.scope.overview, machine.value, registration.value) : ''))
const subject = computed(() => joinDetail(registration.value?.displayId, positionName.value))
// A fixed pair is reported together, as at the terminal (openRegistrationNoShow): settling a
// no-show acts on both registrations, so both are listed and both are sent.
const noShowRegistrations = computed(() => {
  if (!found.value) return []
  const all = [...machine.value.playing, ...machine.value.waiting]
  const partner = fixedPartner(registration.value, all)
  if (!partner) return [registration.value]
  return all.filter((item) => item.registrationId === registration.value.registrationId || item.registrationId === partner.registrationId)
})
const noShowSubject = computed(() => (noShowRegistrations.value.length > 1
  ? joinDetail(noShowRegistrations.value.map((item) => item.displayId).join('、'), positionName.value)
  : subject.value))

function choose(step) {
  if (step.kind === 'reorder') {
    props.scope.close()
    open({ kind: 'reorder', machineId: machine.value.id })
    return
  }
  chosenAt.value = place.value
  chosen.value = step
}
function go(kind, extra = {}) {
  chosen.value = { kind, ...extra }
}
const toMenu = () => go('menu')

// 认领: as the terminal, no preference is sent unless the profile's default differs, and then it
// asks first; a machine for one sends 单人游玩. A preference sent dissolves a fixed pair even when
// it is the same, so it is never sent idly.
const claimProfile = computed(() => (chosen.value.kind === 'claimConfirm'
  ? props.scope.overview.profiles.find((profile) => profile.id === chosen.value.profileId) || null
  : null))
watch(() => chosen.value.kind === 'claimConfirm' && !claimProfile.value, (missing) => { if (missing) go('claim') })
const claimDecision = computed(() => (claimProfile.value
  ? claimPreference(machine.value.capacity, registration.value, claimProfile.value.defaultPreference)
  : null))
const claimPartner = computed(() => (found.value
  ? fixedPartner(registration.value, [...machine.value.playing, ...machine.value.waiting])
  : null))
function claim(preference) {
  props.scope.send(
    {
      action: 'CLAIM_WITH_PLAYER_PROFILE',
      machine: machine.value,
      registrationIds: [registration.value.registrationId],
      profileId: claimProfile.value.id,
      preference,
      reason: '管理端关联临时登记与玩家资料'
    },
    '认领临时登记',
    subject.value
  )
}

// A fixed pair dissolved by the removal: its other registration, and what stays with it (the
// terminal's result rows).
const removalPartner = computed(() => (found.value
  ? fixedPartner(registration.value, (props.scope.overview?.machines || []).flatMap((item) => [...item.playing, ...item.waiting]))
  : null))
function remainingPartnerOutcome(partner) {
  if (partner.deferredOnce) return '仍将暂缓一次，下一次轮到后自动解除'
  if (partner.skipsOneTurn) return '仍将轮空一次，下一次轮到时移至队尾'
  if (partner.temporarilyAway) return '仍为暂时离开，保留此前的轮空次数和共同轮空的次数，返回后需要手动取消'
  return null
}
const removalRows = computed(() => {
  const partner = removalPartner.value
  if (!partner) return []
  const name = registration.value.displayId
  const kept = remainingPartnerOutcome(partner)
  return [
    { icon: 'remove-registration', iconColor: 'var(--red)', name, outcomes: [{ text: '从队列中移除', color: 'var(--red)' }] },
    {
      icon: 'dissolve-pair',
      name: partner.displayId,
      outcomes: [
        { text: `解除与“${name}”的固定组合` },
        { text: '留在原位置，本次游玩偏好改为“允许他人加入”' },
        ...(kept ? [{ text: kept, color: 'var(--absence)' }] : [])
      ]
    }
  ]
})

function remove() {
  props.scope.send(
    { action: 'REMOVE_REGISTRATIONS', machine: machine.value, registrationIds: [registration.value.registrationId], reason: '管理端移除登记' },
    '移除登记',
    subject.value
  )
}
</script>

<template>
  <QueueSheetChanged v-if="stale" :scope="scope" />
  <AppSheet v-else :label="registration.displayId" @close="scope.close()">
    <RegistrationMenu v-if="chosen.kind === 'menu'" v-model:band-open="bandOpen" :scope="scope" :machine="machine"
      :registration="registration" :index="index" :rules="rules" @step="choose" />

    <RenameContent v-else-if="chosen.kind === 'rename'" :scope="scope" :machine="machine" :registration="registration"
      :position-name="positionName" @back="toMenu" />

    <template v-else-if="chosen.kind === 'claim'">
      <SheetTitle title="认领临时登记" />
      <SheetText :text="`选择用于认领“${registration.displayId}”的玩家资料。`" />
      <div class="m-sheet-line"></div>
      <QueueProfileChooser :scope="scope" @pick="(profile) => go('claimConfirm', { profileId: profile.id })" />
      <SheetTextButton text="返回" @click="toMenu" />
    </template>

    <template v-else-if="chosen.kind === 'claimConfirm'">
      <template v-if="claimProfile">
        <ClaimPreferenceChoice v-if="claimDecision.kind === 'ask'" :profile="claimProfile" :registration="registration"
          :profile-preference="claimDecision.profilePreference" :partner="claimPartner"
          @keep="claim(null)" @use-default="claim(claimDecision.profilePreference)" @back="go('claim')" />
        <template v-else>
          <!-- As the terminal's confirmation (ClaimConfirmScreen), in one column. -->
          <SheetTitle title="认领临时登记" />
          <SheetText text="认领后，当前位置和等待顺序不会改变。" />
          <div class="m-sheet-line"></div>
          <ResultList :rows="[
            { place: `认领的登记：${registration.displayId}` },
            { place: `认领后昵称：${claimProfile.nickname}` },
            { place: `本次游玩偏好：${registration.fixedPair ? '与朋友共同游玩' : preferenceLabel(registration.preference)}` }
          ]" />
          <p v-if="claimProfile.defaultPreference === 'ASK_EVERY_TIME'" class="m-dialog-note">这份资料设为每次询问。认领后，本次将保留这份登记的游玩偏好。</p>
          <SheetActions cancel-text="返回" @cancel="go('claim')" @confirm="claim(claimDecision.kind === 'solo' ? 'SOLO' : null)" />
        </template>
      </template>
    </template>

    <RegistrationLog v-else-if="chosen.kind === 'log'" :scope="scope" :registration="registration" @back="toMenu" />

    <PostponeChoices v-else-if="chosen.kind === 'postpone'" :scope="scope" :machine="machine" :registration="registration"
      :banner-subject="subject" @back="toMenu" />

    <PreferenceContent v-else-if="chosen.kind === 'preference'" :scope="scope" :machine="machine" :registration="registration"
      :banner-subject="subject" @back="toMenu" />

    <TransferContent v-else-if="chosen.kind === 'transfer'" :scope="scope" :machine="machine" :registrations="[registration]"
      :banner-subject="subject" @cancel="toMenu" />

    <template v-else-if="chosen.kind === 'remove'">
      <SheetTitle title="移除这份登记？" icon="remove-registration" />
      <SheetText :text="`确认后将移除“${registration.displayId}”的登记。玩家如需继续游玩，须重新加入排队。`" />
      <div class="m-sheet-line"></div>
      <p class="m-warning">{{ removalReminder(noShowRegistrations.length > 1) }}</p>
      <RemovalNoShowPanel :scope="scope" :machine="machine" :registrations="noShowRegistrations" @no-show="go('noShow')" />
      <template v-if="removalRows.length">
        <p class="m-dialog-heading">确认后的变化</p>
        <ResultList :rows="removalRows" />
      </template>
      <SheetActions danger icon="remove-registration" @cancel="toMenu" @confirm="remove" />
    </template>

    <NoShowChoices v-else-if="chosen.kind === 'noShow'" :scope="scope" :machine="machine" :registrations="noShowRegistrations"
      :playing="playing" :banner-subject="noShowSubject" @cancel="toMenu" />

    <MoveContent v-else-if="['withdraw', 'moveIntoPlaying'].includes(chosen.kind)" :key="chosen.kind" :scope="scope"
      :machine="machine" :registrations="[registration]" :kind="chosen.kind" :banner-subject="subject" @cancel="toMenu" />
  </AppSheet>
</template>
