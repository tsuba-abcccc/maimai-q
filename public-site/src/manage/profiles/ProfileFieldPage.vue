<script setup>
// The page of one row of a profile (ManagementProfileFieldPage; field: nickname, qq, preference or
// password), with its own button at the bottom that sends only this change.
import { computed, nextTick, ref, watch } from 'vue'
import BarButton from '../components/BarButton.vue'
import FieldHelp from '../components/FieldHelp.vue'
import InputField from '../components/InputField.vue'
import RadioRow from '../components/RadioRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import * as api from '../api.js'
import { TERMINAL_NOT_UPDATED } from '../model.js'
import { back, canOperate, direct, isPending, state, track } from '../store.js'
import ProfileFullPage from './ProfileFullPage.vue'
import ProfileGenderCells from './ProfileGenderCells.vue'
import ProfileGonePage from './ProfileGonePage.vue'
import {
  PROFILE_EDITED, PROFILE_EDIT_OPERATION, PROFILE_FIELD_NICKNAME, PROFILE_FIELD_PASSWORD, PROFILE_FIELD_PREFERENCE,
  PROFILE_FIELD_QQ, QQ_ONLY_IN_PLAYER_ACCOUNT, QQ_TAKEN, cutCodePoints, findProfile, isTopPage, qqChangeRejection,
  qqProblem, submitProfile
} from './profilesTab.js'

const props = defineProps({ page: { type: Object, required: true } })

const profile = computed(() => findProfile(props.page.profileId))
const pending = computed(() => Boolean(profile.value) && isPending(profile.value.id))
const field = computed(() => props.page.field)

/** Closes this page if it is still on top (an operation done later must not close another). */
function leave() {
  if (isTopPage(props.page)) back()
}

/**
 * Sets [target] to [value] as typed, then to [kept] (what the field may hold) once the page has
 * shown it, so that the field shows [kept] even when it equals the value before.
 */
function keep(target, value, kept) {
  target.value = value
  if (kept !== value) nextTick(() => { target.value = kept })
}

// The page's own values, read from the profile when it opens (the app's remember(profile.id)).
const nickname = ref('')
const gender = ref('UNDISCLOSED')
const nicknameError = ref('')
const qq = ref('')
const visibility = ref('TERMINAL_ONLY')
const qqChecked = ref(false)
/** The terminal's rule, checked again just before sending (qqChangeRejection). */
const qqRejection = ref('')
const preference = ref('ASK_EVERY_TIME')
const password = ref('')
const confirmation = ref('')
const passwordError = ref('')
const submitting = ref(false)

watch(() => profile.value?.id, (id) => {
  if (!id) return
  const current = profile.value
  nickname.value = current.nickname
  gender.value = current.gender
  nicknameError.value = ''
  qq.value = current.qqNumber || ''
  visibility.value = current.qqVisibility
  qqChecked.value = false
  qqRejection.value = ''
  preference.value = current.defaultPreference
  password.value = ''
  confirmation.value = ''
  passwordError.value = ''
  submitting.value = false
}, { immediate: true })

/** 保存玩家资料 is grey while the terminal is waited for, without a network, and until the page differs. */
function saveEnabled(changed) {
  return !pending.value && changed && canOperate()
}

// ---- 填写昵称和性别 ----

const nicknameChanged = computed(() => Boolean(profile.value) &&
  (nickname.value.trim() !== profile.value.nickname.trim() || gender.value !== profile.value.gender))

function onNickname(value) {
  nicknameError.value = ''
  keep(nickname, value, cutCodePoints(value, 18))
}

function saveNickname() {
  const current = profile.value
  const trimmed = nickname.value.trim()
  if (!trimmed) nicknameError.value = '请填写昵称。'
  else if (trimmed === current.nickname && gender.value === current.gender) leave()
  else submitProfile(current, { nickname: trimmed, gender: gender.value }, leave)
}

// ---- 填写 QQ 号 (C5: the number and its 显示范围 on one page; only what changed is sent) ----

