<script setup>
import { reorderReason as orderReason } from '../../operationAccess.js'
// The registration menu as the terminal's and the management app's (RegistrationMenu of
// ManagementQueueSheets.kt, 2026-12-22): the top area tinted while an online registration awaits
// check-in or after a no-show; the nickname, dashed where a tap edits it, and › to the player
// profile; its state, its wait and who it plays with as plain coloured text; the last entries of
// its log, any of which opens the whole log; the card of a temporary registration; 立即签到 with
// 移除登记, or the round buttons; the grey band folded per “……时” cell; 取消. Emits `step`.
import DotText from '../../../queue/DotText.vue'
import { computed, onMounted, ref, watch } from 'vue'
import Avatar from '../../components/Avatar.vue'
import Icon from '../../components/Icon.vue'
import MenuBand from '../../components/MenuBand.vue'
import MenuCircleRow from '../../components/MenuCircleRow.vue'
import MenuLogBox from '../../components/MenuLogBox.vue'
import MenuTop from '../../components/MenuTop.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import * as api from '../../api.js'
import { QUEUE_WAITING_REASON, isPending, joinDetail, open } from '../../store.js'
import { QUEUE_NO_EDIT_REASON } from '../sheetScope.js'
import { registrationMenuLogRows } from '../menuLog.js'
import GenderMark from '../../../queue/GenderMark.vue'
import { fixedPartner, transferLabel, transferTargetReason } from '../queueSheets.js'
import {
  CORRECTION_SECTION_TITLE,
  MOVE_INTO_PLAYING_ACTION,
  NO_SHOW_CLEARS_NOTE,
  NO_SHOW_SECTION_TITLE,
  ONLINE_CHECK_IN_LIMIT,
  ONLINE_CHECK_IN_TURN,
  ONLINE_CHECK_IN_TURN_AFTER_SKIP,
  ONLINE_REGISTRATION_POSTPONE_REASON,
  TEMPORARY_REGISTRATION_LIMITS,
  formatPositionWaitEstimate,
  soloPassingStatusText
} from '../queueTexts.js'
import {
  pairedStatus,
  partnerTag,
  passingState,
  playedMinutes,
  positionNameOf,
  postponed,
  preferenceLabel,
  registrationPositionName,
  shownPositions
} from '../queueTab.js'
import { withdrawDescription } from './registrationRules.js'

const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  registration: { type: Object, required: true },
  /** Its waiting position (from 1); null the playing position. */
  index: { type: Number, default: null },
  /** registrationRules(…). */
  rules: { type: Object, required: true },
  /** The open cell of the band, kept by the sheet so that it stays open on the way back. */
  bandOpen: { type: String, default: null }
})
const emit = defineEmits(['step', 'update:bandOpen'])

const overview = computed(() => props.scope.overview)
const playing = computed(() => props.index === null)
const pending = computed(() => props.registration.pendingCheckIn)
const positionName = computed(() => registrationPositionName(overview.value, props.machine, props.registration))
const subject = computed(() => joinDetail(props.registration.displayId, positionName.value))
// On a stopped machine only 移除登记 and 转至 stay (and the profile, the log), as in the
// terminal's registration menu.
const stopped = computed(() => props.rules.stoppedReason)
const profile = computed(() => (props.registration.profileId === null
  ? null
  : overview.value.profiles.find((item) => item.id === props.registration.profileId) || null))
const partner = computed(() => fixedPartner(props.registration, [...props.machine.playing, ...props.machine.waiting]))

function step(kind, extra = {}) {
  emit('step', { kind, ...extra })
}

// The whole heading opens the player profile (›); the dashed nickname alone edits the
// registration's nickname, as on the terminal (maintainer 2026-12-21).
function openProfile() {
  if (!profile.value) return
  props.scope.close()
  open({ kind: 'profile', profileId: profile.value.id })
}
const nicknameEditable = computed(() => props.scope.canEdit && !pending.value)
function rename() {
  if (stopped.value) props.scope.explain('修改登记昵称', stopped.value, null)
  else step('rename')
}
const qqNumber = computed(() => (props.registration.profileId !== null ? props.registration.qqNumber?.trim() || null : null))

// The last few entries of its log, read when the menu opens (the terminal has its log at hand).
const logRows = ref([])
const logNow = ref(Date.now())
async function readLog() {
  try {
    const page = await api.fetchLogs({
      queueId: overview.value.queueId,
      limit: 50,
      registrationId: props.registration.registrationId
    })
    logRows.value = registrationMenuLogRows(page.logs)
    logNow.value = Date.now()
  } catch {
    // 查看日志 stands in for the rows; the log's page can try again.
  }
}
onMounted(readLog)
watch(() => props.registration.registrationId, readLog)

