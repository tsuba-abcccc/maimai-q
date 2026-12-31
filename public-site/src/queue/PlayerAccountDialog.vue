<script setup>
// 玩家账户 as pages (1.2.0 redraw, docs/mockups/web-account-2026-12.html): the account's own page
// with the avatar and four entries, each setting on a page of its own (资料与偏好, 排队通知,
// 隐私与权限, 修改密码), the sign-in in two steps (QQ, then the password), and 绑定玩家账户
// as a page (docs/mockups/web-join-2026-12.html). 我的排队 and its operations are not part of the
// account any more: they are the page 我的排队 of the queue (QueueStatusPanel.vue).
// The host shows this component on the page account, with `section` the page under it.
import ProfileChoices from './ProfileChoices.vue'
import { ArrowLeft, ChevronRight } from '@lucide/vue'
import { computed, onMounted, ref, watch } from 'vue'
import { TEST_NOTICE_LINE } from './testNotice.js'
import { NOTIFICATION_KINDS, notificationSettings } from './notificationKinds.js'
import MobileProfileSettings from './MobileProfileSettings.vue'
import GenderMark from './GenderMark.vue'
import DotText from './DotText.vue'
import OutcomePage from './OutcomePage.vue'
import MoreIconText from './MoreIconText.vue'
import { fetchWithTimeout } from './commandDelivery.js'
import { followOnSiteCheckIn } from './onSiteCheckIn.js'
import { leavePage, openPage } from './pageRoute.js'
import KeptBindingGuide from './KeptBindingGuide.vue'
import {
  BIND_ACCOUNT, FORGET_KEPT, FORGET_KEPT_TITLE, KEEP_ACTION, KEEP_NOTE_TEXT, KEEP_NOTE_TITLE, KEEP_REPLACES_MARK,
  KEEP_SCAN_ACTION, KEPT_ACCOUNT_LINE, KEPT_NOTIFICATIONS_NOTE, KEPT_PROFILE_NOTE, forgetKeptProfile, forgetKeptText,
  keptBindingOtherProfileNote, readKeptProfile, rememberProfile
} from './keptProfile.js'

// The host passes props this page no longer reads (the queue it showed before 1.2.0); they are
// not attributes of the page either.
defineOptions({ inheritAttrs: false })

const props = defineProps({
  bindingToken: { type: String, default: '' },
  // The page under 玩家账户: '' (the account), 'profile', 'notifications', 'privacy' or 'password'.
  section: { type: String, default: '' },
  // The status page's `capabilities`; kept for the host, not read here.
  capabilities: { type: Object, default: () => ({}) },
  // The page shows a test sync: nothing done here is kept.
  testing: { type: Boolean, default: false },
  // The nickname of the registration marked as 我的排队 in this browser, if there is one: keeping a
  // profile cancels the mark, and the sign-in says so (W1).
  markedSelfName: { type: String, default: '' },
  // The QQ to sign in with, when the host knows it (a kept profile that was bound elsewhere, A7).
  loginQq: { type: String, default: '' },
  // The host fixes this request to the selected venue. Keeping it injectable also lets every
  // account write and its retry carry the same venue header as the queue reads.
  request: { type: Function, default: null }
})
// `kept`: the profile this browser keeps now (1.4.0), or null once it keeps none.
const emit = defineEmits(['close', 'bound', 'session', 'queue-state', 'kept'])

const SECTIONS = ['profile', 'notifications', 'privacy', 'password']
// The fields each settings page saves; a page saves only its own, so that an edit left unsaved
// on another page is never sent with it.
const SECTION_FIELDS = {
  profile: ['nickname', 'gender', 'default_preference', 'qq_number', 'qq_visibility'],
  notifications: ['notification_enabled', ...NOTIFICATION_KINDS.map((kind) => kind.field)],
  privacy: ['venue_visit_visibility', 'terminal_editing_allowed', 'terminal_operation_allowed']
}
const UNSAVED_LEAVE_CONFIRMATION = '离开后，未保存的修改将丢失。是否离开？'

const QUEUE_API_URL = import.meta.env.VITE_QUEUE_STATUS_API_URL ||
  (typeof window !== 'undefined' ? `${window.location.origin}/api/queue-status` : '/api/queue-status')
const ACCOUNT_API_URL = import.meta.env.VITE_PLAYER_ACCOUNT_API_URL ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'player-account')
const QUEUE_COMMAND_STATUS_API_URL = import.meta.env.VITE_QUEUE_ONLINE_COMMAND_API_BASE ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'queue-online/commands')

const loading = ref(true)
const submitting = ref(false)
const error = ref('')
const account = ref(null)
const binding = ref(null)
const qq = ref('')
const password = ref('')
const passwordConfirmation = ref('')
const loginStep = ref('QQ')
// What a QQ without an account has: 'PROFILE' (only a local player profile) or 'NONE'; null
// from a server that only says whether there is an account (maintainer, 2026-11-29).
const lookupState = ref(null)
const forgotPasswordVisible = ref(false)
const bindingCompleted = ref(false)
// The check-in of the online registration whose 扫码签到 on the terminal opened this binding:
// null, or { kind: 'WAITING' | 'DONE' | 'FAILED' | 'PENDING', title, detail }.
const bindingCheckIn = ref(null)
const visitChoices = [
  { key: 'PRIVATE', value: '不公开', title: '不公开', detail: '现场终端不显示机厅使用记录，管理员仍可查看。' },
  { key: 'FREQUENT', value: '最近 30 天到访的机厅', title: '仅公开最近 30 天到访的机厅', detail: '按到访次数排序，不显示次数和时间。' },
  { key: 'FULL', value: '完整机厅使用情况', title: '公开完整机厅使用情况', detail: '显示有使用记录的机厅、累计使用次数和最近到访时间。' }
]
const visitsOpen = ref(false)
const profileDraft = ref(null)
const originalProfile = ref(null)
const profileSubmitting = ref(false)
const profileError = ref('')
const profileNotice = ref('')
const currentPassword = ref('')
const passwordForm = ref({ current: '', next: '', confirmation: '' })
const passwordSubmitting = ref(false)
const passwordError = ref('')
const passwordNotice = ref('')
const avatarInput = ref(null)
const avatarSubmitting = ref(false)
const avatarError = ref('')
const avatarNotice = ref('')
const avatarLoadFailed = ref(false)
const csrfToken = ref('')
// 在此设备上记住这份资料 (1.4.0): what the browser keeps ({ profile, venue, csrf_token }), and what
// the sign-in's lookup said of a QQ without an account: whether it can be kept, and its card.
const kept = ref(null)
const lookupCanRemember = ref(false)
const lookupProfile = ref(null)
const forgetVisible = ref(false)
const bindingGuideVisible = ref(false)