const savedQq = computed(() => profile.value?.qqNumber || '')
// The terminal's rule: a profile with a player account changes its QQ number in the player
// account only; its visibility can still be changed here.
// Changing the number also needs a terminal that carries it out (PROFILE_QQ_EDIT; 功能审查后的调整).
const qqTerminalUpdated = computed(() => state.overview?.capabilities?.profileQqEdit === true)
const qqEditable = computed(() => Boolean(profile.value) && !profile.value.webAccountBound && qqTerminalUpdated.value)
const others = computed(() => (state.overview?.profiles || []).filter((other) => other.id !== profile.value?.id))
const currentQqProblem = computed(() => (qqEditable.value ? qqProblem(qq.value, others.value, savedQq.value !== '') : null))
const shownQqProblem = computed(() => {
  if (qqRejection.value) return qqRejection.value
  const problem = currentQqProblem.value
  return problem && (qqChecked.value || problem === QQ_TAKEN) ? problem : null
})
const qqHelp = computed(() => {
  if (qqRejection.value) return qqRejection.value
  if (profile.value?.webAccountBound) return QQ_ONLY_IN_PLAYER_ACCOUNT
  if (!qqEditable.value) return TERMINAL_NOT_UPDATED
  return shownQqProblem.value
})
const qqChanged = computed(() => Boolean(profile.value) &&
  (qq.value.trim() !== savedQq.value || visibility.value !== profile.value.qqVisibility))

function onQq(value) {
  qqChecked.value = false
  qqRejection.value = ''
  keep(qq, value, value.replace(/[^0-9]/g, '').slice(0, 12))
}

function saveQq() {
  const current = profile.value
  qqChecked.value = true
  if (currentQqProblem.value) return
  const newQq = qq.value.trim() !== savedQq.value ? qq.value.trim() : null
  const newVisibility = visibility.value !== current.qqVisibility ? visibility.value : null
  if (newQq === null && newVisibility === null) {
    leave()
    return
  }
  if (newQq !== null) {
    const rejection = qqChangeRejection(current, newQq || null, state.overview?.profiles || [])
    if (rejection) {
      qqRejection.value = rejection
      return
    }
  }
  track(
    { operation: PROFILE_EDIT_OPERATION, subject: current.nickname, success: PROFILE_EDITED },
    [current.id],
    leave,
    () => api.updateProfile(current.id, { qqNumber: newQq, qqVisibility: newVisibility })
  )
}

// ---- 选择默认游玩偏好 ----

const preferenceChanged = computed(() => Boolean(profile.value) && preference.value !== profile.value.defaultPreference)

function savePreference() {
  const current = profile.value
  if (preference.value === current.defaultPreference) leave()
  else submitProfile(current, { defaultPreference: preference.value }, leave)
}

// ---- 修改密码 (done by the server itself) ----

function onPassword(value) {
  passwordError.value = ''
  keep(password, value, value.slice(0, 128))
}

function onConfirmation(value) {
  passwordError.value = ''
  keep(confirmation, value, value.slice(0, 128))
}

function savePassword() {
  const current = profile.value
  if (password.value !== confirmation.value) {
    passwordError.value = '两次输入的密码不一致。'
    return
  }
  submitting.value = true
  const newPassword = password.value
  const newConfirmation = confirmation.value
  direct(
    { operation: '修改密码', subject: current.nickname, success: '玩家账户密码已修改。' },
    () => api.updatePassword(current.id, newPassword, newConfirmation),
    // onFinished: when the request has ended, not when the banner closes (it closes by itself).
    { onDone: leave, onFinished: () => { submitting.value = false } }
  )
}
</script>

