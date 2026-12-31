<script setup>
import { takeoverReason } from '../operationAccess.js'
// The page of one profile (ManagementProfilePage; mockups m_profile_page and C5), laid out as the
// player app's 玩家资料: every row opens its own page; the two switches save when tapped; the
// 账户与登录 group (修改密码, 在所有设备上退出登录, 解除玩家账户绑定) only for a bound profile.
import DotText from '../../queue/DotText.vue'
import { computed, ref, watch } from 'vue'
import AppSheet from '../components/AppSheet.vue'
import Avatar from '../components/Avatar.vue'
import PageNote from '../components/PageNote.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import SheetNotice from '../components/SheetNotice.vue'
import SheetActions from '../components/SheetActions.vue'
import SheetText from '../components/SheetText.vue'
import SheetTitle from '../components/SheetTitle.vue'
import SwitchRow from '../components/SwitchRow.vue'
import ChoiceList from '../components/ChoiceList.vue'
import * as api from '../api.js'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { canOperate, direct, isPending, joinDetail, open, state, track } from '../store.js'
import { setProfileBlocked } from '../settings/playerQueueActions.js'
import ProfileDetailRow from './ProfileDetailRow.vue'
import ProfileFullPage from './ProfileFullPage.vue'
import ProfileGonePage from './ProfileGonePage.vue'
import GenderMark from '../../queue/GenderMark.vue'
import {
  PROFILE_FIELD_NICKNAME, PROFILE_FIELD_PASSWORD, PROFILE_FIELD_PREFERENCE, PROFILE_FIELD_QQ,
  closeProfilePages, findProfile, genderWord, preferenceWord, qqVisibilityWord, submitProfile
} from './profilesTab.js'

const props = defineProps({ page: { type: Object, required: true } })

const profile = computed(() => findProfile(props.page.profileId))
const capabilities = computed(() => state.overview?.capabilities || {})
const pending = computed(() => Boolean(profile.value) && isPending(profile.value.id))
// Without a network every operation is unavailable (plan 二): the rows are grey as while pending.
const editable = computed(() => Boolean(capabilities.value.profileEditAll) && !pending.value && canOperate())
const accountEditable = computed(() => Boolean(capabilities.value.profileResetPassword) && !pending.value && canOperate())
const deleteReason = computed(() => takeoverReason(state.overview, capabilities.value.profileDelete))
const deletable = computed(() => !deleteReason.value && !pending.value && canOperate())
// The additions need a terminal that carries them out (功能审查后的调整): grey with the reason.
const signOutUpdated = computed(() => capabilities.value.playerAccountSignOut === true)
const unbindUpdated = computed(() => capabilities.value.playerAccountUnbind === true)

// Devices that keep this unbound profile (1.4.0); the row is shown only while some do.
const keptOn = computed(() => (profile.value && !profile.value.webAccountBound ? profile.value.memoryDeviceCount || 0 : 0))

/** delete | signOut | unbind | forget, or null. */
const sheet = ref(null)