// The page shown: binding, its check-in, the sign-in, or the account and its pages.
const page = computed(() => {
  if (props.bindingToken && !bindingCompleted.value) return 'binding'
  if (bindingCheckIn.value) return 'checkIn'
  // A kept profile has its page and the page of its notices; nothing else can be changed.
  if (!account.value && kept.value) return props.section === 'notifications' ? 'keptNotifications' : 'kept'
  if (!account.value) return 'login'
  return SECTIONS.includes(props.section) ? props.section : 'home'
})

function cookieValue(name) {
  const prefix = `${encodeURIComponent(name)}=`
  return document.cookie.split(';').map((value) => value.trim())
    .find((value) => value.startsWith(prefix))?.slice(prefix.length) || ''
}

function csrfHeaders() {
  const token = csrfToken.value || cookieValue('maimai_q_session_csrf')
  return token ? { 'X-CSRF-Token': decodeURIComponent(token) } : {}
}

function createProfileDraft(profile) {
  if (!profile) return null
  return {
    nickname: profile.nickname || '',
    gender: profile.gender || 'UNDISCLOSED',
    default_preference: profile.default_preference || 'ASK_EVERY_TIME',
    qq_number: profile.qq_number || '',
    qq_visibility: profile.qq_visibility || 'PUBLIC_WEBSITE',
    ...notificationSettings(profile),
    terminal_editing_allowed: profile.terminal_editing_allowed === true,
    // 终端操作前扫码认证 (1.4.0): only where the server keeps it, on unless switched off.
    ...('terminal_operation_allowed' in profile
      ? { terminal_operation_allowed: profile.terminal_operation_allowed !== false }
      : {}),
    venue_visit_visibility: visitChoices.some(choice => choice.key === profile.venue_visit_visibility)
      ? profile.venue_visit_visibility
      : (profile.visited_venues_public !== false ? 'FULL' : 'PRIVATE')
  }
}

// Each settings page starts from what the account holds now.
function resetDrafts() {
  visitsOpen.value = false
  const draft = createProfileDraft(account.value?.profile)
  profileDraft.value = draft
  originalProfile.value = draft ? { ...draft } : null
  currentPassword.value = ''
  passwordForm.value = { current: '', next: '', confirmation: '' }
  profileError.value = ''
  profileNotice.value = ''
  passwordError.value = ''
  passwordNotice.value = ''
}

function setAccount(nextAccount) {
  account.value = nextAccount
  avatarLoadFailed.value = false
  resetDrafts()
  emit('session', nextAccount)
}

function setKept(nextKept) {
  kept.value = nextKept
  avatarLoadFailed.value = false
  emit('kept', nextKept)
}

// What the browser keeps, once nobody is signed in; a memory that ended is the host's to tell.
async function loadKept() {
  const result = await readKeptProfile(props.request || fetch)
  if (result?.kept) setKept(result.kept)
  else if (!result?.unavailable && !result?.failed) setKept(null)
}

function clearAccountSession() {
  setAccount(null)
  loginStep.value = 'QQ'
  password.value = ''
  forgotPasswordVisible.value = false
  csrfToken.value = ''
  emit('queue-state', null)
}

async function accountRequest(path = '', options = {}) {
  const { headers = {}, ...requestOptions } = options
  const isMultipart = typeof FormData !== 'undefined' && requestOptions.body instanceof FormData
  const request = props.request || fetch
  const response = await request(`${ACCOUNT_API_URL}${path}`, {
    credentials: 'include',
    ...requestOptions,
    headers: { ...(isMultipart ? {} : { 'Content-Type': 'application/json' }), ...headers }
  })
  const payload = await response.json().catch(() => ({}))
  if (!response.ok) {
    const requestError = new Error(payload.error || '暂时无法连接服务端，请稍后重试。')
    requestError.code = payload.code
    throw requestError
  }
  return payload
}

// The account's registrations, for the queue page's 我的排队 (it reads them on its own as well;
// this tells it at once after signing in or binding).
async function loadQueueState() {
  if (!account.value) {
    emit('queue-state', null)
    return
  }
  try {
    emit('queue-state', await accountRequest('/queue'))
  } catch (loadQueueError) {
    if (loadQueueError.code === 'ACCOUNT_LOGIN_REQUIRED') clearAccountSession()
  }
}

async function load() {
  loading.value = true
  error.value = ''
  try {
    if (props.bindingToken) {
      const response = await accountRequest(`/bindings/${encodeURIComponent(props.bindingToken)}`)
      binding.value = response
      qq.value = response.profile?.qq_number || ''
      // A browser that keeps another profile is told which one gives way.
      const result = await readKeptProfile(props.request || fetch)
      kept.value = result?.kept || null
      return
    }
    const response = await accountRequest()
    csrfToken.value = response.csrf_token || ''
    setAccount(response.account)
    qq.value = response.account?.profile?.qq_number || ''
    await loadQueueState()
  } catch (loadError) {
    if (!props.bindingToken && loadError.code === 'ACCOUNT_LOGIN_REQUIRED') {
      setAccount(null)
      if (props.loginQq) qq.value = props.loginQq
      await loadKept()
    } else {
      error.value = loadError.message
    }
  } finally {
    loading.value = false
  }
}

async function login() {
  if (submitting.value || loginStep.value !== 'PASSWORD') return
  submitting.value = true
  error.value = ''
  try {
    const response = await accountRequest('/login', {
      method: 'POST',
      body: JSON.stringify({ qq: qq.value.trim(), password: password.value })
    })
    csrfToken.value = response.csrf_token || ''
    if (kept.value) setKept(null)
    setAccount(response.account)
    password.value = ''
    await loadQueueState()
  } catch (loginError) {
    error.value = loginError.message
  } finally {
    submitting.value = false
  }
}

