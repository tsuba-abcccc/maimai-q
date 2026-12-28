<script setup>
// The position sheet (ManagementPositionSheet): the position menu and every step it leads to
// (转至, 组成 and 解除固定组合 with 与朋友共同游玩, 移除, 推进, 撤回, 补入, 未到场) inside the same
// sheet. The registrations the operator chose are pinned when the sheet opens: every step acts on
// them only. A refresh that puts others at the position shows that the queue changed, once and
// for good, instead of acting on whoever is there now; the same registrations further up or down
// are followed. Every confirmation ends in 取消 and 确认 with the operation's icon, as the terminal's
// dialogs (2026-12-22). sheet = { kind: 'position', machineId, index } (index from 1, null the playing position).
import { computed, ref, watch } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import SheetActions from '../components/SheetActions.vue'
import SheetText from '../components/SheetText.vue'
import SheetTextButton from '../components/SheetTextButton.vue'
import SheetTitle from '../components/SheetTitle.vue'
import TickRow from '../components/TickRow.vue'
import { canOperate, joinDetail } from '../store.js'
import QueueSheetChanged from './QueueSheetChanged.vue'
import { friendCandidates, positionRules, positionStepAllowed } from './positionSheet.js'
import { removalReminder } from './queueTexts.js'
import { pinnedPosition, positionName as namePosition } from './queueTab.js'
import MoveContent from './flows/MoveContent.vue'
import NoShowChoices from './flows/NoShowChoices.vue'
import ReleasePair from './flows/ReleasePair.vue'
import QueueProfileChooser from './flows/QueueProfileChooser.vue'
import TransferContent from './flows/TransferContent.vue'
import FriendMethod from './position/FriendMethod.vue'
import FriendCreate from './position/FriendCreate.vue'
import PairExisting from './position/PairExisting.vue'
import PositionMenu from './position/PositionMenu.vue'
import RemovalNoShowPanel from './registration/RemovalNoShowPanel.vue'

const props = defineProps({
  sheet: { type: Object, required: true },
  scope: { type: Object, required: true }
})

const playing = props.sheet.index === null || props.sheet.index === undefined
// Pinned when the sheet opens (the host makes a new sheet for every other position).
const pinned = (() => {
  const machine = props.scope.machine(props.sheet.machineId)
  if (!machine) return null
  const registrations = playing ? machine.playing : machine.waitingPositions.find((position) => position.index === props.sheet.index)?.registrations
  return registrations ? registrations.map((registration) => registration.registrationId) : null
})()

const machine = computed(() => props.scope.machine(props.sheet.machineId))
const found = computed(() => (machine.value && pinned ? pinnedPosition(machine.value, playing, pinned) : null))
const index = computed(() => found.value?.index ?? null)
const registrations = computed(() => found.value?.registrations || [])
const single = computed(() => (registrations.value.length === 1 ? registrations.value[0] : null))
const rules = computed(() => (found.value ? positionRules(props.scope, machine.value, index.value, registrations.value) : null))

/**
 * The step shown: { kind: 'menu' | 'transfer' | 'pairConfirm' | 'release' | 'remove'
 * | 'advance' | 'withdraw' | 'moveIntoPlaying' | 'noShow' | 'noShowConfirm' (resolution) | 'friendMethod' | 'friendExisting'
 * | 'friendExistingConfirm' (registrationId) | 'friendCreate' | 'friendProfile' | 'friendProfileConfirm' (profileId)
 * }.
 */
// Opened from 更改游玩偏好 › 与朋友共同游玩 (sheet.friend), it starts at the ways to pick the friend,
// as the Android management app's Position(friend = true).
const chosen = ref({ kind: props.sheet.friend && single.value ? 'friendMethod' : 'menu' })
// The folded band stays open when the operator comes back from one of its operations.
const bandOpen = ref(null)
const changed = ref(false)