<template>
  <ProfileGonePage v-if="!profile" />

  <ProfileFullPage v-else-if="field === PROFILE_FIELD_NICKNAME" title="填写昵称和性别"
    subtitle="昵称会显示在排队登记中，性别会显示在登记详情中。">
    <SectionLabel text="昵称" />
    <InputField :model-value="nickname" placeholder="输入现场容易辨认的昵称" label="昵称" :error="Boolean(nicknameError)"
      @update:model-value="onNickname" />
    <FieldHelp :text="nicknameError || '最多 18 个字符。'" :error="Boolean(nicknameError)" />
    <SectionLabel text="性别" />
    <ProfileGenderCells v-model="gender" />
    <template #bottom>
      <BarButton :text="pending ? '正在保存' : '保存玩家资料'" :enabled="saveEnabled(nicknameChanged)" @click="saveNickname" />
    </template>
  </ProfileFullPage>

  <ProfileFullPage v-else-if="field === PROFILE_FIELD_QQ" title="填写 QQ 号"
    :subtitle="profile.webAccountBound
      ? 'QQ 号用于登录玩家账户，也会显示在登记详情中，供现场联系。'
      : 'QQ 号会显示在登记详情中，供现场联系。'">
    <SectionLabel text="QQ 号" />
    <InputField :model-value="qq" placeholder="输入 QQ 号" label="QQ 号" inputmode="numeric" :enabled="qqEditable"
      :error="Boolean(qqRejection) || (qqChecked && Boolean(currentQqProblem))" @update:model-value="onQq" />
    <FieldHelp v-if="qqHelp" :text="qqHelp" :error="Boolean(shownQqProblem)" />
    <SectionLabel text="QQ 显示范围" />
    <RowGroup style="--m-divider-inset: 48px">
      <RadioRow :selected="visibility === 'TERMINAL_ONLY'" title="仅现场终端显示" @click="visibility = 'TERMINAL_ONLY'" />
      <RadioRow :selected="visibility === 'PUBLIC_WEBSITE'" title="在所有设备上显示" @click="visibility = 'PUBLIC_WEBSITE'" />
    </RowGroup>
    <template #bottom>
      <BarButton :text="pending ? '正在保存' : '保存玩家资料'" :enabled="saveEnabled(qqChanged)" @click="saveQq" />
    </template>
  </ProfileFullPage>

  <ProfileFullPage v-else-if="field === PROFILE_FIELD_PREFERENCE" title="选择默认游玩偏好"
    subtitle="已有登记的本次游玩偏好不会改变。">
    <RowGroup :top="16" style="--m-divider-inset: 48px">
      <RadioRow :selected="preference === 'SOLO'" title="单人游玩" description="创建的登记将独自占用一个等待位置。" @click="preference = 'SOLO'" />
      <RadioRow :selected="preference === 'OPEN_TO_JOIN'" title="允许他人加入" description="创建的登记接受系统分配的共同游玩，以缩短等待时间。" @click="preference = 'OPEN_TO_JOIN'" />
      <RadioRow :selected="preference === 'ASK_EVERY_TIME'" title="每次询问" description="每次创建登记时，再选择本次游玩偏好。" @click="preference = 'ASK_EVERY_TIME'" />
    </RowGroup>
    <template #bottom>
      <BarButton :text="pending ? '正在保存' : '保存玩家资料'" :enabled="saveEnabled(preferenceChanged)" @click="savePreference" />
    </template>
  </ProfileFullPage>

  <ProfileFullPage v-else-if="field === PROFILE_FIELD_PASSWORD" title="修改密码" subtitle="修改密码后，这名玩家在所有设备上的登录状态将立即失效。">
    <SectionLabel text="新密码" />
    <InputField :model-value="password" placeholder="至少 8 个字符" label="新密码" password autofocus autocomplete="new-password"
      @update:model-value="onPassword" />
    <SectionLabel text="再次输入新密码" />
    <InputField :model-value="confirmation" label="再次输入新密码" password autocomplete="new-password" :error="Boolean(passwordError)"
      @update:model-value="onConfirmation" />
    <FieldHelp v-if="passwordError" :text="passwordError" error />
    <template #bottom>
      <BarButton :text="submitting ? '正在修改' : '修改密码'"
        :enabled="!submitting && password.length >= 8 && confirmation.length > 0 && canOperate()" @click="savePassword" />
    </template>
  </ProfileFullPage>

  <ProfileFullPage v-else />
</template>