async function lookupLoginAccount() {
  if (submitting.value) return
  const normalizedQq = qq.value.trim()
  if (!/^\d{5,12}$/.test(normalizedQq)) {
    error.value = normalizedQq ? 'QQ 号应为 5 至 12 位数字。' : '请输入 QQ 号。'
    return
  }
  submitting.value = true
  error.value = ''
  forgotPasswordVisible.value = false
  try {
    const response = await accountRequest('/login-lookup', {
      method: 'POST',
      body: JSON.stringify({ qq: normalizedQq })
    })
    if (response.bound === true) {
      loginStep.value = 'PASSWORD'
      password.value = ''
    } else {
      lookupState.value = ['PROFILE', 'NONE'].includes(response.state) ? response.state : null
      // An older server says neither: the page then only tells how to bind.
      lookupCanRemember.value = lookupState.value === 'PROFILE' && response.can_remember === true
      lookupProfile.value = response.profile || null
      loginStep.value = 'UNBOUND'
    }
  } catch (lookupError) {
    error.value = lookupError.message
  } finally {
    submitting.value = false
  }
}

// 在此设备上记住这份资料: back to the queue, whose 我的排队 now follows this profile (W1).
async function remember() {
  if (submitting.value || !lookupCanRemember.value) return
  submitting.value = true
  error.value = ''
  try {
    const response = await rememberProfile(qq.value.trim(), props.request || fetch)
    setKept(response)
    loginStep.value = 'QQ'
    emit('close')
  } catch (rememberError) {
    error.value = rememberError.message
  } finally {
    submitting.value = false
  }
}

// 取消记住 (A6): the page becomes the sign-in, as after 退出登录.
async function forget() {
  if (submitting.value) return
  submitting.value = true
  error.value = ''
  try {
    await forgetKeptProfile(kept.value?.csrf_token || '', props.request || fetch)
    forgetVisible.value = false
    qq.value = ''
    loginStep.value = 'QQ'
    setKept(null)
    emit('queue-state', null)
  } catch (forgetError) {
    forgetVisible.value = false
    error.value = forgetError.message
  } finally {
    submitting.value = false
  }
}

function scanBindingCode() {
  bindingGuideVisible.value = false
  openPage('scan')
}

function resetLoginStep() {
  if (submitting.value) return
  loginStep.value = 'QQ'
  password.value = ''
  error.value = ''
  forgotPasswordVisible.value = false
}

function handleLoginQqInput(event) {
  qq.value = String(event.target.value || '').replace(/\D/g, '').slice(0, 12)
  if (event.target.value !== qq.value) event.target.value = qq.value
  error.value = ''
}

async function completeBinding() {
  if (submitting.value) return
  if (password.value !== passwordConfirmation.value) {
    error.value = '两次输入的密码不一致。'
    return
  }
  submitting.value = true
  error.value = ''
  try {
    const response = await accountRequest(
      `/bindings/${encodeURIComponent(props.bindingToken)}/complete`,
      { method: 'POST', body: JSON.stringify({ password: password.value }) }
    )
    csrfToken.value = response.csrf_token || ''
    // The browser is signed in now: what it kept gave way to the account.
    if (kept.value) setKept(null)
    setAccount(response.account)
    bindingCompleted.value = true
    password.value = ''
    passwordConfirmation.value = ''
    emit('bound')
    if (response.check_in) followBindingCheckIn(response.check_in)
    await loadQueueState()
  } catch (bindingError) {
    error.value = bindingError.message
  } finally {
    submitting.value = false
  }
}

// The server has sent the check-in on, or says why it could not; the account is bound either way.
async function followBindingCheckIn(checkIn) {
  const commandId = checkIn.command?.command_id
  if (!commandId) {
    bindingCheckIn.value = { kind: 'FAILED', title: '签到没有完成', detail: checkIn.error || '' }
    return
  }
  bindingCheckIn.value = { kind: 'WAITING' }
  bindingCheckIn.value = await followOnSiteCheckIn(async () => {
    const response = await fetchWithTimeout(`${QUEUE_COMMAND_STATUS_API_URL}/${encodeURIComponent(commandId)}`, {
      cache: 'no-store',
      credentials: 'include',
      headers: { Accept: 'application/json' }
    }, undefined, props.request || fetch)
    if (!response.ok) throw Object.assign(new Error('unreadable'), { status: response.status })
    return response.json()
  })
  await loadQueueState()
}

async function logout() {
  if (submitting.value || avatarSubmitting.value) return
  submitting.value = true
  error.value = ''
  try {
    await accountRequest('/logout', {
      method: 'POST',
      headers: csrfHeaders()
    })
    clearAccountSession()
  } catch (logoutError) {
    error.value = logoutError.message
  } finally {
    submitting.value = false
  }
}

function avatarInitial(profile) {
  const nickname = String(profile?.nickname || '').trim()
  return nickname ? Array.from(nickname)[0] : '?'
}

function openAvatarPicker() {
  if (avatarSubmitting.value || !account.value) return
  avatarError.value = ''
  avatarNotice.value = ''
  avatarInput.value?.click()
}

async function handleAvatarInput(event) {
  const file = event.target.files?.[0]
  event.target.value = ''
  if (!file || !account.value?.profile) return
  avatarError.value = ''
  avatarNotice.value = ''
  if (!file.type.startsWith('image/')) {
    avatarError.value = '请选择图片文件。'
    return
  }
  if (file.size > 8 * 1024 * 1024) {
    avatarError.value = '头像文件不能超过 8 MB。'
    return
  }
  avatarSubmitting.value = true
  try {
    const body = new FormData()
    body.append('expected_profile_revision', String(account.value.profile.profile_revision))
    body.append('avatar', file, file.name || 'avatar')
    const response = await accountRequest('/avatar', {
      method: 'POST',
      headers: csrfHeaders(),
      body
    })
    setAccount(response.account)
    avatarNotice.value = response.changed ? '头像已更新。' : '头像没有变化。'
  } catch (uploadError) {
    avatarError.value = uploadError.message
    if (uploadError.code === 'PLAYER_PROFILE_CHANGED') await load()
  } finally {
    avatarSubmitting.value = false
  }
}