// The state first, in its colour, then the wait under it; skips and no-shows in their colours.
const head = computed(() => {
  const registration = props.registration
  if (pending.value) return { text: '待签到', color: 'var(--online)' }
  if (registration.deferredOnce) return { text: '将暂缓一次', color: 'var(--absence)' }
  if (registration.skipsOneTurn) return { text: '将轮空一次', color: 'var(--absence)' }
  if (registration.temporarilyAway) return { text: '暂时离开', color: 'var(--absence)' }
  return null
})
const stateLine = computed(() => {
  const machine = props.machine
  if (playing.value) {
    const minutes = playedMinutes(machine, props.scope.nowMillis)
    return minutes ? `已游玩 ${minutes} 分钟` : '本轮刚刚开始'
  }
  if (!machine.operational) return '机台恢复正常使用后重新估算'
  if (props.registration.temporarilyAway) return null
  // The wait of its position as the tab shows it (with the previews of a pair).
  const position = shownPositions(overview.value, machine)
    .find((shown) => shown.registrations.some((item) => item.registrationId === props.registration.registrationId))
  return formatPositionWaitEstimate(position?.estimatedWaitMinutes ?? null, position?.estimatedWaitUncertain === true)
})
const headline = computed(() => {
  const registration = props.registration
  const list = []
  if (head.value) list.push(head.value)
  else if (stateLine.value) list.push({ text: stateLine.value, color: 'var(--text)' })
  if (registration.temporaryAwaySkippedTurns > 0 && !pending.value) {
    list.push({ text: `已轮空 ${registration.temporaryAwaySkippedTurns} 次`, color: 'var(--absence)' })
  }
  if (registration.noShowCount > 0) list.push({ text: `未到场 ${registration.noShowCount} 次`, color: 'var(--noshow)' })
  return list
})
const secondLine = computed(() => partnerTag(overview.value, props.machine, props.registration) ?? preferenceLabel(props.registration.preference))
const tone = computed(() => {
  if (pending.value) return 'online'
  if (props.registration.noShowCount > 0 && !postponed(props.registration)) return 'noshow'
  return null
})

// While the system may arrange it between the two machines: what holds it back, or the move a
// preview announces (in blue), and where it is cancelled.
const pairedLine = computed(() => pairedStatus(overview.value, props.machine, props.registration, props.scope.nowMillis) || null)
// While it lets others pass: who passes it, now or next, or only that it is turned on.
const passingLine = computed(() => {
  const registration = props.registration
  if (!(registration.allowsPassing && props.machine.capacity > 1 && (registration.fixedPair || registration.preference === 'SOLO'))) return null
  return soloPassingStatusText(passingState(overview.value, registration.registrationId), registration.fixedPair)
})

// What a temporary registration cannot do, and claiming it, as on the terminal.
const claimReason = computed(() => {
  if (!props.scope.canEdit) return QUEUE_NO_EDIT_REASON
  if (pending.value) return '这份线上登记尚未完成现场签到，签到后才能认领。'
  return stopped.value || ''
})
function claim() {
  if (claimReason.value) props.scope.explain('认领临时登记', claimReason.value, null)
  else step('claim')
}

// 立即签到 first, twice as wide as 移除登记 (the terminal's 扫码签到 and 退出排队).
const checkInReason = computed(() => (props.scope.canEdit ? stopped.value || '' : QUEUE_NO_EDIT_REASON))
function checkIn() {
  if (checkInReason.value) {
    props.scope.explain('立即签到', checkInReason.value, 'check-in')
    return
  }
  props.scope.send(
    { action: 'CHECK_IN', machine: props.machine, registrationIds: [props.registration.registrationId], reason: '管理端立即签到' },
    '立即签到',
    subject.value
  )
}
function removeFromRow() {
  if (props.scope.canEdit) step('remove')
  else props.scope.explain('移除登记', QUEUE_NO_EDIT_REASON, 'remove-registration')
}

