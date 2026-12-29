<script setup>
import OutcomePage from './OutcomePage.vue'
import ProfileChoices from './ProfileChoices.vue'
import { ArrowLeft } from '@lucide/vue'
import { computed, onBeforeUnmount, onMounted, reactive, ref } from 'vue'
import MobileProfileSettings from './MobileProfileSettings.vue'
import MoreIconText from './MoreIconText.vue'
import { notificationSettings } from './notificationKinds.js'

const props = defineProps({
  token: { type: String, required: true },
  request: { type: Function, default: null }
})

const QUEUE_API_URL = import.meta.env.VITE_QUEUE_STATUS_API_URL ||
  (typeof window !== 'undefined' ? `${window.location.origin}/api/queue-status` : '/api/queue-status')
const PLAYER_PROFILE_CREATION_API_BASE = import.meta.env.VITE_PLAYER_PROFILE_CREATION_API_BASE ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'player-profile-creation/sessions')

const DEFAULT_SETTINGS = {
  qq_visibility: 'PUBLIC_WEBSITE',
  ...notificationSettings(null)
}

const step = ref('LOADING')
const session = ref(null)
const errorDetail = ref('')
const resultDetail = ref('')
const submitting = ref(false)
const draft = reactive(createDraft())

const sessionEndpoint = computed(() => (
  `${PLAYER_PROFILE_CREATION_API_BASE}/${encodeURIComponent(props.token)}`
))

const formValid = computed(() => (
  codePointLength(draft.nickname.trim()) >= 1 &&
  codePointLength(draft.nickname.trim()) <= 18 &&
  /^\d{5,12}$/.test(draft.qq_number.trim()) &&
  ['MALE', 'FEMALE', 'UNDISCLOSED'].includes(draft.gender) &&
  ['SOLO', 'OPEN_TO_JOIN', 'ASK_EVERY_TIME'].includes(draft.default_preference) &&
  draft.password.length >= 8 &&
  draft.password.length <= 128 &&
  draft.password === draft.password_confirmation
))
// Why 确认创建并绑定 is grey, above the button; the terminal's words where it asks the same.
const formProblem = computed(() => {
  if (formValid.value) return ''
  if (!draft.nickname.trim()) return '请填写昵称。'
  if (!draft.qq_number.trim()) return '请输入 QQ 号。'
  if (!/^\d{5,12}$/.test(draft.qq_number.trim())) return 'QQ 号应为 5 至 12 位数字。'
  if (!draft.password) return '请输入账户密码。'
  if (draft.password.length < 8) return '账户密码至少 8 个字符。'
  return draft.password_confirmation ? '两次输入的密码不一致。' : '请再次输入账户密码。'
})

function createDraft() {
  return {
    nickname: '',
    gender: 'UNDISCLOSED',
    default_preference: 'ASK_EVERY_TIME',
    qq_number: '',
    password: '',
    password_confirmation: '',
    ...DEFAULT_SETTINGS
  }
}

function codePointLength(value) {
  return [...String(value || '')].length
}

function updateSetting({ key, value }) {
  if (Object.prototype.hasOwnProperty.call(draft, key)) draft[key] = value
}

async function requestJson(url, options = {}) {
  const response = await (props.request || fetch)(url, {
    cache: 'no-store',
    credentials: 'include',
    headers: { Accept: 'application/json', ...(options.headers || {}) },
    ...options
  })
  const payload = await response.json().catch(() => ({}))
  if (!response.ok) {
    const error = new Error(payload.error || '请求暂时无法完成。')
    error.code = payload.code
    error.status = response.status
    throw error
  }
  return payload
}

async function initialize() {
  step.value = 'LOADING'
  errorDetail.value = ''
  try {
    session.value = await requestJson(sessionEndpoint.value)
    if (session.value.status !== 'OPEN') {
      step.value = 'ERROR'
      errorDetail.value = '玩家账户已创建。请使用 QQ 号和密码登录。'
      return
    }
    step.value = 'FORM'
  } catch (error) {
    step.value = error?.status >= 500 ? 'ERROR' : 'REJECTED'
    errorDetail.value = error?.message || '暂时无法打开创建玩家账户页面。'
  }
}

async function submit() {
  if (submitting.value || !formValid.value) return
  if (draft.password !== draft.password_confirmation) {
    errorDetail.value = '两次输入的密码不一致。'
    return
  }
  submitting.value = true
  step.value = 'SUBMITTING'
  errorDetail.value = ''
  try {
    const payload = {
      nickname: draft.nickname.trim(),
      gender: draft.gender,
      default_preference: draft.default_preference,
      qq_number: draft.qq_number.trim(),
      password: draft.password,
      password_confirmation: draft.password_confirmation,
      ...notificationSettings(draft)
    }
    await requestJson(`${sessionEndpoint.value}/complete`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    })
    step.value = 'SUCCESS'
  } catch (error) {
    if (['QQ_ALREADY_USED', 'NICKNAME_ALREADY_USED', 'PASSWORD_MISMATCH', 'PASSWORD_TOO_SHORT', 'PASSWORD_TOO_LONG'].includes(error?.code)) {
      step.value = 'FORM'
      errorDetail.value = error.message
    } else {
      step.value = error?.status >= 500 ? 'SUBMIT_ERROR' : 'REJECTED'
      resultDetail.value = error?.message || '玩家资料创建未能完成。'
      // The page shows errorDetail for a rejection; without this the reason stayed empty.
      errorDetail.value = resultDetail.value
    }
  } finally {
    submitting.value = false
  }
}

