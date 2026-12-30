<script setup>
// One machine on the home page, drawn as on the terminal's home page (1.2.0 redraw,
// docs/mockups/web-frame-2026-12.html): the remark in grey before the name, the count line,
// 新登记预计等待 on the right, then the playing position and the waiting positions, each one row as in
// the phone app (PositionRow): its name on the left with 已游玩 under it, its registrations on the
// right. A waiting position's time is in its menu only, as on the terminal's home. The wording comes from the page (`text`), so the
// rules stay where they are.
//
// While the player queues here with 玩家操作现场队列 offered and someone plays on this machine,
// 结束本轮 takes the place of 新登记预计等待 (1.4.1, spec 二.3), drawn as the management app's
// QueueRoundButton; grey, it still answers a tap so that the page can say why.
import DotText from './DotText.vue'
import { ChevronRight } from '@lucide/vue'
import OperationIcon from './OperationIcon.vue'

const props = defineProps({
  machine: { type: Object, required: true },
  // Functions of the page: playingStatus, playingOvertime, positionLabel,
  // registrationLabel, tileKind, isSelf, isNew, previewState, countLine, newWaitText,
  // stoppedReason, closingGrace, closingSoon, stale, roundButton (machineRoundButton or null).
  text: { type: Object, required: true }
})

const emit = defineEmits(['machine', 'position', 'registration', 'preview', 'round'])

function remarkParts(name) {
  const index = name.lastIndexOf('·')
  return index > 0 ? { remark: name.slice(0, index), name: name.slice(index + 1) } : { remark: '', name }
}

// A number stays with its unit when the narrow column wraps (positionSubKeptTogether of the apps).
function keptTogether(status) {
  return status.replace(/(\d+) (小时|分钟)/g, '$1\u00a0$2')
}
</script>

<template>
  <section class="q-machine" :aria-label="machine.name">
    <div class="q-m-head">
      <div>
        <button class="q-m-title" type="button" :aria-label="`查看 ${machine.name} 详情`" @click="emit('machine', machine)">
          <!-- One text: the interpunct with its spacing is one character wide, with nothing added on either side. -->
          <span class="q-m-name"><template v-if="remarkParts(machine.name).remark"><span class="q-remark">{{ remarkParts(machine.name).remark }}</span><span class="q-dot">·</span></template><b>{{ remarkParts(machine.name).name }}</b></span>
          <ChevronRight :size="18" aria-hidden="true" />
        </button>
        <div class="q-m-count"><DotText :text="text.countLine(machine)" /></div>
      </div>
      <button v-if="text.roundButton?.(machine)" class="q-m-round" :class="{ 'is-off': !text.roundButton(machine).enabled }"
        type="button" :aria-disabled="text.roundButton(machine).enabled ? 'false' : 'true'" @click="emit('round', machine)">
        <OperationIcon :name="text.roundButton(machine).icon || 'end-round'" :size="16" />{{ text.roundButton(machine).title || '结束本轮' }}
      </button>
      <div v-else-if="machine.operational && text.newWaitText(machine)" class="q-m-wait">
        <span>新登记预计等待</span>
        <b :class="{ 'is-soon': text.newWaitText(machine) === '很快可以游玩' }">{{ text.newWaitText(machine) }}</b>
      </div>
    </div>

    <div v-if="!machine.synced" class="q-m-msg t-gray">
      <b>尚未同步这台机台</b>
      <span>现场终端尚未上传这台机台的状态。</span>
    </div>

    <template v-else>
    <div v-if="!machine.operational" class="q-m-msg t-warn">
      <b>机台已停止使用</b>
      <span>玩家仍可退出排队或将登记转至其他机台。未签到的线上登记暂不能转至其他机台。待签到计时暂停，恢复正常使用后会从头开始。</span>
    </div>
    <div v-else-if="text.closingGrace()" class="q-m-msg t-warn">
      <b>今日营业时间已结束</b>
      <span>所有机台均无登记时，登记排队会自动关闭。如果闭店 20 分钟后仍有登记，剩余的登记会自动移除，登记排队随之关闭。</span>
    </div>
    <div v-else-if="text.closingSoon()" class="q-m-msg t-warn">
      <b>将在 30 分钟内闭店</b>
      <span>请确认是否能在闭店前轮到游玩。</span>
    </div>
    <div class="q-positions">
      <div
        class="q-pos is-playing"
        :class="{ 'is-over': text.playingOvertime(machine) }"
        :role="machine.playing.length ? 'button' : undefined"
        :tabindex="machine.playing.length ? 0 : undefined"
        @click="machine.playing.length && emit('position', machine, null)"
        @keydown.enter.self.prevent="machine.playing.length && emit('position', machine, null)"
      >
        <div class="q-pos-side">
          <b>游玩位置 {{ machine.id }}</b>
          <span v-if="machine.playing.length && text.playingStatus(machine)">{{ keptTogether(text.playingStatus(machine)) }}</span>
        </div>
        <div v-if="!machine.playing.length" class="q-pos-empty">暂无登记</div>
        <div v-else class="q-tiles">
          <button
            v-for="(registration, index) in machine.playing"
            :key="registration.registrationId || `playing-${machine.id}-${index}`"
            class="q-tile"
            :class="[`k-${text.tileKind(registration, machine)}`, { 'is-self': text.isSelf(registration), 'is-new': text.isNew(registration) }]"
            type="button"
            @click.stop="emit('registration', { machine, registration, playing: true })"
          >
            <span class="q-tile-text">
              <b>{{ registration.displayId }}</b>
              <span><DotText :text="text.registrationLabel(registration, machine)" /></span>
            </span>
          </button>
        </div>
      </div>

      <div
        v-for="(position, index) in machine.waitingPositions"
        :key="position.positionId || `${machine.id}-${index}`"
        class="q-pos"
        :role="position.registrations.length ? 'button' : undefined"
        :tabindex="position.registrations.length ? 0 : undefined"
        @click="position.registrations.length && emit('position', machine, position)"
        @keydown.enter.self.prevent="position.registrations.length && emit('position', machine, position)"
      >
        <div class="q-pos-side"><b><DotText :text="text.positionLabel(machine, position, index)" /></b></div>
        <div class="q-tiles">
          <button
            v-for="(registration, registrationIndex) in position.registrations"
            :key="registration.registrationId || `${machine.id}-${index}-${registrationIndex}`"
            class="q-tile"
            :class="[`k-${text.tileKind(registration, machine)}`, { 'is-self': text.isSelf(registration), 'is-new': text.isNew(registration) }]"
            type="button"
            @click.stop="emit('registration', { machine, registration, position, index })"
          >
            <span class="q-tile-text">
              <b>{{ registration.displayId }}</b>
              <span><DotText :text="text.registrationLabel(registration, machine)" /></span>
            </span>
          </button>
          <button
            v-for="preview in position.pairedPreviews || []"
            :key="`paired-${preview.registrationId}`"
            class="q-tile k-preview"
            type="button"
            @click.stop="emit('preview', machine, preview)"
          >
            <span class="q-tile-text">
              <b>{{ preview.displayId }}</b>
              <span><DotText :text="text.previewState(preview)" /></span>
            </span>
          </button>
          <div v-if="position.commonPlayPreview" class="q-tile k-preview">
            <span class="q-tile-text">
              <b>{{ position.commonPlayPreview.displayId }}</b>
              <span>共同游玩预览</span>
            </span>
          </div>
        </div>
      </div>
    </div>
    </template>
  </section>
</template>