// What a switch was set to while the terminal is waited for and the data read again after it, so
// that it does not spring back meanwhile; the profile's own value otherwise.
const visitsOpen = ref(false)
watch(() => profile.value?.id, () => { visitsOpen.value = false })
const venueVisitVisibilityRequested = ref(null)
const editingRequested = ref(null)
watch([() => profile.value?.id, () => profile.value?.venueVisitVisibility], () => { venueVisitVisibilityRequested.value = null })
watch([() => profile.value?.id, () => profile.value?.terminalEditingAllowed], () => { editingRequested.value = null })
// 允许操作现场队列 (玩家操作现场队列, 1.4.0): the same as 不允许操作的玩家 in 设置, done by the server.
const queueActionsRequested = ref(null)
watch([() => profile.value?.id, () => profile.value?.playerQueueActionsBlocked], () => { queueActionsRequested.value = null })
// A refused change shows the profile's own value again; a done one is replaced by the read data
// when it arrives (the watches above).
watch(() => state.banner, (banner) => {
  if (banner?.kind === 'FAILURE') {
    venueVisitVisibilityRequested.value = null
    editingRequested.value = null
    queueActionsRequested.value = null
  }
})
const venueVisitVisibilityShown = computed(() => venueVisitVisibilityRequested.value ?? profile.value?.venueVisitVisibility)
const venueVisitChoices = computed(() => [
  { key: 'PRIVATE', value: '不公开', title: '不公开', description: '现场终端不显示机厅使用记录，管理员仍可查看。', enabled: editable.value },
  { key: 'FREQUENT', value: '最近 30 天到访的机厅', title: '仅公开最近 30 天到访的机厅', description: '按到访次数排序，不显示次数和时间。', enabled: editable.value },
  { key: 'FULL', value: '完整机厅使用情况', title: '公开完整机厅使用情况', description: '显示有使用记录的机厅、累计使用次数和最近到访时间。', enabled: editable.value }
])
const editingShown = computed(() => editingRequested.value ?? profile.value?.terminalEditingAllowed)
const queueActionsShown = computed(() => queueActionsRequested.value ?? profile.value?.playerQueueActionsBlocked === false)

const qqValue = computed(() => [profile.value.qqNumber ?? '未填写', qqVisibilityWord(profile.value.qqVisibility)].filter((part) => part !== null).join('·'))

function openField(field) {
  open({ kind: 'profileField', profileId: profile.value.id, field })
}

function setVenueVisitVisibility(value) {
  visitsOpen.value = false
  if (value === venueVisitVisibilityShown.value) return
  venueVisitVisibilityRequested.value = value
  submitProfile(profile.value, { venueVisitVisibility: value })
}

function setEditing(value) {
  editingRequested.value = value
  submitProfile(profile.value, { terminalEditingAllowed: value })
}

function setQueueActionsAllowed(value) {
  queueActionsRequested.value = value
  setProfileBlocked(profile.value, !value)
}

function showSheet(kind, allowed) {
  if (allowed) sheet.value = kind
}

function deleteProfile() {
  if (!deletable.value) return
  const current = profile.value
  sheet.value = null
  if (!current) return
  track(
    { operation: '删除玩家资料', subject: current.nickname, success: '玩家资料已删除，玩家账户和现有会话已失效。' },
    [current.id],
    () => closeProfilePages(current.id),
    () => api.deleteProfile(current.id, {
      expectedProfileRevision: current.profileRevision,
      expectedUpdatedAtMillis: current.updatedAtMillis
    })
  )
}

function signOutEverywhere() {
  const current = profile.value
  sheet.value = null
  if (!current) return
  // Done by the server alone: green at once.
  direct(
    { operation: '在所有设备上退出登录', subject: current.nickname, success: '已在所有设备上退出登录。' },
    async () => {
      const count = await api.signOutEverywhere(current.id)
      return joinDetail(current.nickname, count === null ? '' : `${count} 台设备`)
    }
  )
}

function forgetEverywhere() {
  const current = profile.value
  sheet.value = null
  if (!current) return
  // Done by the server alone: green at once.
  direct(
    { operation: '在所有设备上取消记住', subject: current.nickname, success: '已在所有设备上取消记住这份玩家资料。' },
    async () => {
      const count = await api.forgetProfileEverywhere(current.id)
      return joinDetail(current.nickname, count === null ? '' : `${count} 台设备`)
    }
  )
}

function unbind() {
  const current = profile.value
  sheet.value = null
  if (!current) return
  track(
    { operation: '解除玩家账户绑定', subject: current.nickname, success: '玩家账户绑定已解除。' },
    [current.id],
    null,
    () => api.unbindAccount(current.id)
  )
}
</script>

