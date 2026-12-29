<script setup>
// 确认在现场终端操作 (终端操作前扫码认证, 1.4.0; contract docs/plans/remote-player-operations-
// contract-2026-12.md 十一, 十二; mockup docs/mockups/scan-check-in-mockup.html part 4): the page a
// terminal's code ?operation_confirmation=<token> opens. A player who has switched off 允许现场终端
// 操作登记 confirms here, signed in to their own account, one operation the terminal is about to
// do to their registration; the terminal then goes on by itself. Signed out, the page asks to
// sign in first and reads the confirmation again once signed in (QueueStatusPanel.vue).
// From 1.4.2 the code may also ask for 编辑玩家资料 (EDIT_PROFILE), when the player switched off
// 允许现场终端编辑资料: the rows then name the profile and the terminal instead of a registration
// and its position (maintainer 2026-12-16).
import { onMounted, ref, watch } from 'vue'
import TickMark from './TickMark.vue'
import { fetchWithTimeout } from './commandDelivery.js'
import DotText from './DotText.vue'

const props = defineProps({
  token: { type: String, required: true },
  accountApiUrl: { type: String, required: true },
  signedIn: { type: Boolean, default: false },
  csrfHeaders: { type: Function, required: true },
  request: { type: Function, default: null }
})
const emit = defineEmits(['login', 'leave'])

const TITLE = '确认在现场终端操作'
const NOTE = '确认后，请在现场终端继续操作。只对这一次操作有效。'
const DONE_TITLE = '已确认'
const DONE_TEXT = '请在现场终端继续操作。'
const EXPIRED_TEXT = '二维码已过期，请在现场终端上重新操作。'
const NOT_FOUND_TEXT = '二维码无效或已过期，请在现场终端上重新操作。'
const REFUSAL_TEXT = '这项操作须由这份登记的玩家本人确认。'
const SIGN_IN_TEXT = '请先登录玩家账户。'
const CONNECTION_TEXT = '暂时无法连接服务端，请稍后重试。'

// LOADING, SIGN_IN, READY, DONE or FAILED (with [failure]).
const state = ref('LOADING')
const confirmation = ref(null)
const failure = ref('')
const submitting = ref(false)
const submitError = ref('')

const base = () => `${props.accountApiUrl}/operation-confirmations/${encodeURIComponent(props.token)}`

async function readJson(response) {
  return response.json().catch(() => null)
}

function failureText(payload, fallback) {
  return (payload && typeof payload.error === 'string' && payload.error.trim()) || fallback
}

async function load() {
  state.value = 'LOADING'
  submitError.value = ''
  let response
  try {
    response = await fetchWithTimeout(base(), { credentials: 'include', cache: 'no-store', headers: { Accept: 'application/json' } }, undefined, props.request || fetch)
  } catch {
    failure.value = CONNECTION_TEXT
    state.value = 'FAILED'
    return
  }
  const payload = await readJson(response)
  if (response.status === 401) {
    state.value = 'SIGN_IN'
    return
  }
  if (!response.ok || !payload) {
    failure.value = response.status === 404 ? failureText(payload, NOT_FOUND_TEXT) : failureText(payload, CONNECTION_TEXT)
    state.value = 'FAILED'
    return
  }
  const status = String(payload.status || '').toUpperCase()
  if (status === 'CONFIRMED') {
    state.value = 'DONE'
    return
  }
  if (status === 'EXPIRED' || status === 'CANCELLED') {
    failure.value = EXPIRED_TEXT
    state.value = 'FAILED'
    return
  }
  confirmation.value = {
    operation: String(payload.operation || ''),
    operationLabel: String(payload.operation_label || ''),
    displayName: String(payload.display_name || ''),
    positionLabel: String(payload.position_label || ''),
    canConfirm: payload.can_confirm !== false,
    refusal: typeof payload.refusal === 'string' && payload.refusal.trim() ? payload.refusal.trim() : REFUSAL_TEXT
  }
  state.value = 'READY'
}

