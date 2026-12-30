<script setup>
// The confirmations of 玩家操作现场队列, each on one page as the terminal's since 1.5.0 (the
// management console's sheets; 2026-12-22): the title with the operation's icon and what to make
// sure of, a line, the choices where there are any, what will happen as a list, then 取消 beside
// 确认. One line more than the terminal names who acts, as the player's phone does it, not the
// terminal. [step].kind is endRound (结束本轮, with its three ways), enterPlaying, remove,
// noShow (记录……未到场), advance (推进至此位置), withdraw (撤回至等待顺序) or moveIntoPlaying (补入至游玩位置). One
// registration of another player is a list of one: the singular sentences follow from it.
// Emits `go` with the next step, `back` (取消) and `send` with { action, resolution }.
import { computed, ref, watch } from 'vue'
import DotText from './DotText.vue'
import OperationBand from './OperationBand.vue'
import OperationIcon from './OperationIcon.vue'
import OperationResultList from './OperationResultList.vue'
import {
  CHANGES_TITLE,
  END_ROUND_CHOICES,
  NO_SHOW_CLEARS_NOTE,
  advanceDialog,
  departureRows,
  endRoundDialog,
  enterPlayingDialog,
  fixedPartnerAt,
  moveIntoPlayingDialog,
  withdrawDialog
} from './operationDialogs.js'
import {
  NO_SHOW_SECTION_TITLE,
  playingPositionName,
  quotedNames,
  OWN_REMOVAL_TEXT,
  affectedOperatorNote,
  noShowChoices,
  noShowReason,
  NO_SHOW_DEFER,
  NO_SHOW_DEFER_GROUP,
  NO_SHOW_MOVE_TO_TAIL,
  NO_SHOW_REMOVE,
  QUEUE_CHANGED_TEXT,
  operatorNote,
  removalNoShowExplanation,
  removalOperatorNote,
  removalReminder,
  withdrawPairedNotice
} from './playerQueueActions.js'

const props = defineProps({
  step: { type: Object, required: true },
  machine: { type: Object, required: true },
  /** The chosen position's registrations; the playing ones for the three ways of ending a round. */
  registrations: { type: Array, required: true },
  playing: { type: Boolean, default: false },
  operatorName: { type: String, default: '' },
  /** Who enters the playing position next, and the name of the position they wait at. */
  next: { type: Array, default: () => [] },
  nextName: { type: String, default: '' },
  closingGrace: { type: Boolean, default: false },
  /**
   * 移除本轮玩家的登记并开始下一轮 is offered (positionActions' endRound.removeCurrent): not over
   * the player's own registration, which 退出排队 removes.
   */
  removeCurrent: { type: Boolean, default: true },
  extras: { type: Object, default: null },
  allowDefer: { type: Boolean, default: true },
  pairedMachineName: { type: String, default: '' },
  busy: { type: Boolean, default: false },
  nowMillis: { type: Number, required: true }
})
const emit = defineEmits(['go', 'back', 'send'])

const group = computed(() => props.registrations.length > 1)
const name = computed(() => props.operatorName)
const choices = computed(() => (props.step.kind === 'noShow'
  ? noShowChoices({ machine: props.machine, registrations: props.registrations, playing: props.playing, extras: props.extras, allowDefer: props.allowDefer })
  : null))

// 结束本轮: 结束本轮并开始下一轮 is chosen at first. During the closing grace period only removing is
// left, also when that period begins while the page is open; over the own registration removing is
// not offered (退出排队 is for that).
const roundChoice = ref('next')
const roundSelected = computed(() => (props.closingGrace ? 'remove' : roundChoice.value))
const roundChoices = computed(() => END_ROUND_CHOICES.filter((choice) => choice.key !== 'remove' || props.removeCurrent))
const roundBlocked = computed(() => props.closingGrace && !props.removeCurrent)
const round = computed(() => (props.step.kind === 'endRound'
  ? endRoundDialog({
      machine: props.machine,
      next: props.next,
      nextName: props.nextName,
      choice: roundSelected.value,
      closingGrace: props.closingGrace,
      nowMillis: props.nowMillis
    })
  : null))
const enter = computed(() => (props.step.kind === 'enterPlaying'
  ? enterPlayingDialog({ machine: props.machine, next: props.next, nextName: props.nextName })
  : null))
function confirmRound() {
  if (roundBlocked.value) return
  send({ next: 'FINISH_ROUND', remove: 'REMOVE_CURRENT_ROUND_AND_START_NEXT', only: 'END_ROUND_ONLY' }[roundSelected.value])
}