// The round buttons: only what applies; grey ones say why.
const actions = computed(() => {
  const scope = props.scope
  const machine = props.machine
  const registration = props.registration
  const others = scope.otherMachines(machine)
  const list = []
  if (machine.capacity > 1 || machine.pairedMachineId !== null) {
    let reason = ''
    if (!scope.canEdit) reason = QUEUE_NO_EDIT_REASON
    else if (stopped.value) reason = stopped.value
    // Its boxes start from the overview, which does not show a change still with the terminal
    // (such as 允许后方的登记越过 from the position menu).
    else if (isPending(registration.registrationId)) reason = QUEUE_WAITING_REASON
    list.push({ key: 'preference', title: '更改游玩偏好', description: reason, enabled: !reason, icon: 'change-preference', run: () => step('preference') })
  }
  if (others.length && !playing.value) {
    let reason = ''
    if (!scope.canEdit) reason = QUEUE_NO_EDIT_REASON
    else if (others.length === 1) reason = transferTargetReason(others[0], [registration])
    else if (others.every((target) => transferTargetReason(target, [registration]))) reason = '其他机台当前都不能接收这份登记。'
    list.push({ key: 'transfer', title: transferLabel(others), description: reason, enabled: !reason, icon: 'transfer', run: () => step('transfer') })
  }
  if (!playing.value) {
    let cancel = null
    if (registration.deferredOnce) cancel = ['取消暂缓一次', 'CANCEL_DEFER_ONE_ROUND', '管理端取消暂缓一次']
    else if (registration.skipsOneTurn) cancel = ['取消轮空一次', 'CANCEL_SKIP_ONE_TURN', '管理端取消轮空一次']
    else if (registration.temporarilyAway) cancel = ['取消暂时离开', 'CANCEL_TEMPORARY_LEAVE', '管理端取消暂时离开']
    if (cancel) {
      const [title, action, reasonText] = cancel
      const reason = scope.canEdit ? stopped.value || '' : QUEUE_NO_EDIT_REASON
      list.push({
        key: 'cancel',
        title,
        description: reason,
        enabled: !reason,
        icon: 'postpone',
        run: () => scope.send({ action, machine, registrationIds: [registration.registrationId], reason: reasonText }, title, subject.value)
      })
    } else {
      let reason = ''
      if (!scope.canEdit) reason = QUEUE_NO_EDIT_REASON
      else if (stopped.value) reason = stopped.value
      else if (registration.onlineRegistrationNotPlayed) reason = ONLINE_REGISTRATION_POSTPONE_REASON
      list.push({ key: 'postpone', title: '延后游玩', description: reason, enabled: !reason, icon: 'postpone', run: () => step('postpone') })
    }
  }
  list.push({
    key: 'remove',
    title: '移除登记',
    description: scope.canEdit ? '' : QUEUE_NO_EDIT_REASON,
    enabled: scope.canEdit,
    destructive: true,
    icon: 'remove-registration',
    run: () => step('remove')
  })
  return list
})

// The grey band: 屏幕记录与现场不一致时 (撤回 from the playing position, 补入 from the first waiting
// one) and 玩家不在现场时, each folded to its title (maintainer 2026-12-22).
function bandButton(text, icon, next, reason) {
  return reason ? { text, icon, kind: 'disabled', reason } : { text, icon, kind: 'danger', next }
}
function reorderButton(reason) {
  return reason
    ? { text: '调整等待顺序', icon: null, kind: 'disabled', reason }
    : { text: '调整等待顺序', icon: null, kind: 'primary', next: 'reorder' }
}
const bandCells = computed(() => {
  const cells = []
  const editReason = props.scope.canEdit ? stopped.value || null : QUEUE_NO_EDIT_REASON
  // Waiting-order editing remains available on a stopped machine. The machine menu and the
  // existing reorder page already allow it, and the stop notice still governs the other queue
  // operations in this registration menu.
  const reorderReason = orderReason(props.scope.overview.capabilities, props.machine.waiting.length) || null
  const canAdjustWaitingOrder = props.machine.waiting.length >= 2
  const noOrderAdjustmentDescription = '等待中的登记少于 2 份，不需要调整顺序。'
  const reason = props.rules.noShowReason
  if (reason !== null && reason !== undefined) {
    const who = partner.value ? '这组玩家' : '这名玩家'
    cells.push({
      title: NO_SHOW_SECTION_TITLE,
      description: reason || ('由现场其他玩家记录未到场，并处理这份登记。' +
        (partner.value ? `这份登记与“${partner.value.displayId}”是固定组合，两份登记会一起处理。` : '')),
      button: bandButton(`${who}未到场`, 'no-show', 'noShow', reason || null)
    })
  }
  if (!pending.value) {
    if (props.rules.canMoveIn) {
      const first = props.machine.playing[0]
      cells.push({
        title: CORRECTION_SECTION_TITLE,
        hideTitleIcon: true,
        description: `将这份登记补入至${positionNameOf(props.machine, null)}${first ? `，与“${first.displayId}”共同游玩。` : '。'}`,
        button: bandButton(MOVE_INTO_PLAYING_ACTION, 'move-into-playing', 'moveIntoPlaying', editReason),
        additionalDescription: canAdjustWaitingOrder ? '或者调整这份登记在等待顺序中的先后。' : null,
        additionalButtons: canAdjustWaitingOrder ? [reorderButton(reorderReason)] : []
      })
    } else if (playing.value) {
      cells.push({
        title: CORRECTION_SECTION_TITLE,
        hideTitleIcon: true,
        description: withdrawDescription(props.machine, props.registration),
        button: bandButton('撤回至等待顺序', 'return-to-waiting', 'withdraw', editReason)
      })
    } else {
      cells.push({
        title: CORRECTION_SECTION_TITLE,
        hideTitleIcon: true,
        description: canAdjustWaitingOrder ? '调整这份登记在等待顺序中的先后。' : noOrderAdjustmentDescription,
        button: canAdjustWaitingOrder ? reorderButton(reorderReason) : null
      })
    }
  }
  return cells
})
</script>

