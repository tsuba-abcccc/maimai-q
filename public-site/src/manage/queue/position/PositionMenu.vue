<script setup>
// 位置菜单 as the terminal's and the management app's (PositionMenu of
// ManagementQueuePositionSheet.kt, 2026-12-22): the position's name; its play time or wait as
// plain text; its registrations as one list (顺序 N, each opens its own menu); under a line the
// round buttons that arrange it (转至, 组成 or 解除固定组合) and 允许后方的登记越过; the grey band
// folded per “……时” cell (结束本轮 or 进入游玩位置, 推进 or 撤回, 未到场 with 移除 under it); 取消.
// Emits `step` with the step chosen.
import DotText from '../../../queue/DotText.vue'
import { computed, inject } from 'vue'
import Icon from '../../components/Icon.vue'
import MenuBand from '../../components/MenuBand.vue'
import MenuCircleRow from '../../components/MenuCircleRow.vue'
import RowGroup from '../../components/RowGroup.vue'
import SheetTextButton from '../../components/SheetTextButton.vue'
import { joinDetail, sendAllowsPassing, shownTick, state } from '../../store.js'
import { QUEUE_MACHINE_STOPPED_REASON, QUEUE_NO_EDIT_REASON } from '../sheetScope.js'
import { QUEUE_WAITING_REASON } from '../queueFlows.js'
import { transferLabel } from '../queueSheets.js'
import { CORRECTION_SECTION_TITLE, NO_SHOW_SECTION_TITLE, UNCERTAIN_WAIT_NOTE, formatPositionWaitEstimate, soloPassingStatusText } from '../queueTexts.js'
import {
  passingState,
  playedMinutes,
  positionName as namePosition,
  positionNameOf,
  preferenceLabel,
  shownPositions
} from '../queueTab.js'
import PassingTick from '../flows/PassingTick.vue'

const titleId = inject('managementSheetTitleId', null)
const props = defineProps({
  scope: { type: Object, required: true },
  machine: { type: Object, required: true },
  /** The waiting position (from 1); null the playing position. */
  index: { type: Number, default: null },
  registrations: { type: Array, required: true },
  /** positionRules(…). */
  rules: { type: Object, required: true },
  /** The open cell of the band, kept by the sheet so that it stays open on the way back. */
  bandOpen: { type: String, default: null }
})
const emit = defineEmits(['step', 'update:bandOpen'])

const playing = computed(() => props.index === null)
const name = computed(() => namePosition(props.scope.overview, props.machine, props.index))
const playingLabel = computed(() => positionNameOf(props.machine, null))
const pending = computed(() => props.registrations.some((registration) => registration.pendingCheckIn))
const group = computed(() => props.registrations.length > 1)
const names = computed(() => props.registrations.map((registration) => registration.displayId).join('、'))
const isPair = computed(() => props.registrations.length === 2 && props.registrations.every((registration) => registration.fixedPair))
const isPhysicalWaitingPosition = computed(() => !playing.value && props.index !== null && props.machine.waitingPositions.some((position) =>
  position.index === props.index && position.registrations.map((registration) => registration.registrationId).join('|') ===
    props.registrations.map((registration) => registration.registrationId).join('|')
))
const soloAlone = computed(() => {
  const single = props.registrations.length === 1 ? props.registrations[0] : null
  return single && !single.fixedPair && single.preference === 'SOLO' ? single : null
})

function step(kind) {
  emit('step', { kind })
}

// Its play time, more than 20 minutes in orange; or its wait as the row of the tab shows it
// (timed with the previews of a pair).
const shown = computed(() => (playing.value
  ? null
  : shownPositions(props.scope.overview, props.machine).find((position) => position.ownIndex === props.index) || null))