// 推进至此位置, 撤回至等待顺序 and 补入至游玩位置 are drawn alike: the lead, the changes, the notes.
const plain = computed(() => {
  const { machine, registrations } = props
  switch (props.step.kind) {
    case 'advance': return {
      ...advanceDialog({ machine, registrations }), icon: 'advance-to-position', action: 'ADVANCE_TO_WAITING_POSITION'
    }
    case 'withdraw': return {
      ...withdrawDialog({ machine, registrations }),
      note: withdrawPairedNotice(registrations, props.pairedMachineName),
      icon: 'return-to-waiting',
      action: 'RETURN_PLAYING_TO_WAITING_FRONT'
    }
    case 'moveIntoPlaying': return {
      ...moveIntoPlayingDialog({ machine, registration: registrations[0] }),
      icon: 'move-into-playing',
      action: 'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND'
    }
    default: return null
  }
})

// 记录这名／这组玩家未到场 on one page, as the terminal's (2026-12-22; the management console's
// NoShowChoices): the red top with the lead, the three ways as the radio list, what will happen once
// one is chosen, then 取消 beside 确认 (blue without an icon, or red with the icon for removal; grey
// until a way is chosen).
const ONLINE_REMOVAL_ONLY = '线上登记第一次轮到时未到场，只能移除登记。'
const noShowRemovalOnly = computed(() => props.registrations.some((registration) => (
  props.extras?.get?.(registration.registrationId)?.onlineRegistrationNotPlayed === true)))
const noShowSelected = ref(null)
watch(() => props.step.kind, (kind) => {
  noShowSelected.value = kind === 'noShow' && noShowRemovalOnly.value ? NO_SHOW_REMOVE : null
}, { immediate: true })
const noShowLead = computed(() => {
  const registrations = props.registrations
  if (group.value) {
    const fixedPair = registrations.length === 2 && registrations.every((registration) => registration.fixedPair)
    const subject = quotedNames(registrations)
    let text = fixedPair ? `${subject}是固定组合，轮到时都不在现场。` : `${subject}轮到时都不在现场。`
    text += '两份登记会一起处理。'
    if (noShowRemovalOnly.value) {
      text += `组内有已完成签到、尚未游玩的线上登记。${ONLINE_REMOVAL_ONLY}`
      text += fixedPair ? '需要保留另一份登记时，请先解除固定组合，再分别对两份登记记录未到场。' : '需要保留另一份登记时，请分别对两份登记记录未到场。'
    } else {
      text += '请选择处理方式。'
    }
    return text
  }
  const registration = registrations[0]
  if (!registration) return ''
  return `“${registration.displayId}”轮到时不在现场，这是第 ${registration.noShowCount + 1} 次未到场。` +
    (noShowRemovalOnly.value ? ONLINE_REMOVAL_ONLY : '请选择处理方式。')
})
const noShowRows = computed(() => (choices.value?.cards || []).map((card) => ({
  key: card.resolution,
  title: card.title,
  description: card.reason || card.facts[0]?.[1] || '',
  enabled: !card.reason
})))
const noShowResult = computed(() => {
  const choice = noShowSelected.value
  if (props.step.kind !== 'noShow' || !choice) return null
  const registrations = props.registrations
  const label = playingPositionName(props.machine)
  const defer = choice === NO_SHOW_DEFER || choice === NO_SHOW_DEFER_GROUP
  let rows
  if (choice === NO_SHOW_REMOVE) {
    rows = [{
      icon: 'remove-registration',
      tone: 'red',
      name: registrations.map((item) => item.displayId).join('、'),
      outcomes: [{ text: '从队列中移除', tone: 'red' }]
    }]
  } else {
    let moved
    if (defer && props.playing) moved = `暂缓一次，离开${label}，回到队首`
    else if (defer) moved = '暂缓一次，等待顺序不变'
    else if (props.playing) moved = `离开${label}，移至队尾`
    else moved = '移至队尾'
    const byCount = new Map()
    for (const registration of registrations) {
      byCount.set(registration.noShowCount, [...(byCount.get(registration.noShowCount) || []), registration])
    }
    rows = [...byCount.entries()].map(([count, same]) => ({
      name: same.map((item) => item.displayId).join('、'),
      outcomes: [{ text: moved, tone: 'absence' }, { text: `未到场次数变为 ${count + 1} 次`, tone: 'red' }]
    }))
  }
  let note
  if (defer) note = `跳过一次后自动解除，游玩一轮之前不能再次暂缓。${NO_SHOW_CLEARS_NOTE}`
  else if (choice === NO_SHOW_MOVE_TO_TAIL) note = NO_SHOW_CLEARS_NOTE
  else note = '玩家如需继续游玩，须重新加入排队。'
  return { rows, note }
})
function chooseNoShow(row) {
  if (row.enabled && !props.busy) noShowSelected.value = row.key
}
function confirmNoShow() {
  if (noShowSelected.value) send('MARK_NO_SHOW', noShowSelected.value)
}
// The 未到场 button on a removal (plan 七): grey with the position menu's reason where it does not apply.
const removalNoShow = computed(() => (props.step.kind === 'remove' ? noShowReason(props.machine, props.registrations, props.extras) : ''))
const removalSituations = computed(() => {
  if (props.step.kind !== 'remove' || props.registrations.some((registration) => registration.onlineRegistrationPendingCheckIn)) return []
  return [{
    title: NO_SHOW_SECTION_TITLE,
    icon: 'no-show',
    description: removalNoShow.value || removalNoShowExplanation(group.value),
    button: { text: group.value ? '这组玩家未到场' : '这名玩家未到场', icon: 'no-show', enabled: !removalNoShow.value && !props.busy, event: 'no-show' }
  }]
})
// Removing one of a fixed pair releases it: who leaves, and the one who stays.
const removalRows = computed(() => {
  if (props.step.kind !== 'remove' || props.registrations.length !== 1) return []
  const registration = props.registrations[0]
  if (!registration.fixedPair) return []
  return departureRows({
    name: registration.displayId,
    partnerName: fixedPartnerAt(props.machine, registration)?.displayId,
    state: registration,
    icon: 'remove-registration',
    outcome: '从队列中移除'
  })
})
const removalNote = computed(() => removalOperatorNote(name.value, group.value))
const title = computed(() => {
  switch (props.step.kind) {
    case 'endRound': return '结束本轮'
    case 'remove': return group.value ? '移除这组登记？' : '移除这份登记？'
    case 'noShow': return choices.value.title
    case 'advance': return '推进至此位置？'
    case 'withdraw': return '撤回至等待顺序？'
    case 'moveIntoPlaying': return '补入至游玩位置？'
    case 'enterPlaying': return '进入游玩位置'
    default: return ''
  }
})