// The fields of the page shown that differ from the account.
function changedSectionFields() {
  const fields = SECTION_FIELDS[page.value] || []
  const changed = {}
  fields.forEach((key) => {
    if (profileDraft.value?.[key] !== originalProfile.value?.[key]) changed[key] = profileDraft.value[key]
  })
  return changed
}

const qqChanged = computed(() => (
  Boolean(profileDraft.value && originalProfile.value) &&
  profileDraft.value.qq_number !== originalProfile.value.qq_number
))

async function saveSection() {
  if (profileSubmitting.value || !profileDraft.value || !account.value?.profile) return
  profileError.value = ''
  profileNotice.value = ''
  const changedFields = changedSectionFields()
  if (!Object.keys(changedFields).length) {
    profileNotice.value = '没有需要保存的修改。'
    return
  }
  if (Object.prototype.hasOwnProperty.call(changedFields, 'qq_number')) {
    if (!currentPassword.value) {
      profileError.value = '修改 QQ 号前需要输入当前账户密码。'
      return
    }
    changedFields.current_password = currentPassword.value
  }
  profileSubmitting.value = true
  try {
    const response = await accountRequest('/profile', {
      method: 'PATCH',
      headers: csrfHeaders(),
      body: JSON.stringify({
        expected_profile_revision: account.value.profile.profile_revision,
        ...changedFields
      })
    })
    setAccount(response.account)
    profileNotice.value = response.changed
      ? '资料已保存，现场终端会在下一次与服务端同步后更新。'
      : '没有需要保存的修改。'
  } catch (saveError) {
    // Changed elsewhere meanwhile (a terminal's edit, the player app): the page reads the
    // account again, which resets the drafts and their messages, and then says why it did not
    // save, as the player app does (review 2026-12-16: the reason vanished and the switch just
    // sprang back).
    if (saveError.code === 'PLAYER_PROFILE_CHANGED') await load()
    profileError.value = saveError.message
  } finally {
    profileSubmitting.value = false
  }
}

async function changePassword() {
  if (passwordSubmitting.value) return
  passwordSubmitting.value = true
  passwordError.value = ''
  passwordNotice.value = ''
  try {
    const response = await accountRequest('/password', {
      method: 'POST',
      headers: csrfHeaders(),
      body: JSON.stringify({
        current_password: passwordForm.value.current,
        new_password: passwordForm.value.next,
        new_password_confirmation: passwordForm.value.confirmation
      })
    })
    setAccount(response.account)
    passwordNotice.value = response.message || '密码已修改。'
  } catch (passwordChangeError) {
    passwordError.value = passwordChangeError.message
  } finally {
    passwordSubmitting.value = false
  }
}

function hasUnsavedForm() {
  if (page.value === 'binding') return Boolean(password.value || passwordConfirmation.value)
  if (page.value === 'password') {
    return Boolean(passwordForm.value.current || passwordForm.value.next || passwordForm.value.confirmation)
  }
  return Object.keys(changedSectionFields()).length > 0 || Boolean(currentPassword.value)
}

// ← 返回: a settings page goes back to the account; the account, the sign-in and the binding
// leave for the queue.
function goBack() {
  if (avatarSubmitting.value) return
  if (hasUnsavedForm() && !window.confirm(UNSAVED_LEAVE_CONFIRMATION)) return
  if (SECTIONS.includes(page.value) || page.value === 'keptNotifications') {
    leavePage('account')
    return
  }
  emit('close')
}

function openSection(section) {
  error.value = ''
  avatarError.value = ''
  avatarNotice.value = ''
  openPage(`account/${section}`)
}

function changeSetting({ key, value }) {
  if (profileDraft.value) profileDraft.value[key] = value
}

const notificationsSummary = computed(() => (
  account.value?.profile?.notification_enabled === false ? '已关闭' : '已开启'
))

function profileSubtitle(profile) {
  if (!profile) return ''
  // The number only, as on the phone: the QQ number is in 资料与偏好.
  return `玩家编号 ${profile.public_player_id || '等待分配'}`
}

const accountSubtitle = computed(() => profileSubtitle(account.value?.profile))

// The kept profile's notices, shown and not changed (principle 2).
const keptSettings = computed(() => notificationSettings(kept.value?.profile))
const keptNotificationsSummary = computed(() => (
  kept.value?.profile?.notification_enabled === false ? '已关闭' : '已开启'
))

// W1 offers to keep the profile of a QQ without an account.
const keepOffered = computed(() => lookupState.value === 'PROFILE' && lookupCanRemember.value)

// The binding of a profile other than the kept one ends what the browser keeps.
const bindingReplacesKept = computed(() => {
  const keptProfile = kept.value?.profile
  const bound = binding.value?.profile
  if (!keptProfile || !bound) return ''
  const same = keptProfile.public_player_id && bound.public_player_id
    ? keptProfile.public_player_id === bound.public_player_id
    : keptProfile.qq_number === bound.qq_number
  return same ? '' : keptBindingOtherProfileNote(keptProfile.nickname)
})

const unboundNote = computed(() => {
  if (lookupState.value === 'PROFILE') {
    return {
      title: '这个 QQ 仅绑定了本地玩家资料',
      text: '请在现场终端依次点按右上角的 ⋮ 和“玩家资料库”，打开这份资料后点按“绑定玩家账户”并扫码设置密码。完成后，再使用 QQ 号和密码登录。'
    }
  }
  if (lookupState.value === 'NONE') {
    return {
      title: '这个 QQ 尚未绑定玩家资料',
      text: '请在现场终端创建玩家资料时，用手机扫描二维码创建玩家账户。完成后，再使用 QQ 号和密码登录。'
    }
  }
  return {
    title: '这个 QQ 尚未绑定玩家账户',
    text: '请先在现场终端依次点按右上角的 ⋮ 和“玩家资料库”，打开对应的玩家资料后点按“绑定玩家账户”并扫码设置密码。完成绑定后，再使用 QQ 号和密码登录。'
  }
})

// A settings page always opens on what the account holds, without the notices of another page.
watch(() => props.section, () => {
  resetDrafts()
  error.value = ''
  if (typeof window !== 'undefined') window.scrollTo(0, 0)
})

