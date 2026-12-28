<script setup>
// 创建玩家资料 (ManagementCreateProfilePage; C4): the terminal's fields, defaults, rules and sentences
// on one page; the terminal creates the profile.
import { computed, nextTick, ref } from 'vue'
import BarButton from '../components/BarButton.vue'
import FieldHelp from '../components/FieldHelp.vue'
import InputField from '../components/InputField.vue'
import RadioRow from '../components/RadioRow.vue'
import RowGroup from '../components/RowGroup.vue'
import SectionLabel from '../components/SectionLabel.vue'
import * as api from '../api.js'
import { back, canOperate, isPending, state, track } from '../store.js'
import ProfileFullPage from './ProfileFullPage.vue'
import ProfileGenderCells from './ProfileGenderCells.vue'
import { CREATE_PROFILE_KEY, nicknameTaken } from './profileCreate.js'
import { QQ_TAKEN, cutCodePoints, isTopPage, qqProblem } from './profilesTab.js'

const props = defineProps({ page: { type: Object, required: true } })

const nickname = ref('')
const gender = ref('UNDISCLOSED')
const qq = ref('')
// The terminal's defaults for a new profile.
const visibility = ref('PUBLIC_WEBSITE')
const preference = ref('ASK_EVERY_TIME')
const checked = ref(false)

const overview = computed(() => state.overview)
const pending = computed(() => isPending(CREATE_PROFILE_KEY))
const nicknameProblem = computed(() => {
  if (overview.value && nicknameTaken(nickname.value, overview.value)) return '玩家资料库或排队登记中已有相同的昵称。'
  if (checked.value && !nickname.value.trim()) return '请填写昵称。'
  return null
})
const currentQqProblem = computed(() => qqProblem(qq.value, overview.value?.profiles || [], true))
const shownQqProblem = computed(() => {
  const problem = currentQqProblem.value
  return problem && (checked.value || problem === QQ_TAKEN) ? problem : null
})
// As the app: also a terminal that creates profiles (PROFILE_CREATE), where the page is open when
// the capability goes.
const creatable = computed(() => !pending.value && Boolean(overview.value?.capabilities?.profileEditAll) &&
  overview.value?.capabilities?.profileCreate === true && canOperate())

/** Closes this page if it is still on top (rememberPageCloser). */
function close() {
  if (isTopPage(props.page)) back()
}

/** Sets [target] to what was typed, then to [kept] once shown, so that the field shows [kept]. */
function keep(target, value, kept) {
  target.value = value
  if (kept !== value) nextTick(() => { target.value = kept })
}

function onNickname(value) {
  keep(nickname, value, cutCodePoints(value, 18))
}

function onQq(value) {
  keep(qq, value, value.replace(/[^0-9]/g, '').slice(0, 12))
}

function create() {
  if (!creatable.value) return
  checked.value = true
  const name = nickname.value.trim()
  if (!name || (overview.value && nicknameTaken(name, overview.value)) || currentQqProblem.value) return
  const number = qq.value.trim()
  const chosen = { gender: gender.value, preference: preference.value, visibility: visibility.value }
  track(
    { operation: '创建玩家资料', subject: name, success: '玩家资料已创建。' },
    [CREATE_PROFILE_KEY],
    close,
    () => api.createProfile({ nickname: name, gender: chosen.gender, defaultPreference: chosen.preference, qqNumber: number, qqVisibility: chosen.visibility })
  )
}
</script>

<template>
  <ProfileFullPage title="创建玩家资料">
    <SectionLabel text="昵称" />
    <InputField :model-value="nickname" placeholder="输入现场容易辨认的昵称" label="昵称" :error="Boolean(nicknameProblem)"
      @update:model-value="onNickname" />
    <FieldHelp :text="nicknameProblem || '最多 18 个字符。'" :error="Boolean(nicknameProblem)" />
    <SectionLabel text="性别" />
    <ProfileGenderCells v-model="gender" />

    <SectionLabel text="QQ 号" />
    <InputField :model-value="qq" placeholder="输入 QQ 号" label="QQ 号" inputmode="numeric" :error="Boolean(shownQqProblem)"
      @update:model-value="onQq" />
    <FieldHelp v-if="shownQqProblem" :text="shownQqProblem" error />
    <SectionLabel text="QQ 显示范围" />
    <RowGroup style="--m-divider-inset: 48px">
      <RadioRow :selected="visibility === 'TERMINAL_ONLY'" title="仅现场终端显示" @click="visibility = 'TERMINAL_ONLY'" />
      <RadioRow :selected="visibility === 'PUBLIC_WEBSITE'" title="在所有设备上显示" @click="visibility = 'PUBLIC_WEBSITE'" />
    </RowGroup>

    <SectionLabel text="默认游玩偏好" />
    <RowGroup style="--m-divider-inset: 48px">
      <RadioRow :selected="preference === 'SOLO'" title="单人游玩" description="创建的登记将独自占用一个等待位置。" @click="preference = 'SOLO'" />
      <RadioRow :selected="preference === 'OPEN_TO_JOIN'" title="允许他人加入" description="创建的登记接受系统分配的共同游玩，以缩短等待时间。" @click="preference = 'OPEN_TO_JOIN'" />
      <RadioRow :selected="preference === 'ASK_EVERY_TIME'" title="每次询问" description="每次创建登记时，再选择本次游玩偏好。" @click="preference = 'ASK_EVERY_TIME'" />
    </RowGroup>

    <template #bottom>
      <BarButton :text="pending ? '正在创建' : '创建玩家资料'" :enabled="creatable" @click="create" />
    </template>
  </ProfileFullPage>
</template>