<template>
  <MenuTop :tone="tone">
    <div class="m-menu-head" :class="{ 'is-link': profile }" @click="openProfile">
      <Avatar v-if="profile && profile.avatarUrl" :profile="profile" :size="48" class="m-menu-avatar" />
      <div class="m-menu-name-block">
        <div class="m-menu-name">
          <button v-if="nicknameEditable" type="button" class="m-menu-nickname" @click.stop="rename">{{ registration.displayId }}</button>
          <span v-else class="m-menu-nickname">{{ registration.displayId }}</span>
          <GenderMark v-if="profile" :gender="profile.gender" />
        </div>
        <p v-if="qqNumber" class="m-menu-qq">QQ：{{ qqNumber }}</p>
      </div>
      <span v-if="profile" class="m-menu-profile" aria-label="查看玩家资料"><Icon name="chevron" :size="20.64" /></span>
    </div>
    <p v-if="headline.length" class="m-menu-headline">
      <span v-for="(item, at) in headline" :key="at" :class="{ 'm-menu-count': at > 0 }" :style="{ color: item.color }"><DotText :text="item.text" /></span>
    </p>
    <p v-if="head && stateLine" class="m-menu-second"><DotText :text="stateLine" /></p>
    <p class="m-menu-second"><DotText :text="secondLine" /></p>
    <p v-if="registration.noShowCount > 0" class="m-menu-note"><DotText :text="NO_SHOW_CLEARS_NOTE" /></p>
    <p v-if="pairedLine" class="m-menu-note"><DotText :text="pairedLine.before" /><span v-if="pairedLine.highlighted" class="m-menu-blue"><DotText :text="pairedLine.highlighted" /></span><DotText :text="pairedLine.after" /></p>
    <p v-if="passingLine" class="m-menu-note"><DotText :text="passingLine.before" /><span v-if="passingLine.highlighted" class="m-menu-blue"><DotText :text="passingLine.highlighted" /></span><DotText :text="passingLine.after" /></p>
    <p v-if="pending" class="m-menu-note is-online"><DotText :text="ONLINE_CHECK_IN_LIMIT" /><b><DotText :text="registration.temporaryAwaySkippedTurns > 0 ? ONLINE_CHECK_IN_TURN_AFTER_SKIP : ONLINE_CHECK_IN_TURN" /></b></p>
    <MenuLogBox :rows="logRows" :now-millis="logNow" @open="step('log')" />
    <div v-if="registration.registrationType === 'TEMPORARY'" class="m-menu-card">
      <p class="m-menu-card-title">临时登记</p>
      <p class="m-menu-card-text"><DotText :text="TEMPORARY_REGISTRATION_LIMITS" /></p>
      <button type="button" class="m-bar-button is-secondary" :class="{ 'is-off': claimReason }"
        :aria-disabled="claimReason ? 'true' : null" @click="claim">认领临时登记</button>
    </div>
  </MenuTop>
  <div v-if="pending" class="m-menu-buttons">
    <button type="button" class="m-bar-button is-wide is-online" :class="{ 'is-off': checkInReason }"
      :aria-disabled="checkInReason ? 'true' : null" @click="checkIn">
      <Icon name="check-in" :size="18" />立即签到
    </button>
    <button type="button" class="m-bar-button is-secondary is-danger" :class="{ 'is-off': !scope.canEdit }"
      :aria-disabled="scope.canEdit ? null : 'true'" @click="removeFromRow">
      <Icon name="remove-registration" :size="18" />移除登记
    </button>
  </div>
  <MenuCircleRow v-else :actions="actions" class="m-menu-circles" @select="(action) => action.run()"
    @disabled="(action) => scope.explain(action.title, action.description, action.icon)" />
  <MenuBand :cells="bandCells" :open="bandOpen" @update:open="(value) => emit('update:bandOpen', value)"
    @action="(cell, button) => step(button.next)" @disabled="(button) => scope.explain(button.text, button.reason, button.icon)" />
  <SheetTextButton text="取消" @click="scope.close()" />
</template>

<style scoped>
.m-menu-head.is-link { cursor: pointer; }
.m-menu-blue { color: var(--blue); font-weight: 500; }
.m-menu-qq { margin: 2px 0 0; }
</style>