function leaveFlow() {
  const url = new URL(window.location.href)
  url.searchParams.delete('player_profile_creation')
  url.searchParams.delete('venue')
  window.location.assign(`${url.pathname}${url.search}${url.hash}`)
}

onMounted(initialize)
onBeforeUnmount(() => {})
</script>

<template>
  <!-- 创建玩家账户 from the code of the terminal's profile library (1.2.0 redraw,
    docs/mockups/web-join-2026-12.html): the same form as 创建玩家资料 of the scan pages, with the
    password; 确认创建并绑定 fixed at the bottom. -->
  <div class="q-app q-white">
    <div class="q-shell">
      <div class="q-nav">
        <button v-if="['LOADING', 'SUBMITTING', 'FORM'].includes(step)" class="q-back" type="button" @click="leaveFlow"><ArrowLeft :size="18" aria-hidden="true" />返回队列</button>
      </div>
      <div class="q-page">
        <OutcomePage v-if="step === 'LOADING' || step === 'SUBMITTING'" mark="WAITING" :title="step === 'LOADING' ? '正在准备创建页面' : '正在创建玩家账户'"
          :text="step === 'LOADING' ? '请稍候。' : '请保持页面打开，不要重复提交。'" />

        <form v-else-if="step === 'FORM'" @submit.prevent="submit">
          <h1 class="q-page-title">创建玩家账户</h1>
          <label class="q-label" for="creation-nickname">昵称</label>
          <input id="creation-nickname" v-model="draft.nickname" class="q-input" maxlength="18" autocomplete="nickname" placeholder="输入现场容易辨认的昵称" />
          <ProfileChoices v-model="draft.gender" kind="gender" />
          <label class="q-label" for="creation-qq">QQ 号</label>
          <input id="creation-qq" v-model="draft.qq_number" class="q-input" inputmode="numeric" maxlength="12" autocomplete="username" placeholder="输入 QQ 号"
            @input="draft.qq_number = draft.qq_number.replace(/\D/g, '').slice(0, 12)" />
          <p class="q-hint">QQ 号用于登录玩家账户，也会显示在登记详情中，供现场联系。</p>
          <ProfileChoices v-model="draft.default_preference" kind="preference" />
          <label class="q-label" for="creation-password">账户密码</label>
          <input id="creation-password" v-model="draft.password" class="q-input" type="password" minlength="8" maxlength="128" autocomplete="new-password" placeholder="至少 8 个字符" />
          <p class="q-hint">忘记密码时，需要联系管理员重置。</p>
          <label class="q-label" for="creation-password-again">再次输入密码</label>
          <input id="creation-password-again" v-model="draft.password_confirmation" class="q-input" type="password" minlength="8" maxlength="128" autocomplete="new-password" placeholder="再次输入账户密码" />
          <p class="q-hint">创建玩家账户后，QQ 显示范围默认为“在所有设备上显示”。在现场终端编辑玩家资料前，默认须由玩家本人扫码认证。登录后可以修改这两项设置。</p>
          <MobileProfileSettings :settings="draft" :show-visibility="false" @change="updateSetting" />
          <p v-if="errorDetail" class="q-hint is-red" role="alert"><MoreIconText :text="errorDetail" /></p>
          <div class="q-fixed"><div>
            <p v-if="formProblem" class="q-sum is-warn">{{ formProblem }}</p>
            <button class="q-primary" :class="{ 'is-off': !formValid }" type="submit" :disabled="submitting">确认创建并绑定</button>
          </div></div>
        </form>

        <OutcomePage v-else-if="step === 'SUCCESS'" mark="DONE" title="玩家账户已创建" text="当前浏览器已经登录这个玩家账户，可以返回队列继续操作。">
          <template #actions><button class="q-primary" type="button" @click="leaveFlow">返回队列</button></template>
        </OutcomePage>
        <OutcomePage v-else mark="WARNING" :title="step === 'SUBMIT_ERROR' ? '暂时无法确认创建结果' : '无法继续创建玩家账户'"
          :text="step === 'SUBMIT_ERROR' ? resultDetail : errorDetail">
          <template #actions>
            <button class="q-primary" type="button" @click="initialize">重新打开</button>
            <button class="q-secondary" type="button" @click="leaveFlow">返回队列</button>
          </template>
        </OutcomePage>
      </div>
    </div>
  </div>
</template>

<style scoped>
</style>