<template>
  <ProfileGonePage v-if="!profile" />
  <ProfileFullPage v-else>
    <div class="m-profile-head">
      <Avatar :profile="profile" :size="72" :font-size="24.08" />
      <div class="m-profile-head-name">
        <span class="m-profile-head-nickname">{{ profile.nickname }}</span>
        <GenderMark :gender="profile.gender" />
      </div>
      <div v-if="profile.publicPlayerId" class="m-profile-head-detail">玩家编号 {{ profile.publicPlayerId }}</div>
    </div>

    <template v-if="state.instance">
      <PageNote v-if="state.venues.length > 1" text="所有机厅共用这份玩家资料。修改或删除资料会影响所有机厅。" />
      <RowGroup><ProfileDetailRow label="机厅使用情况" :enabled="canOperate()" @click="open({kind:'venueUsage', id:profile.id, name:profile.nickname})" /></RowGroup>
    </template>
    <SectionLabel text="资料与偏好" />
    <RowGroup>
      <ProfileDetailRow label="昵称和性别" :value="`${profile.nickname}·${genderWord(profile.gender)}`" :enabled="editable" @click="openField(PROFILE_FIELD_NICKNAME)" />
      <ProfileDetailRow label="QQ 号" :value="qqValue" :enabled="editable" @click="openField(PROFILE_FIELD_QQ)" />
      <ProfileDetailRow label="默认游玩偏好" :value="preferenceWord(profile.defaultPreference)" :enabled="editable" @click="openField(PROFILE_FIELD_PREFERENCE)" />
    </RowGroup>

    <!-- Both switches only apply to a profile with a player account: an unbound profile can always
         be edited on the terminal, and the server keeps its visited venues public. Each switch
         sends only its own field. -->
    <template v-if="profile.webAccountBound">
      <SectionLabel text="隐私与权限" />
      <RowGroup>
        <ProfileDetailRow label="公开机厅到访情况" :enabled="editable" :aria-expanded="visitsOpen"
          :value="venueVisitChoices.find(choice => choice.key === venueVisitVisibilityShown)?.value"
          @click="visitsOpen = !visitsOpen" />
      </RowGroup>
      <ChoiceList v-if="visitsOpen" aria-label="公开机厅到访情况" :choices="venueVisitChoices" :selected="venueVisitVisibilityShown" @select="setVenueVisitVisibility" />
      <RowGroup>
        <SwitchRow title="允许现场终端编辑资料" description="关闭后，在现场终端编辑这份资料前，须由玩家本人扫码认证；玩家本人和管理端可以直接修改。"
          :checked="editingShown" :enabled="editable" @change="setEditing" />
      </RowGroup>

      <!-- C5: 修改密码, then the two new rows. -->
      <SectionLabel text="账户与登录" />
      <RowGroup>
        <ProfileDetailRow label="修改密码" :enabled="accountEditable" @click="openField(PROFILE_FIELD_PASSWORD)" />
        <ProfileDetailRow label="在所有设备上退出登录" :value="profile.accountSessionCount > 0 ? `${profile.accountSessionCount} 台设备` : ''" :enabled="accountEditable && signOutUpdated"
          :reason="accountEditable && !signOutUpdated ? TERMINAL_NOT_UPDATED : null" reason-title="暂不能在所有设备上退出登录" @click="showSheet('signOut', accountEditable && signOutUpdated)" />
        <!-- Hidden where the server does not keep the list. -->
        <SwitchRow v-if="profile.playerQueueActionsBlocked !== null" title="允许使用移动设备操作队列"
          description="关闭后，这名玩家不能使用移动设备操作队列，仍可操作自己的登记。"
          :checked="queueActionsShown" :enabled="canOperate()" @change="setQueueActionsAllowed" />
        <ProfileDetailRow label="解除玩家账户绑定" danger :enabled="editable && unbindUpdated"
          :reason="editable && !unbindUpdated ? TERMINAL_NOT_UPDATED : null" reason-title="暂不能解除玩家账户绑定" @click="showSheet('unbind', editable && unbindUpdated)" />
      </RowGroup>
    </template>

    <!-- 在此设备上记住这份资料 (1.4.0): devices keep this profile without an account. -->
    <template v-else-if="keptOn > 0">
      <RowGroup>
        <ProfileDetailRow label="在所有设备上取消记住" :value="`${keptOn} 台设备`" :enabled="accountEditable" @click="showSheet('forget', accountEditable)" />
      </RowGroup>
      <PageNote :text="`当前有 ${keptOn} 台设备记住了这份玩家资料。取消后，这些设备上的“我的排队”将不再显示这份资料的登记，也不再接收这份资料的排队通知。`" class="m-profile-kept-note" />
    </template>

    <RowGroup>
      <button type="button" class="m-profile-delete" :disabled="!deletable" @click="showSheet('delete', deletable)">删除玩家资料</button>
    </RowGroup>
    <PageNote v-if="deleteReason" :text="deleteReason" />
    <div class="m-profile-end"></div>
  </ProfileFullPage>

  <AppSheet v-if="profile && sheet === 'delete'" label="删除玩家资料？" @close="sheet = null">
    <SheetTitle title="删除玩家资料？" />
    <SheetText :text="`确认后，所有机厅共用的“${profile.nickname}”的玩家资料会被删除，玩家账户和现有登录会话也会失效。这份资料仍有登记在排队时，现场终端会拒绝删除。`" />
    <SheetNotice text="此操作无法撤销。" danger />
    <SheetActions confirm-text="删除玩家资料" danger :enabled="deletable" @confirm="deleteProfile" @cancel="sheet = null" />
  </AppSheet>

  <AppSheet v-if="profile && sheet === 'signOut'" label="在所有设备上退出登录？" @close="sheet = null">
    <SheetTitle title="在所有设备上退出登录？" />
    <SheetText :text="`确认后，“${profile.nickname}”在所有设备上的登录状态将立即失效。`" />
    <SheetActions confirm-text="在所有设备上退出登录" :enabled="accountEditable" @confirm="signOutEverywhere" @cancel="sheet = null" />
  </AppSheet>

  <AppSheet v-if="profile && sheet === 'forget'" label="在所有设备上取消记住这份玩家资料？" @close="sheet = null">
    <SheetTitle title="在所有设备上取消记住这份玩家资料？" />
    <SheetText :text="`确认后，记住“${profile.nickname}”这份玩家资料的设备会立即取消记住。玩家资料和登记不受影响。`" />
    <SheetActions confirm-text="在所有设备上取消记住" :enabled="accountEditable" @confirm="forgetEverywhere" @cancel="sheet = null" />
  </AppSheet>

  <AppSheet v-if="profile && sheet === 'unbind'" label="解除玩家账户绑定？" @close="sheet = null">
    <SheetTitle title="解除玩家账户绑定？" />
    <SheetText :text="`确认后，“${profile.nickname}”的玩家资料会保留为本地玩家资料，玩家账户和现有登录会话会失效。`" />
    <SheetActions confirm-text="解除玩家账户绑定" danger :enabled="editable" @confirm="unbind" @cancel="sheet = null" />
  </AppSheet>
</template>

<style scoped>
:deep([aria-expanded="true"] .m-chevron) { transform: rotate(90deg); }
.m-profile-head { display: flex; flex-direction: column; align-items: center; padding-top: 4px; }
.m-profile-head-name { display: flex; align-items: baseline; justify-content: center; max-width: 100%; margin-top: 8px; font-size: 14.62px; }
.m-profile-head-nickname { min-width: 0; font-size: 14.62px; font-weight: 600; line-height: 22px; overflow-wrap: anywhere; text-align: center; }
.m-profile-head-detail { font-size: 10.32px; color: var(--text2); line-height: 18px; margin-top: 2px; text-align: center; }
.m-profile-delete { display: flex; align-items: center; justify-content: center; width: 100%; min-height: 52px; font-size: 12.9px; color: var(--red); }
.m-profile-delete:disabled { color: var(--text3); }
.m-profile-kept-note { margin-top: 5px; }
.m-profile-end { height: 8px; }
</style>
