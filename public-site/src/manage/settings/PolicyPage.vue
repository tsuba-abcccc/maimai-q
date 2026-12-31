<script setup>
// 由管理端接管的设置 (PolicyPage of ManagementSettingsTab.kt): binding the console takes these
// settings away from the terminal; saved with the policy revision the draft was read at.
import { computed, ref } from 'vue'
import BarButton from '../components/BarButton.vue'
import FullPage from '../components/FullPage.vue'
import NoticeBox from '../components/NoticeBox.vue'
import PageNote from '../components/PageNote.vue'
import RowGroup from '../components/RowGroup.vue'
import SwitchRow from '../components/SwitchRow.vue'
import * as api from '../api.js'
import { canOperate, isPending, state, track } from '../store.js'
import { NO_PERMISSION, POLICY_KEY, UNSUPPORTED_TAKEOVER, copyOf, rememberPageCloser, rememberSettingsBase, sameValue } from './settingsTab.js'

const overview = computed(() => state.overview)
const draft = ref(copyOf(overview.value.terminalPolicy))

/** The draft with the saved policy's revision and binding, to compare the switches alone. */
function draftAgainst(saved) {
  return { ...draft.value, revision: saved.revision, managementAppBound: saved.managementAppBound }
}

const base = rememberSettingsBase(
  (from) => !sameValue(draftAgainst(from.terminalPolicy), from.terminalPolicy),
  (latest) => { draft.value = copyOf(latest.terminalPolicy) }
)
const policy = computed(() => base.value.terminalPolicy)
const editable = computed(() => overview.value.capabilities.terminalPolicyEdit && policy.value.supported && overview.value.terminalOnline && canOperate())
const pending = computed(() => isPending(POLICY_KEY))
const changed = computed(() => !sameValue(draftAgainst(policy.value), policy.value))
const close = rememberPageCloser()
const subtitle = computed(() => {
  if (!policy.value.supported) return null
  return policy.value.managementAppBound ? '管理端已接管这些设置。' : '管理端尚未接管这些设置。'
})

function set(name, value) {
  draft.value = { ...draft.value, [name]: value }
}

function submit(bound) {
  const current = state.overview
  if (!current || !editable.value || pending.value) return
  const sent = bound ? draft.value : policy.value
  const from = base.value
  track(
    {
      operation: !bound ? '解除接管' : policy.value.managementAppBound ? '保存' : '绑定并接管',
      subject: current.venueName,
      success: !bound ? '管理端已解除对这些设置的接管。' : policy.value.managementAppBound ? '设置已保存。' : '管理端已接管这些设置。'
    },
    [POLICY_KEY],
    close,
    () => api.updateTerminalPolicy({
      // The revision the draft was read at (see rememberSettingsBase).
      expectedQueueId: from.queueId,
      expectedPolicyRevision: from.terminalPolicy.revision,
      managementAppBound: bound,
      allowOnlineRegistration: sent.allowOnlineRegistration,
      allowDeferOneRound: sent.allowDeferOneRound,
      allowTemporaryLeave: sent.allowTemporaryLeave,
      oneBotSyncEnabled: sent.oneBotSyncEnabled,
      reason: bound ? '管理端接管设置' : '管理端解除对设置的接管'
    })
  )
}
</script>

<template>
  <FullPage title="由管理端接管的设置" :subtitle="subtitle">
    <template v-if="!policy.supported">
      <NoticeBox :text="UNSUPPORTED_TAKEOVER" tone="warning" />
      <PageNote text="请先将现场终端更新到支持管理端接管的版本。" />
    </template>
    <template v-else>
      <NoticeBox v-if="!overview.capabilities.terminalPolicyEdit" :text="NO_PERMISSION" tone="warning" />
      <NoticeBox v-else-if="!overview.terminalOnline" text="现场终端暂时离线。" tone="warning" />
      <RowGroup :top="14">
        <SwitchRow title="允许线上登记" :checked="draft.allowOnlineRegistration" :enabled="editable && !pending"
          :description="draft.allowOnlineRegistration
            ? '允许玩家在移动设备上创建线上登记，到场后须完成签到。'
            : '玩家仍可在移动设备上查看队列和管理已有登记，但不能创建线上登记。'"
          @change="set('allowOnlineRegistration', $event)" />
        <SwitchRow title="允许暂缓一次" description="开启后，玩家可以跳过一次游玩机会，并保留当前等待顺序。" :checked="draft.allowDeferOneRound"
          :enabled="editable && !pending" @change="set('allowDeferOneRound', $event)" />
        <SwitchRow title="允许暂时离开"
          description="开启后，玩家可以暂时离开现场。暂时离开期间，每次轮到时登记会移至队尾，直到玩家手动取消。累计轮空 3 次后，再次轮到时仍为暂时离开，登记会自动移除。"
          :checked="draft.allowTemporaryLeave" :enabled="editable && !pending" @change="set('allowTemporaryLeave', $event)" />
        <SwitchRow title="QQ Bot 联动" :checked="draft.oneBotSyncEnabled" :enabled="editable && !pending"
          :description="draft.oneBotSyncEnabled
            ? '允许 QQ Bot 读取队列、修改玩家资料，并发送与玩家有关的通知。'
            : 'QQ Bot 无法读取队列或修改资料，也不会补发关闭期间产生的通知。'"
          @change="set('oneBotSyncEnabled', $event)" />
      </RowGroup>
      <PageNote text="接管后，以上设置只能在管理端修改。现场终端仍可调整等待顺序。" />
      <PageNote v-if="policy.managementAppBound && changed" text="解除接管时，未保存的修改会被舍弃。" />
    </template>
    <template v-if="policy.supported" #bottom>
      <BarButton :text="policy.managementAppBound ? '保存' : '绑定并接管'"
        :enabled="editable && !pending && (!policy.managementAppBound || changed)" @click="submit(true)" />
      <BarButton v-if="policy.managementAppBound" text="解除接管" secondary :enabled="editable && !pending" @click="submit(false)" />
    </template>
  </FullPage>
</template>