async function confirm() {
  if (submitting.value || !confirmation.value?.canConfirm) return
  submitting.value = true
  submitError.value = ''
  try {
    const response = await fetchWithTimeout(`${base()}/confirm`, {
      method: 'POST',
      credentials: 'include',
      cache: 'no-store',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json', ...props.csrfHeaders() },
      body: '{}'
    }, undefined, props.request || fetch)
    const payload = await readJson(response)
    if (response.ok) {
      state.value = 'DONE'
      return
    }
    if (response.status === 401) {
      state.value = 'SIGN_IN'
      return
    }
    if (response.status === 410 || response.status === 404) {
      failure.value = failureText(payload, response.status === 410 ? EXPIRED_TEXT : NOT_FOUND_TEXT)
      state.value = 'FAILED'
      return
    }
    if (response.status === 403) {
      confirmation.value = { ...confirmation.value, canConfirm: false, refusal: failureText(payload, REFUSAL_TEXT) }
      return
    }
    submitError.value = failureText(payload, CONNECTION_TEXT)
  } catch {
    submitError.value = CONNECTION_TEXT
  } finally {
    submitting.value = false
  }
}

// Signed in on the account page: the confirmation is read again.
watch(() => props.signedIn, (signedIn) => {
  if (signedIn && state.value === 'SIGN_IN') load()
})

onMounted(load)
</script>

<template>
  <div class="q-page oc-page">
    <h1 class="q-page-title oc-title">{{ TITLE }}</h1>

    <p v-if="state === 'LOADING'" class="oc-note">正在读取，请稍候。</p>

    <template v-else-if="state === 'SIGN_IN'">
      <div class="q-card">
        <p>{{ SIGN_IN_TEXT }}</p>
        <button class="q-secondary" type="button" @click="emit('login')">登录玩家账户</button>
      </div>
      <div class="oc-foot"><button class="q-text-btn" type="button" @click="emit('leave')">取消</button></div>
    </template>

    <template v-else-if="state === 'READY' && confirmation">
      <div class="q-rows is-framed">
        <div class="q-r"><span>{{ confirmation.operation === 'EDIT_PROFILE' ? '玩家资料' : '登记' }}</span><b>{{ confirmation.displayName }}</b></div>
        <div class="q-r"><span>{{ confirmation.operation === 'EDIT_PROFILE' ? '终端' : '位置' }}</span><b><DotText :text="confirmation.positionLabel" /></b></div>
        <div class="q-r"><span>操作</span><b :class="{ 'oc-danger': confirmation.operation === 'LEAVE_QUEUE' }"><DotText :text="confirmation.operationLabel" /></b></div>
      </div>
      <p class="oc-note">{{ confirmation.canConfirm ? NOTE : confirmation.refusal }}</p>
      <p v-if="submitError" class="oc-note oc-error" role="alert">{{ submitError }}</p>
      <button v-if="confirmation.canConfirm" class="q-primary oc-confirm" type="button" :disabled="submitting" @click="confirm">确认</button>
      <div class="oc-foot"><button class="q-text-btn" type="button" @click="emit('leave')">取消</button></div>
    </template>

    <div v-else-if="state === 'DONE'" class="oc-done" role="status">
      <TickMark class="oc-tick" :size="44" :stroke-width="2.6" aria-hidden="true" />
      <b>{{ DONE_TITLE }}</b>
      <p>{{ DONE_TEXT }}</p>
      <button class="q-text-btn" type="button" @click="emit('leave')">返回队列</button>
    </div>

    <template v-else>
      <p class="oc-note oc-error" role="alert">{{ failure }}</p>
      <button v-if="failure === CONNECTION_TEXT" class="q-secondary oc-confirm" type="button" @click="load">重试</button>
      <div class="oc-foot"><button class="q-text-btn" type="button" @click="emit('leave')">返回队列</button></div>
    </template>
  </div>
</template>

<style scoped>
/* The sizes of the mockup (scan-check-in-mockup.html: .ph2, .cd, .rw, .okc). */
.oc-page { padding-top: 22px; }
.oc-title { margin-bottom: 12px; }
.oc-card .q-r > b.oc-danger { color: var(--q-red); font-weight: 600; }
.oc-note { margin: 12px 0 0; font-size: var(--fs-caption); line-height: 19px; color: var(--q-muted); }
.oc-error { color: var(--q-warn); }
.oc-confirm { margin-top: 18px; }
.oc-foot { display: flex; justify-content: center; margin-top: 6px; }
.oc-done { display: flex; flex-direction: column; align-items: center; text-align: center; }
.oc-tick { color: var(--q-text); margin: 34px auto 0; }
.oc-done b { margin-top: 16px; font-size: var(--fs-section); font-weight: 600; }
.oc-done p { margin: 12px 10px 0; font-size: var(--fs-caption); line-height: 19px; color: var(--q-muted); }
.oc-done .q-text-btn { margin-top: 12px; }
</style>