function send(action, resolution = null) {
  if (!props.busy) emit('send', { action, resolution })
}
</script>

<template>
  <section class="q-dialog pq-dialog" role="alertdialog" aria-modal="true" :aria-label="title">
    <!-- 结束本轮 -->
    <template v-if="step.kind === 'endRound'">
      <div class="q-dialog-top">
        <h2 class="q-dialog-title"><OperationIcon name="end-round" :size="22" />{{ title }}</h2>
        <p>{{ round.lead }}</p>
      </div>
      <div v-if="round.reminder" class="q-reminder">{{ round.reminder }}</div>
      <span v-if="!round.reminder" class="q-label">结束方式</span>
      <div v-if="!round.reminder" class="q-list" role="radiogroup" aria-label="结束方式">
        <button v-for="choice in roundChoices" :key="choice.key" class="q-li q-choice" type="button" role="radio"
          :class="{ 'is-on': roundSelected === choice.key }" :aria-checked="roundSelected === choice.key ? 'true' : 'false'"
          :disabled="busy" @click="roundChoice = choice.key">
          <span class="q-radio" :class="{ 'is-on': roundSelected === choice.key }"></span>
          <span class="q-li-main"><b>{{ choice.title }}</b></span>
        </button>
      </div>
      <!-- 结束本轮 is grey over the own registration then, unless the closing began meanwhile. -->
      <p v-if="roundBlocked" class="q-note-line is-warn">{{ OWN_REMOVAL_TEXT }}</p>
      <template v-else>
        <span class="q-label">{{ CHANGES_TITLE }}</span>
        <OperationResultList :rows="round.rows" />
        <p class="q-note-line">{{ roundSelected === 'remove' ? removalOperatorNote(name, machine.playing.length > 1) : operatorNote(name) }}</p>
      </template>
      <div class="q-confirm-row">
        <button class="q-secondary" type="button" @click="emit('back')">取消</button>
        <button v-if="roundSelected === 'remove' && !roundBlocked" class="q-danger" type="button" :disabled="busy" @click="confirmRound">
          <OperationIcon name="remove-registration" :size="18" />确认
        </button>
        <button v-else class="q-primary" :class="{ 'is-off': roundBlocked }" type="button" :disabled="busy || roundBlocked" @click="confirmRound">
          <OperationIcon name="end-round" :size="18" />确认
        </button>
      </div>
    </template>

    <!-- 进入游玩位置 -->
    <template v-else-if="step.kind === 'enterPlaying'">
      <div class="q-dialog-top">
        <h2 class="q-dialog-title"><OperationIcon name="enter-playing" :size="22" />{{ title }}</h2>
        <p v-if="enter.changed">{{ QUEUE_CHANGED_TEXT }}</p>
      </div>
      <template v-if="!enter.changed">
        <span class="q-label">{{ CHANGES_TITLE }}</span>
        <OperationResultList :rows="enter.rows" />
        <p class="q-note-line">{{ affectedOperatorNote(name) }}</p>
      </template>
      <div class="q-confirm-row">
        <button class="q-secondary" type="button" @click="emit('back')">取消</button>
        <button class="q-primary" :class="{ 'is-off': enter.changed }" type="button" :disabled="busy || enter.changed"
          @click="send('ENTER_PLAYING_POSITION')">
          <OperationIcon name="enter-playing" :size="18" />确认
        </button>
      </div>
    </template>

    <!-- 移除登记: the reminder, then 未到场 as the 情形 玩家不在现场时, the control of the menus (maintainer 2026-12-22). -->
    <template v-else-if="step.kind === 'remove'">
      <div class="q-dialog-top">
        <h2 class="q-dialog-title"><OperationIcon name="remove-registration" :size="22" />{{ title }}</h2>
        <p>{{ group
          ? `确认后将同时移除这个位置中的 ${registrations.length} 份登记。玩家如需继续游玩，须重新加入排队。`
          : `确认后将移除“${registrations[0]?.displayId ?? ''}”的登记。玩家如需继续游玩，须重新加入排队。` }}</p>
      </div>
      <div class="q-reminder">{{ removalReminder(group) }}</div>
      <OperationBand :items="removalSituations" @action="emit('go', 'noShow')" />
      <template v-if="removalRows.length">
        <span class="q-label">{{ CHANGES_TITLE }}</span>
        <OperationResultList :rows="removalRows" />
      </template>
      <p class="q-note-line">{{ removalNote }}</p>
      <div class="q-confirm-row">
        <button class="q-secondary" type="button" @click="emit('back')">取消</button>
        <button class="q-danger" type="button" :disabled="busy" @click="send('REMOVE_REGISTRATIONS')">
          <OperationIcon name="remove-registration" :size="18" />确认
        </button>
      </div>
    </template>

    <!-- 记录……未到场 -->
    <template v-else-if="step.kind === 'noShow'">
      <div class="q-dialog-top is-noshow">
        <h2 class="q-dialog-title"><OperationIcon name="no-show" :size="22" />{{ title }}</h2>
        <p>{{ noShowLead }}</p>
        <p v-if="choices.playingNotice">{{ choices.playingNotice }}</p>
        <p v-if="choices.pairedNotice">{{ choices.pairedNotice }}</p>
      </div>
      <span class="q-label">处理方式</span>
      <div class="q-list" role="radiogroup" aria-label="处理方式">
        <button v-for="row in noShowRows" :key="row.key" class="q-li q-choice" type="button" role="radio"
          :class="{ 'is-on': noShowSelected === row.key, 'is-off': !row.enabled }"
          :aria-checked="noShowSelected === row.key ? 'true' : 'false'" :aria-disabled="row.enabled ? 'false' : 'true'"
          @click="chooseNoShow(row)">
          <span class="q-radio" :class="{ 'is-on': noShowSelected === row.key }"></span>
          <span class="q-li-main"><b>{{ row.title }}</b><span>{{ row.description }}</span></span>
        </button>
      </div>
      <template v-if="noShowResult">
        <span class="q-label">{{ CHANGES_TITLE }}</span>
        <OperationResultList :rows="noShowResult.rows" />
        <p class="q-note-line">{{ noShowResult.note }}</p>
      </template>
      <p class="q-note-line">{{ removalNote }}</p>
      <div class="q-confirm-row">
        <button class="q-secondary" type="button" @click="emit('back')">取消</button>
        <button v-if="noShowSelected === NO_SHOW_REMOVE" class="q-danger" type="button" :disabled="busy" @click="confirmNoShow">
          <OperationIcon name="remove-registration" :size="18" />确认
        </button>
        <button v-else class="q-primary" :class="{ 'is-off': !noShowSelected }" type="button" :aria-disabled="noShowSelected ? 'false' : 'true'"
          :disabled="busy" @click="confirmNoShow">确认</button>
      </div>
    </template>

    <!-- 推进至此位置？, 撤回至等待顺序？ and 补入至游玩位置？ -->
    <template v-else-if="plain">
      <div class="q-dialog-top">
        <h2 class="q-dialog-title"><OperationIcon :name="plain.icon" :size="22" />{{ title }}</h2>
        <p>{{ plain.lead }}</p>
      </div>
      <span class="q-label">{{ CHANGES_TITLE }}</span>
      <OperationResultList :rows="plain.rows" />
      <p v-if="plain.note" class="q-note-line"><DotText :text="plain.note" /></p>
      <p class="q-note-line">{{ affectedOperatorNote(name) }}</p>
      <div class="q-confirm-row">
        <button class="q-secondary" type="button" @click="emit('back')">取消</button>
        <button class="q-primary" type="button" :disabled="busy" @click="send(plain.action)">
          <OperationIcon :name="plain.icon" :size="18" />确认
        </button>
      </div>
    </template>
  </section>
</template>