onMounted(() => {
  load()
})
</script>

<template>
  <div class="account-page">
    <div class="q-nav">
      <button class="q-back" type="button" :disabled="avatarSubmitting" @click="goBack">
        <ArrowLeft :size="18" aria-hidden="true" />返回
      </button>
    </div>

    <div class="q-page">
      <p v-if="testing" class="q-hint account-test-line">{{ TEST_NOTICE_LINE }}</p>

      <OutcomePage v-if="loading" mark="WAITING" title="正在读取账户信息" />

      <!-- 绑定玩家账户 -->
      <template v-else-if="page === 'binding'">
        <h1 class="q-page-title">绑定玩家账户</h1>
        <form v-if="binding" @submit.prevent="completeBinding">
          <div class="account-player-card">
            <div class="account-player-top">
              <span class="q-avatar" :style="{ width: '44px', height: '44px', fontSize: '18px' }">{{ avatarInitial(binding.profile) }}</span>
              <span>
                <b>{{ binding.profile.nickname }}</b>
                <small>玩家编号 {{ binding.profile.public_player_id || '等待分配' }}</small>
              </span>
            </div>
            <div class="account-player-row"><span>QQ 号</span><b>{{ binding.profile.qq_number }}</b></div>
          </div>
          <p class="q-intro account-intro-after-card">
            设置密码后，可以使用 QQ 号和密码登录玩家账户。{{ binding.check_in ? '绑定后自动完成现场签到。' : '' }}
          </p>
          <p v-if="bindingReplacesKept" class="q-hint">{{ bindingReplacesKept }}</p>
          <label class="q-label" for="account-binding-password">设置密码</label>
          <input id="account-binding-password" v-model="password" class="q-input" type="password" autocomplete="new-password"
            minlength="8" maxlength="128" placeholder="至少 8 个字符" required />
          <label class="q-label" for="account-binding-confirmation">再次输入密码</label>
          <input id="account-binding-confirmation" v-model="passwordConfirmation" class="q-input" type="password"
            autocomplete="new-password" minlength="8" maxlength="128" placeholder="再次输入密码" required />
          <p v-if="error" class="q-hint account-error" role="alert">{{ error }}</p>
          <div class="q-fixed"><div>
            <button class="q-primary" type="submit" :disabled="submitting">{{ submitting ? '正在绑定' : '确认绑定' }}</button>
          </div></div>
        </form>
        <div v-else-if="error" class="q-status t-warn" role="alert"><b class="q-status-title">无法绑定玩家账户</b><span>{{ error }}</span></div>
      </template>

      <!-- The check-in that follows a binding opened by 扫码签到 on the terminal. -->
      <template v-else-if="page === 'checkIn'">
        <OutcomePage v-if="bindingCheckIn.kind === 'WAITING'" mark="WAITING" title="正在等待现场终端确认" text="玩家账户已绑定，正在完成现场签到。请保持页面打开。" />
        <OutcomePage v-else-if="bindingCheckIn.kind === 'DONE'" mark="DONE" title="现场签到已完成" text="玩家账户已绑定。">
          <template #actions><button class="q-primary" type="button" @click="emit('close')">查看排队状态</button></template>
        </OutcomePage>
        <OutcomePage v-else mark="WARNING" :title="bindingCheckIn.title"
          :text="`玩家账户已绑定。${bindingCheckIn.detail}${bindingCheckIn.kind === 'FAILED' ? '请扫描现场终端首页的二维码完成签到。' : ''}`">
          <template #actions><button class="q-primary" type="button" @click="emit('close')">查看排队状态</button></template>
        </OutcomePage>
      </template>

      <!-- 登录玩家账户: the QQ first, then the password. -->
      <template v-else-if="page === 'login'">
        <h1 class="q-page-title">登录玩家账户</h1>
        <form v-if="loginStep === 'QQ'" @submit.prevent="lookupLoginAccount">
          <label class="q-label" for="account-login-qq">QQ 号</label>
          <input id="account-login-qq" class="q-input" :value="qq" type="text" inputmode="numeric" autocomplete="username"
            maxlength="12" placeholder="输入 QQ 号" required @input="handleLoginQqInput" />
          <p v-if="error" class="q-hint account-error" role="alert">{{ error }}</p>
          <div class="q-fixed"><div>
            <button class="q-primary" type="submit" :disabled="submitting">{{ submitting ? '正在查询' : '继续' }}</button>
          </div></div>
        </form>
        <form v-else-if="loginStep === 'PASSWORD'" @submit.prevent="login">
          <p class="q-label">QQ 号</p>
          <div class="q-qq-row">
            <b>{{ qq }}</b>
            <button type="button" class="q-text-btn account-change-qq" :disabled="submitting" @click="resetLoginStep">更换 QQ 号</button>
          </div>
          <label class="q-label" for="account-login-password">账户密码</label>
          <input id="account-login-password" v-model="password" class="q-input" type="password" autocomplete="current-password"
            maxlength="128" placeholder="输入账户密码" required autofocus />
          <button type="button" class="q-link account-forgot" :aria-expanded="forgotPasswordVisible ? 'true' : 'false'"
            @click="forgotPasswordVisible = !forgotPasswordVisible">忘记密码？</button>
          <p v-if="forgotPasswordVisible" class="q-hint">忘记密码时，请联系管理员核验身份并重置密码。</p>
          <p v-if="error" class="q-hint account-error" role="alert">{{ error }}</p>
          <div class="q-fixed"><div>
            <button class="q-primary" type="submit" :disabled="submitting">{{ submitting ? '正在登录' : '登录' }}</button>
          </div></div>
        </form>
        <template v-else>
          <p class="q-label">QQ 号</p>
          <div class="q-qq-row">
            <b>{{ qq }}</b>
            <button type="button" class="q-text-btn account-change-qq" :disabled="submitting" @click="resetLoginStep">更换 QQ 号</button>
          </div>
          <!-- W1: a profile without an account can be kept in this browser (1.4.0). -->
          <template v-if="keepOffered">
            <div class="q-status t-warn account-unbound">
              <b class="q-status-title">{{ KEEP_NOTE_TITLE }}</b>
              <span>{{ KEEP_NOTE_TEXT }}</span>
            </div>
            <div v-if="lookupProfile" class="account-player-card account-keep-card">
              <div class="account-player-top">
                <span class="q-avatar" :style="{ width: '44px', height: '44px', fontSize: '18px' }">
                  <img v-if="lookupProfile.avatar_url && !avatarLoadFailed" :src="lookupProfile.avatar_url" alt=""
                    @error="avatarLoadFailed = true" />
                  <template v-else>{{ avatarInitial(lookupProfile) }}</template>
                </span>
                <span>
                  <b>{{ lookupProfile.nickname }}</b>
                  <small>玩家编号 {{ lookupProfile.public_player_id || '等待分配' }}</small>
                </span>
              </div>
            </div>
            <p v-if="markedSelfName" class="q-hint account-keep-mark">{{ KEEP_REPLACES_MARK }}</p>
            <div class="q-fixed"><div class="q-button-stack account-keep-actions">
              <button class="q-primary" type="button" :disabled="submitting" @click="remember">{{ KEEP_ACTION }}</button>
              <button class="q-secondary" type="button" :disabled="submitting" @click="openPage('scan')">{{ KEEP_SCAN_ACTION }}</button>
            </div></div>
          </template>
          <div v-else class="q-status t-warn account-unbound">
            <b class="q-status-title">{{ unboundNote.title }}</b>
            <span><MoreIconText :text="unboundNote.text" /></span>
          </div>
        </template>
        <div v-if="!loading && error && !['QQ', 'PASSWORD'].includes(loginStep)" class="q-hint account-error" role="alert">{{ error }}</div>
      </template>

      <!-- 玩家账户 -->
      <template v-else-if="page === 'home'">
        <div class="q-acc-head">
          <span class="q-avatar" :style="{ width: '64px', height: '64px', fontSize: '26px' }">
            <img v-if="account.profile.avatar_url && !avatarLoadFailed" :src="account.profile.avatar_url" alt=""
              @error="avatarLoadFailed = true" />
            <template v-else>{{ avatarInitial(account.profile) }}</template>
          </span>
          <h2>{{ account.profile.nickname }}<GenderMark :gender="account.profile.gender" /></h2>
          <p><DotText :text="accountSubtitle" /></p>
          <button class="q-link" type="button" :disabled="avatarSubmitting" @click="openAvatarPicker">
            {{ avatarSubmitting ? '正在上传头像' : '修改头像' }}
          </button>
          <input ref="avatarInput" class="account-avatar-input" type="file" accept="image/*" @change="handleAvatarInput" />
          <p v-if="avatarError" class="q-hint account-error" role="alert">{{ avatarError }}</p>
          <p v-else-if="avatarNotice" class="q-hint" role="status">{{ avatarNotice }}</p>
        </div>
        <p v-if="bindingCompleted" class="account-bound" role="status">玩家账户已绑定</p>
        <div class="q-list">
          <button class="q-li" type="button" @click="openSection('profile')">
            <span class="q-li-main"><b>资料与偏好</b><span>昵称、性别、默认游玩偏好和 QQ 号。</span></span>
            <ChevronRight class="account-chev" :size="16" aria-hidden="true" />
          </button>
          <button class="q-li" type="button" @click="openSection('notifications')">
            <span class="q-li-main"><b>排队通知</b></span>
            <span class="q-value">{{ notificationsSummary }}</span>
            <ChevronRight class="account-chev" :size="16" aria-hidden="true" />
          </button>
          <button class="q-li" type="button" @click="openSection('privacy')">
            <span class="q-li-main"><b>隐私与权限</b><span>机厅到访情况的公开范围和现场终端权限。</span></span>
            <ChevronRight class="account-chev" :size="16" aria-hidden="true" />
          </button>
          <button class="q-li" type="button" @click="openSection('password')">
            <span class="q-li-main"><b>修改密码</b></span>
            <ChevronRight class="account-chev" :size="16" aria-hidden="true" />
          </button>
        </div>
        <p class="q-hint account-note">玩家账户绑定的是当前机厅的玩家资料。修改将在现场终端下一次连接服务端后生效。</p>
        <p v-if="error" class="q-hint account-error" role="alert">{{ error }}</p>
        <button class="q-secondary" type="button" :disabled="submitting || avatarSubmitting" @click="logout">
          {{ submitting ? '正在退出' : '退出登录' }}
        </button>
      </template>

      <!-- W3: the profile this browser keeps (1.4.0), with nothing to edit. -->
      <template v-else-if="page === 'kept'">
        <div class="q-acc-head">
          <span class="q-avatar" :style="{ width: '64px', height: '64px', fontSize: '26px' }">
            <img v-if="kept.profile.avatar_url && !avatarLoadFailed" :src="kept.profile.avatar_url" alt=""
              @error="avatarLoadFailed = true" />
            <template v-else>{{ avatarInitial(kept.profile) }}</template>
          </span>
          <h2>{{ kept.profile.nickname }}<GenderMark :gender="kept.profile.gender" /></h2>
          <p><DotText :text="profileSubtitle(kept.profile)" /></p>
          <p><DotText :text="KEPT_ACCOUNT_LINE" /></p>
        </div>
        <p class="q-hint account-kept-note">{{ KEPT_PROFILE_NOTE }}</p>
        <div class="q-list">
          <button class="q-li" type="button" @click="openSection('notifications')">
            <span class="q-li-main"><b>排队通知</b></span>
            <span class="q-value">{{ keptNotificationsSummary }}</span>
            <ChevronRight class="account-chev" :size="16" aria-hidden="true" />
          </button>
          <button class="q-li" type="button" @click="bindingGuideVisible = true">
            <span class="q-li-main"><b>{{ BIND_ACCOUNT }}</b></span>
            <ChevronRight class="account-chev" :size="16" aria-hidden="true" />
          </button>
        </div>
        <p v-if="error" class="q-hint account-error" role="alert">{{ error }}</p>
        <button class="q-secondary account-forget" type="button" :disabled="submitting" @click="forgetVisible = true">{{ FORGET_KEPT }}</button>
      </template>

      <!-- 排队通知 of a kept profile: shown, not changed; this browser's push can be turned on. -->
      <template v-else-if="page === 'keptNotifications'">
        <h1 class="q-page-title">排队通知</h1>
        <div class="account-notification-settings">
          <MobileProfileSettings :settings="keptSettings" :show-visibility="false" read-only />
        </div>
        <p class="q-hint">{{ KEPT_NOTIFICATIONS_NOTE }}</p>
        <slot name="push" :kept="true" />
      </template>

      <!-- 资料与偏好 -->
      <form v-else-if="page === 'profile' && profileDraft" @submit.prevent="saveSection">
        <h1 class="q-page-title">资料与偏好</h1>
        <label class="q-label" for="account-nickname">昵称</label>
        <input id="account-nickname" v-model.trim="profileDraft.nickname" class="q-input" type="text" maxlength="18"
          autocomplete="nickname" required />
        <ProfileChoices v-model="profileDraft.gender" kind="gender" />
        <ProfileChoices v-model="profileDraft.default_preference" kind="preference" />
        <label class="q-label" for="account-qq">QQ 号</label>
        <input id="account-qq" v-model.trim="profileDraft.qq_number" class="q-input" type="text" inputmode="numeric"
          maxlength="12" autocomplete="off" required />
        <p class="q-hint">QQ 号用于登录玩家账户，也会显示在登记详情中，供现场联系。</p>
        <template v-if="qqChanged">
          <label class="q-label" for="account-current-password">当前账户密码</label>
          <input id="account-current-password" v-model="currentPassword" class="q-input" type="password"
            autocomplete="current-password" maxlength="128" placeholder="修改 QQ 号时必须填写" />
        </template>
        <ProfileChoices v-model="profileDraft.qq_visibility" kind="visibility" />
        <p v-if="profileError" class="q-hint account-error" role="alert">{{ profileError }}</p>
        <p v-if="profileNotice" class="q-hint account-notice" role="status">{{ profileNotice }}</p>
        <div class="q-fixed"><div>
          <button class="q-primary" type="submit" :disabled="profileSubmitting">{{ profileSubmitting ? '正在保存' : '保存玩家资料' }}</button>
        </div></div>
      </form>

      <!-- 排队通知 -->
      <form v-else-if="page === 'notifications' && profileDraft" @submit.prevent="saveSection">
        <h1 class="q-page-title">排队通知</h1>
        <!-- The switches shared with the profile forms of the scan pages (MobileProfileSettings.vue). -->
        <div class="account-notification-settings">
          <MobileProfileSettings :settings="profileDraft" :show-visibility="false" @change="changeSetting" />
        </div>
        <!-- 网页推送: the switch of web push on this device (pwa.js), given by the host once push
             works; nothing is shown before (docs/mockups/web-account-2026-12.html). -->
        <slot name="push" :kept="false" />
        <p v-if="profileError" class="q-hint account-error" role="alert">{{ profileError }}</p>
        <p v-if="profileNotice" class="q-hint account-notice" role="status">{{ profileNotice }}</p>
        <div class="q-fixed"><div>
          <button class="q-primary" type="submit" :disabled="profileSubmitting">{{ profileSubmitting ? '正在保存' : '保存设置' }}</button>
        </div></div>
      </form>

      <!-- 隐私与权限 -->
      <form v-else-if="page === 'privacy' && profileDraft" @submit.prevent="saveSection">
        <h1 class="q-page-title">隐私与权限</h1>
        <div class="q-list account-visits">
          <button type="button" class="q-li" :aria-expanded="visitsOpen" aria-controls="visit-choices"
            :disabled="profileSubmitting" @click="visitsOpen = !visitsOpen">
            <span class="q-li-main"><b>公开机厅到访情况</b></span>
            <span class="q-value">{{ visitChoices.find(choice => choice.key === profileDraft.venue_visit_visibility)?.value }}</span>
            <ChevronRight class="account-chev" :class="{ 'is-expanded': visitsOpen }" :size="16" aria-hidden="true" />
          </button>
          <div v-show="visitsOpen" id="visit-choices" role="radiogroup" aria-label="公开机厅到访情况">
            <button v-for="choice in visitChoices" :key="choice.key" class="q-li q-choice" type="button" role="radio"
              :class="{ 'is-on': profileDraft.venue_visit_visibility === choice.key }"
              :aria-checked="profileDraft.venue_visit_visibility === choice.key" :disabled="profileSubmitting"
              @click="profileDraft.venue_visit_visibility = choice.key; visitsOpen = false">
              <span class="q-radio" :class="{ 'is-on': profileDraft.venue_visit_visibility === choice.key }" aria-hidden="true"></span>
              <span class="q-li-main"><b>{{ choice.title }}</b><span>{{ choice.detail }}</span></span>
            </button>
          </div>
        </div>
        <div class="q-list">
          <button class="q-li account-switch-row" type="button" role="switch"
            :aria-checked="profileDraft.terminal_editing_allowed ? 'true' : 'false'"
            @click="profileDraft.terminal_editing_allowed = !profileDraft.terminal_editing_allowed">
            <span class="q-li-main"><b>允许现场终端编辑资料</b><span>关闭后，在现场终端编辑资料前，须由本人扫码认证。</span></span>
            <span class="q-switch" :class="{ 'is-on': profileDraft.terminal_editing_allowed }" aria-hidden="true"></span>
          </button>
          <button v-if="profileDraft.terminal_operation_allowed !== undefined" class="q-li account-switch-row" type="button" role="switch"
            :aria-checked="profileDraft.terminal_operation_allowed ? 'true' : 'false'"
            @click="profileDraft.terminal_operation_allowed = !profileDraft.terminal_operation_allowed">
            <span class="q-li-main"><b>允许现场终端操作登记</b><span>关闭后，在现场终端更改游玩偏好、转至其他机台、延后游玩或退出排队前，须由本人扫码认证。固定组合中的任一名玩家均可认证。现场终端无法连接服务端时，仍可直接操作登记。</span></span>
            <span class="q-switch" :class="{ 'is-on': profileDraft.terminal_operation_allowed }" aria-hidden="true"></span>
          </button>
        </div>
        <p v-if="profileError" class="q-hint account-error" role="alert">{{ profileError }}</p>
        <p v-if="profileNotice" class="q-hint account-notice" role="status">{{ profileNotice }}</p>
        <div class="q-fixed"><div>
          <button class="q-primary" type="submit" :disabled="profileSubmitting">{{ profileSubmitting ? '正在保存' : '保存设置' }}</button>
        </div></div>
      </form>

      <!-- 修改密码 -->
      <form v-else-if="page === 'password'" @submit.prevent="changePassword">
        <h1 class="q-page-title">修改密码</h1>
        <p class="q-intro">修改密码后，此设备保持登录，其他设备上的登录将立即退出。</p>
        <label class="q-label" for="account-password-current">当前密码</label>
        <input id="account-password-current" v-model="passwordForm.current" class="q-input" type="password"
          autocomplete="current-password" maxlength="128" placeholder="输入当前密码" required />
        <label class="q-label" for="account-password-next">新密码</label>
        <input id="account-password-next" v-model="passwordForm.next" class="q-input" type="password"
          autocomplete="new-password" minlength="8" maxlength="128" placeholder="至少 8 个字符" required />
        <label class="q-label" for="account-password-confirmation">再次输入新密码</label>
        <input id="account-password-confirmation" v-model="passwordForm.confirmation" class="q-input" type="password"
          autocomplete="new-password" minlength="8" maxlength="128" placeholder="再次输入新密码" required />
        <p v-if="passwordError" class="q-hint account-error" role="alert">{{ passwordError }}</p>
        <p v-if="passwordNotice" class="q-hint account-notice" role="status">{{ passwordNotice }}</p>
        <div class="q-fixed"><div>
          <button class="q-primary" type="submit" :disabled="passwordSubmitting">{{ passwordSubmitting ? '正在修改' : '修改密码' }}</button>
        </div></div>
      </form>

      <!-- The account could not be read. -->
      <div v-else-if="error" class="q-status t-warn" role="alert"><b class="q-status-title">暂时无法读取账户信息</b><span>{{ error }}</span></div>
    </div>

    <KeptBindingGuide v-if="bindingGuideVisible && kept" :nickname="kept.profile.nickname"
      @scan="scanBindingCode" @close="bindingGuideVisible = false" />

    <!-- A6 取消记住这份玩家资料？ -->
    <div v-if="forgetVisible && kept" class="q-dim" @click.self="forgetVisible = false">
      <section class="q-dialog" role="alertdialog" aria-modal="true" :aria-label="FORGET_KEPT_TITLE">
        <h2 class="q-dialog-title">{{ FORGET_KEPT_TITLE }}</h2>
        <p>{{ forgetKeptText(kept.profile.nickname) }}</p>
        <div class="q-confirm-row">
          <button class="q-secondary" type="button" @click="forgetVisible = false">返回</button>
          <button class="q-danger" type="button" :disabled="submitting" @click="forget">确认</button>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.account-test-line { margin: 0 0 8px; }