const friend = computed(() => {
  if (chosen.value.kind !== 'friendExistingConfirm' || !single.value) return null
  return friendCandidates(machine.value, single.value).find((candidate) => candidate.registrationId === chosen.value.registrationId) || null
})
const friendProfile = computed(() => (chosen.value.kind === 'friendProfileConfirm'
  ? props.scope.overview.profiles.find((profile) => profile.id === chosen.value.profileId) || null
  : null))

// A step chosen earlier that no longer applies (a stopped machine, a position that is now next)
// says that the queue changed: going back to the menu silently would put another operation, or
// the passing tick box, under the operator's next tap.
const stale = computed(() => {
  if (changed.value || !machine.value || !found.value) return true
  const step = chosen.value
  if (!positionStepAllowed(rules.value, step, props.scope)) return true
  if (step.kind === 'friendExistingConfirm') return !friend.value
  if (step.kind === 'friendProfileConfirm') return !single.value
  return false
})
watch(stale, (value) => { if (value) changed.value = true }, { immediate: true })
// A profile deleted meanwhile: back to the profiles, where a choice only opens another confirmation.
watch(() => chosen.value.kind === 'friendProfileConfirm' && single.value && !friendProfile.value, (missing) => {
  if (missing) go('friendProfile')
})

// Without a network every operation is unavailable (plan 二): the sheet closes, as it cannot be opened then.
watch(() => canOperate(), (ok) => { if (!ok) props.scope.close() }, { immediate: true })

const name = computed(() => (machine.value ? namePosition(props.scope.overview, machine.value, index.value) : ''))
const subject = computed(() => joinDetail(registrations.value.map((registration) => registration.displayId).join('、'), name.value))
const ids = computed(() => registrations.value.map((registration) => registration.registrationId))

function choose(step) {
  chosen.value = step
}
function go(kind, extra = {}) {
  chosen.value = { kind, ...extra }
}
const toMenu = () => go('menu')

function send(action, reason, operation, subjectText = subject.value, extra = {}) {
  props.scope.send({ action, machine: machine.value, registrationIds: ids.value, reason, ...extra }, operation, subjectText)
}

// The friend agreed to be queued and paired: asked for again with every profile.
const friendConsent = ref(false)
const consentRefused = ref(false)
watch(() => chosen.value.profileId, () => { friendConsent.value = false; consentRefused.value = false })
function pairWithProfile() {
  const profile = friendProfile.value
  props.scope.send(
    {
      action: 'CREATE_FIXED_PAIR_WITH_REGISTRATION',
      machine: machine.value,
      registrationIds: [single.value.registrationId],
      friendProfileId: profile.id,
      preference: profile.defaultPreference === 'ASK_EVERY_TIME' ? 'OPEN_TO_JOIN' : null,
      reason: '管理端为朋友加入排队'
    },
    '组成固定组合',
    joinDetail(`${single.value.displayId}、${profile.nickname}`, machine.value.name)
  )
}

</script>