const headline = computed(() => {
  const machine = props.machine
  if (playing.value) {
    const minutes = playedMinutes(machine, props.scope.nowMillis)
    return { text: minutes ? `已游玩 ${minutes} 分钟` : '本轮刚刚开始', color: minutes > 20 ? 'var(--absence)' : 'var(--text)' }
  }
  if (!machine.operational) return { text: '机台恢复正常使用后重新估算', color: 'var(--text)' }
  if (props.registrations.some((registration) => registration.temporarilyAway)) return { text: '暂时离开，无法估算', color: 'var(--text)' }
  return { text: formatPositionWaitEstimate(shown.value?.estimatedWaitMinutes ?? null, shown.value?.estimatedWaitUncertain === true), color: 'var(--text)' }
})
const overtime = computed(() => playing.value && props.machine.operational && (playedMinutes(props.machine, props.scope.nowMillis) ?? 0) > 20)
const uncertain = computed(() => !playing.value && props.machine.operational && shown.value?.estimatedWaitUncertain === true &&
  !props.registrations.some((registration) => registration.temporarilyAway))
// While it lets others pass: who passes it, now or next, or only that it is turned on.
const passingLine = computed(() => {
  if (props.machine.capacity !== 2 || playing.value) return null
  const on = isPair.value ? props.registrations.every((registration) => registration.allowsPassing) : soloAlone.value?.allowsPassing === true
  if (!on) return null
  return soloPassingStatusText(passingState(props.scope.overview, props.registrations[0].registrationId), isPair.value)
})

// The registrations as one list; a row opens that registration's menu. 顺序 N counts the whole
// waiting order, not the place inside the position (maintainer 2026-12-22).
function orderOf(registration) {
  const at = props.machine.waiting.findIndex((item) => item.registrationId === registration.registrationId)
  return at >= 0 ? at + 1 : null
}
function statusOf(registration) {
  if (registration.pendingCheckIn) return { text: '待签到', color: 'var(--online)', tint: 'var(--onlineBg)', strong: true }
  if (registration.deferredOnce) return { text: '将暂缓一次', color: 'var(--absence)', strong: true }
  if (registration.skipsOneTurn) return { text: '将轮空一次', color: 'var(--absence)', strong: true }
  if (registration.temporarilyAway) return { text: '暂时离开', color: 'var(--absence)', strong: true }
  if (registration.noShowCount > 0) return { text: `未到场 ${registration.noShowCount} 次`, color: 'var(--noshow)', tint: 'var(--noshowBg)', strong: true }
  if (props.registrations.length === 1) return { text: preferenceLabel(registration.preference), color: 'var(--text2)' }
  return null
}

// The round buttons that arrange the position: 转至, 组成 or 解除固定组合.
const actions = computed(() => {
  const rules = props.rules
  const others = props.scope.otherMachines(props.machine)
  const list = []
  if (rules.transferReason !== null) {
    list.push({
      key: 'transfer', title: transferLabel(others), description: rules.transferReason, enabled: !rules.transferReason, icon: 'transfer',
      run: () => step('transfer')
    })
  }
  if (rules.pairReason !== null) {
    list.push({
      key: 'pair', title: '组成固定组合', description: rules.pairReason, enabled: !rules.pairReason, icon: 'form-pair',
      run: () => step(props.registrations.length === 2 ? 'pairConfirm' : 'friendMethod')
    })
  }
  if (rules.releaseReason !== null) {
    list.push({
      key: 'release', title: '解除固定组合', description: rules.releaseReason, enabled: !rules.releaseReason, icon: 'dissolve-pair',
      run: () => step('release')
    })
  }
  return list
})

// 允许后方的登记越过 under the round buttons, as the terminal's position menu: a fixed pair's box,
// or that of a 单人游玩 registration alone in its position, at a waiting position of a machine for
// two without a pending online registration, where the terminal carries it out.
const passingOffered = computed(() => {
  if (playing.value || pending.value || props.machine.capacity !== 2) return false
  const capabilities = props.scope.overview.capabilities
  if (isPair.value) return capabilities.fixedPairPassingEdit
  if (soloAlone.value) return capabilities.allowsPassingEdit
  return false
})
const ids = computed(() => props.registrations.map((registration) => registration.registrationId))
// The value tapped stays shown until the overview shows it or the operation failed; no other tap
// is taken while it is with the terminal.
const passingChecked = computed(() => {
  const actual = isPair.value ? props.registrations.every((registration) => registration.allowsPassing) : soloAlone.value?.allowsPassing === true
  return shownTick(ids.value[0], actual)
})
const passingReason = computed(() => {
  if (!props.scope.canEdit) return QUEUE_NO_EDIT_REASON
  if (!props.machine.operational) return QUEUE_MACHINE_STOPPED_REASON
  if (state.pending.some((operation) => operation.keys.some((key) => ids.value.includes(key)))) return QUEUE_WAITING_REASON
  return ''
})
function togglePassing() {
  // A tick box: the menu stays open and shows the new state once the terminal has it.
  sendAllowsPassing(props.machine.id, props.registrations, !passingChecked.value, joinDetail(names.value, name.value))
}