.account-error { color: var(--q-red); }
.account-notice { color: var(--q-success); }
.account-note { margin: 10px 0 16px; }
.account-bound { margin: 0 0 10px; text-align: center; font-size: var(--fs-caption); font-weight: 600; color: var(--q-success); }
.q-acc-head .q-link { min-height: 32px; }
.q-acc-head .q-hint { margin-top: 4px; }
.account-avatar-input { position: absolute; width: 1px; height: 1px; overflow: hidden; opacity: 0; pointer-events: none; }
/* The chevron of an entry. */
.account-chev { flex: none; color: var(--q-tert); }
.account-chev.is-expanded { transform: rotate(90deg); }
.account-visits { margin-bottom: 14px; }
.account-visits .q-choice b, .account-switch-row b { text-wrap: balance; }
.account-visits .q-value { flex: 0 1 auto; max-width: 45%; text-align: right; }
@media (max-width: 359px) {
  .account-visits > .q-li { display: grid; grid-template-columns: 1fr auto; row-gap: 4px; }
  .account-visits .q-value { grid-column: 1; max-width: none; text-align: left; }
  .account-visits .account-chev { grid-column: 2; grid-row: 1 / 3; }
}
.account-visits [role="radiogroup"] { border-top: 1px solid var(--q-line); }
/* A row with a switch: the switch on the right, centred on the row. */
.account-switch-row { display: grid; grid-template-columns: minmax(0, 1fr) auto; gap: 4px 12px; }
.account-switch-row .q-li-main { display: contents; }
.account-switch-row .q-li-main > span { grid-column: 1 / -1; margin: 0; }
.account-switch-row .q-switch { grid-column: 2; grid-row: 1; }
p.q-label { margin-bottom: 6px; }
.account-change-qq { min-height: 44px; padding: 0 14px; font-size: var(--fs-control); font-weight: 500; }
.account-forgot { display: block; margin-top: 10px; min-height: 32px; font-weight: 500; }
.account-unbound { margin-top: 12px; }
/* W1: the kept profile's card has only its top row. */
.account-player-card.account-keep-card { margin-top: 12px; padding-bottom: 12px; }
.account-keep-card .account-player-top { padding-bottom: 0; border-bottom: 0; }
.account-keep-mark { margin-top: 10px; }
.account-keep-actions { margin-top: 0; }
/* W3. */
.account-kept-note { margin: 0 0 12px; }
.account-forget { margin-top: 16px; }
/* 绑定玩家账户: the profile as the player card of 加入排队. */
.account-player-card { margin-top: 4px; padding: 12px 14px 4px; border-radius: 16px; background: var(--q-card); box-shadow: inset 0 0 0 1px var(--q-sep); }
.account-player-top { display: flex; align-items: center; gap: 12px; padding-bottom: 10px; border-bottom: 1px solid var(--q-line); }
.account-player-top b { display: block; font-size: var(--fs-section); font-weight: 600; overflow-wrap: anywhere; }
.account-player-top small { display: block; margin-top: 1px; font-size: var(--fs-caption); color: var(--q-muted); }
.account-player-row { display: flex; justify-content: space-between; gap: 16px; padding: 10px 0; font-size: var(--fs-caption); }
.account-player-row span { color: var(--q-muted); }
.account-player-row b { font-size: var(--fs-control); font-weight: 500; }
.account-intro-after-card { margin-top: 10px; }
/* 现场签到 after a binding: the result, as the result pages of 加入排队. */
</style>