<template>
  <QueueSheetChanged v-if="stale" :scope="scope" />
  <AppSheet v-else :label="name" @close="scope.close()">
    <PositionMenu v-if="chosen.kind === 'menu'" v-model:band-open="bandOpen" :scope="scope" :machine="machine" :index="index"
      :registrations="registrations" :rules="rules" @step="choose" />

    <TransferContent v-else-if="chosen.kind === 'transfer'" :scope="scope" :machine="machine" :registrations="registrations"
      :banner-subject="subject" @cancel="toMenu" />

    <template v-else-if="chosen.kind === 'pairConfirm'">
      <!-- As the terminal: 选择朋友的登记 with the other registration of the position chosen already. -->
      <PairExisting v-if="registrations.length === 2" :scope="scope" :machine="machine" :single="registrations[0]"
        :preselected="registrations[1].registrationId" @back="toMenu" />
    </template>

    <ReleasePair v-else-if="chosen.kind === 'release'" :registrations="registrations" :playing="index === null"
      @cancel="toMenu" @confirm="send('RELEASE_FIXED_PAIR', '管理端解除固定组合', '解除固定组合')" />

    <template v-else-if="chosen.kind === 'remove'">
      <template v-if="single">
        <SheetTitle title="移除这份登记？" icon="remove-registration" />
        <SheetText :text="`确认后将移除“${single.displayId}”的登记。玩家如需继续游玩，须重新加入排队。`" />
      </template>
      <template v-else>
        <SheetTitle title="移除这组登记？" icon="remove-registration" />
        <SheetText :text="`确认后将同时移除这个位置中的 ${registrations.length} 份登记。玩家如需继续游玩，须重新加入排队。`" />
      </template>
      <div class="m-sheet-line"></div>
      <p class="m-warning">{{ removalReminder(registrations.length > 1) }}</p>
      <RemovalNoShowPanel :scope="scope" :machine="machine" :registrations="registrations" @no-show="go('noShow')" />
      <SheetActions danger icon="remove-registration" @cancel="toMenu"
        @confirm="send('REMOVE_REGISTRATIONS', single ? '管理端移除登记' : '管理端移除队列位置', single ? '移除登记' : '移除这组登记')" />
    </template>

    <MoveContent v-else-if="['advance', 'withdraw', 'moveIntoPlaying'].includes(chosen.kind)" :key="chosen.kind" :scope="scope"
      :machine="machine" :registrations="registrations" :kind="chosen.kind" whole-position :index="index"
      :banner-subject="subject" @cancel="toMenu" />

    <NoShowChoices v-else-if="chosen.kind === 'noShow'" :scope="scope" :machine="machine" :registrations="registrations"
      :playing="playing" :banner-subject="subject" @cancel="toMenu" />

    <!-- 组成固定组合 for a position of one registration: with a registration already waiting, or with
         a new one made for the friend (the terminal's 与朋友共同游玩). -->
    <FriendMethod v-else-if="chosen.kind === 'friendMethod' && single" :scope="scope" :machine="machine" :registration="single"
      @step="(kind) => go(kind)" @back="toMenu" />

    <PairExisting v-else-if="chosen.kind === 'friendExisting' && single" :scope="scope" :machine="machine" :single="single"
      @back="go('friendMethod')" />

    <FriendCreate v-else-if="chosen.kind === 'friendCreate' && single" :scope="scope" :machine="machine" :single="single"
      @profile="go('friendProfile')" @back="go('friendMethod')" />

    <template v-else-if="chosen.kind === 'friendProfile'">
      <SheetTitle title="使用玩家资料库" />
      <SheetText text="选择朋友的玩家资料。" />
      <div class="m-sheet-line"></div>
      <QueueProfileChooser :scope="scope" @pick="(profile) => go('friendProfileConfirm', { profileId: profile.id })" />
      <SheetTextButton text="返回" @click="go('friendCreate')" />
    </template>

    <template v-else-if="chosen.kind === 'friendProfileConfirm' && single && friendProfile">
      <SheetTitle title="为朋友加入排队" icon="form-pair" />
      <SheetText :text="`使用“${friendProfile.nickname}”的玩家资料为朋友加入排队后，“${single.displayId}”会移至 ${machine.name} 的队尾，与朋友的登记组成固定组合。`" />
      <div class="m-sheet-line"></div>
      <div class="m-consent">
        <TickRow :checked="friendConsent" title="朋友本人已经明确同意代为加入排队并组成固定组合。" @toggle="friendConsent = !friendConsent" />
      </div>
      <p v-if="consentRefused && !friendConsent" class="m-dialog-note is-warn" style="margin-top: 12px">请先确认朋友本人同意。</p>
      <SheetActions icon="form-pair" cancel-text="返回" :enabled="friendConsent" @cancel="go('friendProfile')" @confirm="pairWithProfile"
        @disabled="consentRefused = true" />
    </template>
  </AppSheet>
</template>