// The grey band, every cell folded to its title (maintainer 2026-12-22).
function bandButton(text, icon, run, reason, kind = 'danger') {
  return reason ? { text, icon, kind: 'disabled', reason } : { text, icon, kind, run }
}
const bandCells = computed(() => {
  const rules = props.rules
  const machine = props.machine
  const scope = props.scope
  const cells = []
  if ((playing.value || rules.isNext) && machine.playing.length) {
    cells.push({
      title: playing.value ? '游玩结束时' : '游玩开始时',
      description: playing.value ? `结束${playingLabel.value} 的本轮游玩。` : '上一组游玩结束后，点按“结束本轮”，选择开始下一轮。',
      button: bandButton('结束本轮', 'end-round', () => scope.go({ kind: 'endRound', machineId: machine.id }), rules.playReason || null, 'primary')
    })
  } else if ((playing.value && machine.waiting.length) || rules.isNext) {
    cells.push({
      title: playing.value ? '下一组玩家开始游玩时' : '游玩开始时',
      description: `将下一组可以游玩的登记移入${playingLabel.value}。`,
      button: bandButton(`进入${playingLabel.value}`, 'enter-playing', () => scope.go({ kind: 'enterPlaying', machineId: machine.id }), rules.enterReason || null, 'primary')
    })
  }
  const reason = rules.noShowReason
  if (reason !== null && reason !== undefined) {
    const removeTitle = group.value ? '移除这组登记' : '移除登记'
    cells.push({
      title: NO_SHOW_SECTION_TITLE,
      description: reason || `由现场其他玩家记录未到场，并处理${group.value ? '这组登记' : '这份登记'}。`,
      button: bandButton(group.value ? '这组玩家未到场' : '这名玩家未到场', 'no-show', () => step('noShow'), reason || null),
      // Removing is the lesser choice under 未到场 (maintainer 2026-12-21).
      textAction: scope.canEdit
        ? { text: removeTitle, icon: 'remove-registration', kind: 'danger', run: () => step('remove') }
        : { text: removeTitle, icon: 'remove-registration', kind: 'disabled', reason: QUEUE_NO_EDIT_REASON }
    })
  }
  if (rules.canAdvance) {
    cells.push({
      title: CORRECTION_SECTION_TITLE,
      hideTitleIcon: true,
      description: `将这个位置中的登记移入${playingLabel.value}，补记之前已完成的游玩轮次。`,
      button: bandButton('推进至此位置', 'advance-to-position', () => step('advance'), rules.playReason || null),
      additionalDescription: '拖动等待位置的标题，即可交换它们的先后。'
    })
  } else if (rules.canWithdraw) {
    cells.push({
      title: CORRECTION_SECTION_TITLE,
      hideTitleIcon: true,
      description: group.value
        ? `将整组按原顺序撤回至队首，${playingLabel.value} 会保持空缺。`
        : `将这份登记撤回至队首，${playingLabel.value} 会保持空缺。`,
      button: bandButton('撤回至等待顺序', 'return-to-waiting', () => step('withdraw'), rules.playReason || null)
    })
  } else if (isPhysicalWaitingPosition.value && machine.waitingPositions.length >= 2) {
    cells.push({
      title: CORRECTION_SECTION_TITLE,
      hideTitleIcon: true,
      description: '拖动等待位置的标题，即可交换它们的先后。',
      button: null
    })
  }
  return cells
})
</script>

<template>
  <h2 :id="titleId" class="q-pos-name"><DotText :text="name" /></h2>
  <p v-if="!registrations.length" class="q-pos-empty">这个位置当前没有登记。</p>
  <template v-else>
    <p class="m-menu-headline q-pos-headline" :style="{ color: headline.color }"><DotText :text="headline.text" /></p>
    <p v-if="overtime" class="m-menu-note" style="color: var(--absence)">本轮已超过 20 分钟，请确认游玩是否已结束。</p>
    <p v-if="isPair" class="m-menu-second">固定组合</p>
    <p v-if="uncertain" class="m-menu-note"><DotText :text="UNCERTAIN_WAIT_NOTE" /></p>
    <p v-if="passingLine" class="m-menu-note"><DotText :text="passingLine.before" /><span v-if="passingLine.highlighted" class="q-blue"><DotText :text="passingLine.highlighted" /></span><DotText :text="passingLine.after" /></p>
    <div class="q-members">
      <button v-for="registration in registrations" :key="registration.registrationId" type="button" class="q-member"
        :style="statusOf(registration)?.tint ? { background: statusOf(registration).tint } : null"
        @click="scope.go({ kind: 'registration', machineId: machine.id, registrationId: registration.registrationId })">
        <span v-if="orderOf(registration) !== null" class="q-member-order">顺序 {{ orderOf(registration) }}</span>
        <span class="q-member-name">{{ registration.displayId }}</span>
        <span v-if="statusOf(registration)" class="q-member-status"
          :style="{ color: statusOf(registration).color, fontWeight: statusOf(registration).strong ? 500 : 400 }"><DotText :text="statusOf(registration).text" /></span>
        <Icon name="chevron" :size="13.76" class="q-chevron" />
      </button>
    </div>
  </template>
  <template v-if="actions.length || passingOffered">
    <div class="q-line"></div>
    <MenuCircleRow v-if="actions.length" :actions="actions" @select="(action) => action.run()"
      @disabled="(action) => scope.explain(action.title, action.description, action.icon)" />
    <RowGroup v-if="passingOffered" :top="actions.length ? 14 : 0">
      <PassingTick :scope="scope" :checked="passingChecked" :fixed-pair="isPair" :reason="passingReason" @toggle="togglePassing" />
    </RowGroup>
  </template>
  <MenuBand :cells="bandCells" :open="bandOpen" @update:open="(value) => emit('update:bandOpen', value)"
    @action="(cell, button) => button.run()" @disabled="(button) => scope.explain(button.text, button.reason, button.icon)" />
  <SheetTextButton text="取消" @click="scope.close()" />
</template>

<style scoped>
.q-pos-name { margin: 0; font-size: 18.92px; font-weight: 600; line-height: 28px; }
.q-pos-headline { margin-top: 6.88px; }
.q-pos-empty { margin: 6.88px 0 0; font-size: 12.04px; color: var(--text2); line-height: 20px; }
.q-blue { color: var(--blue); font-weight: 500; }
.q-members { margin-top: 12px; border-radius: 12px; box-shadow: inset 0 0 0 1px var(--sep); overflow: hidden; }
.q-member { position: relative; display: flex; align-items: center; gap: 8.6px; width: 100%; min-height: 41.28px; padding: 0 8.6px 0 12.04px; text-align: left; }
.q-member + .q-member::before { content: ""; position: absolute; left: 0; right: 0; top: 0; height: 1px; background: var(--hair); }
.q-member-order { width: 39.56px; flex: none; font-size: 10.32px; font-weight: 500; color: var(--text3); }
.q-member-name { flex: 1; min-width: 0; font-size: 12.9px; font-weight: 500; line-height: 19px; overflow: hidden; text-overflow: ellipsis; white-space: nowrap; }
.q-member-status { flex: none; font-size: 10.32px; }
.q-chevron { color: var(--faint); }
.q-line { height: 1px; background: var(--hair); margin: 17.2px 0 15.48px; }
@media (min-width: 900px) {
  .q-pos-name { font-size: 18.92px; }
}
</style>
