<script setup>
import ProfileChoices from './ProfileChoices.vue'
import { ArrowLeft, ChevronRight, X } from '@lucide/vue'
import TickMark from './TickMark.vue'
import { computed, onBeforeUnmount, onMounted, reactive, ref, watch } from 'vue'
import MobileProfileSettings from './MobileProfileSettings.vue'
import MoreIconText from './MoreIconText.vue'
import PreferenceOptions from './PreferenceOptions.vue'
import { avatarColor, firstCharacter } from './avatarColor.js'
import { notificationSettings } from './notificationKinds.js'
import DotText from './DotText.vue'
import OperationIcon from './OperationIcon.vue'
import GenderMark from './GenderMark.vue'
import OutcomePage from './OutcomePage.vue'
import { followOnSiteCheckIn } from './onSiteCheckIn.js'
import { onSiteConfirmationError, onSiteConfirmationResult, rememberOnSiteConfirmed, takeOnSiteConfirmScan } from './playerQueueActions.js'
import { KEPT_PREFERENCE_NOTE, readKeptProfile, readKeptQueue } from './keptProfile.js'
import { KEPT_PROFILE_CHECK_IN } from './queueActionAvailability.js'
import PairedQueueTickBox from './PairedQueueTickBox.vue'
import SoloPassTickBox from './SoloPassTickBox.vue'
import { formatMiddleDots, normalizeMachineConfiguration } from './machineConfiguration.js'
import { pairedQueueClockTime } from './pairedQueueCopy.js'
import {
  PREFERENCE_OPTIONS,
  PREFERENCE_RECOMMENDED_BADGE,
  REMEMBER_PREFERENCE_LABEL,
  rememberPreferenceOffered
} from './queueActionAvailability.js'
import { terminalSupportsQueueOperation } from './soloPassCopy.js'
import {
  CONFIRMING_REGISTRATION_DETAIL,
  CONFIRMING_RESULT_TITLE,
  fetchWithTimeout,
  isConnectionLost,
  retryWhileConnectionLost
} from './commandDelivery.js'
import {
  CLOSING_WARNING_CONFIRM,
  CLOSING_WARNING_TITLE,
  NEW_REGISTRATION_WAIT_LABEL,
  closingWarningText,
  formatWaitAmount,
  newRegistrationWaitText,
  newRegistrationWaitTextWithPaired,
  waitExtendsPastClosing
} from './waitEstimateCopy.js'

const props = defineProps({
  // The session of 使用移动设备登记, or empty while the page opens [onSiteCode].
  token: { type: String, default: '' },
  // The terminal's on-site code (S7, 1.1.0): ?on_site=<code>, with &machine=<A> on step 2 of the
  // terminal's join flow. It checks in the signed-in player's online registration, or opens a
  // session for the code's machine or for a machine chosen here.
  onSiteCode: { type: String, default: '' },
  onSiteMachine: { type: String, default: '' },
  request: { type: Function, default: null }
})

const QUEUE_API_URL = import.meta.env.VITE_QUEUE_STATUS_API_URL ||
  (typeof window !== 'undefined' ? `${window.location.origin}/api/queue-status` : '/api/queue-status')
const PLAYER_ACCOUNT_API_URL = import.meta.env.VITE_PLAYER_ACCOUNT_API_URL ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'player-account')
const MOBILE_API_BASE = import.meta.env.VITE_QUEUE_MOBILE_API_BASE ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'queue-mobile/sessions')
const ON_SITE_API_URL = QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'queue-mobile/on-site')
const COMMAND_API_BASE = import.meta.env.VITE_QUEUE_ONLINE_COMMAND_API_BASE ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'queue-online/commands')
const PROFILE_COOKIE = 'maimai_q_mobile_profile'
// The refusals of a new registration from the on-site code (mobile_join_refusal).
const JOIN_REFUSAL_CODES = new Set(['REGISTRATION_CLOSED', 'ONLINE_REGISTRATION_DISABLED', 'MACHINE_STOPPED', 'MACHINE_FULL', 'SYNC_DISABLED'])
const RESULT_POLL_INTERVAL = 1500
const DEFAULT_NOTIFICATIONS = Object.freeze(notificationSettings(null))
const PROFILE_FORM_ERROR_CODES = new Set([
  'QQ_ALREADY_USED',
  'NICKNAME_ALREADY_USED',
  'NICKNAME_IN_QUEUE',
  'PROFILE_SETTINGS_INVALID'
])
const step = ref('LOADING')
const session = ref(null)
const profiles = ref([])
const selectedProfile = ref(null)
const searchText = ref('')
const searching = ref(false)
const errorDetail = ref('')
const resultDetail = ref('')
const requestId = ref(createRequestId())
// While the registration, or the reading of its result, gets no answer and is made again
// (website review W-L7).
const confirming = ref(false)
// The registration last sent, for 重新提交 when its result is unknown; kept in memory only.
let submittedPayload = null
const rememberedProfileId = ref(readRememberedProfileId())
const selectedPreference = ref(null)
// The tick box of this registration: whether the system may arrange it between this machine
// and the machine paired with it. Unticked unless the player ticks it; no profile stores it.
const allowsPairedArrangement = ref(false)
// The tick box that lets registrations behind pass over this one, as on the status page: it
// starts from the profile's last answer; a new profile starts unticked.
const allowsPassing = ref(false)
// 将本次选择保存为默认游玩偏好: unticked whenever a profile is chosen, as on the terminal.
const rememberPreference = ref(false)
// What the terminal can carry out (capabilities.queue_operations of the session).
const sessionCapabilities = ref(null)
// The machines with the wait of a new registration, and the business hours, as the online join
// reads them (machines[].estimated_wait_minutes, business_hours.closes_at). Older servers leave
// both out: the page then shows no wait and asks nothing about closing time.
const sessionMachines = ref([])
const sessionBusinessHours = ref(null)
// The session in use: [props.token], or the one the on-site code opened.
const sessionToken = ref(props.token)
// Without a signed-in player the server finds profiles only by a search (decided 2026-11-28).
const searchOnly = ref(false)
// A session opened from a code without a machine: the player chooses it on the confirm page,
// after the profile, as on the terminal (join-flow-redesign-2026-12).
const machineChosenOnPhone = ref(false)
const chosenMachineId = ref(null)
// Why the confirm page selected its machine, such as 已选择上次加入排队的机台.
const machineCaption = ref('')
const checkInFailureTitle = ref('')
// 登录并签到: the account signed in to on this page, with the code still at hand.
// Two steps as the player account's login (1.2.0): the QQ first, then the password; a QQ without
// an account says how to get one (lookup: 'PROFILE', 'NONE' or null).
const signInForm = reactive({
  qq: '', password: '', submitting: false, error: '', stage: 'QQ', lookup: null, forgotVisible: false
})
// Whether a player account is signed in on this page: the page then has no choice of profiles.
const signedIn = ref(false)
// The profile this browser remembered opened the confirm page directly.
const rememberedUsed = ref(false)
// A profile kept in this browser (1.4.0) joins as itself, as a signed-in one does: it becomes the
// profile this browser chose last, which the server lists without a search. It cannot sign in
// to check in (scan check-in is for bound profiles; the terminal binds first).
const profileKept = ref(false)
// The profile this browser keeps (1.4.0), to tell it from another one chosen after the scan.
const keptProfileId = ref('')
// The card 已有线上登记 of a kept profile is left out when the queue has none that waits for its
// check-in, as in the phone app.
const keptCheckInShown = ref(true)
// The signed-in player's own profile opened the confirm page: there is no list to go back to.
const accountProfileUsed = ref(false)
// A signed-in player's registration that is already in the queue (the account API's).
const alreadyQueuedRegistration = ref(null)
// The on-site code is sent again while the server waits for the player's new online registration.
const onSiteSyncing = ref(false)
const ON_SITE_SYNC_RETRIES = 3
const ON_SITE_SYNC_RETRY_DELAY = 2000
let onSiteCheckInRetried = false
let signInReturnStep = 'SELECT'
// The warning that the new registration may not play before closing time, asked once before
// the registration is submitted. The warning is shown only once.
const closingWarningVisible = ref(false)
const closingWarningAcknowledged = ref(false)
const draftMode = ref(null)
const completionDraft = reactive(createCompletionDraft())
const newProfileDraft = reactive(createNewProfileDraft())
let searchTimer
let resultTimer
let searchSequence = 0

const sessionEndpoint = computed(() => (
  `${MOBILE_API_BASE}/${encodeURIComponent(sessionToken.value)}`
))

// The machines to choose from, as the online join lists them: what waits there and the wait of
// a new registration, or why a machine cannot be chosen.
// The page's title while a scan checks an online registration in.
const checkingIn = computed(() => step.value === 'SIGN_IN')

// The page is over: its button leads back to the queue, so there is no second 返回 at the top.
const ended = computed(() => [
  'SUCCESS', 'CHECKED_IN', 'ALREADY_QUEUED', 'REJECTED', 'CHECK_IN_FAILED', 'ERROR', 'ON_SITE_ERROR', 'SUBMIT_ERROR', 'RESULT_ERROR'
].includes(step.value))

const machineChoices = computed(() => sessionMachines.value.map((machine) => {
  const count = Number(machine?.registration_count) || 0
  const minutes = newRegistrationWaitMinutes(machine)
  const available = machine.available === true
  // May end after closing time: it can be chosen, the warning comes before the registration.
  const late = available && waitExtendsPastClosing(minutes, closesAtMillis.value)
  return {
    id: machine.id,
    name: formatMiddleDots(String(machine.name || machine.id)),
    available,
    late,
    minutes,
    description: !available
      ? String(machine.unavailable_reason || '当前不可加入')
      : late
      ? `可能晚于 ${pairedQueueClockTime(closesAtMillis.value)} 闭店`
      : (count === 0 ? '当前没有登记，可以直接开始。' : `${count} 份登记`),
    // A machine without registrations says 可以直接开始 already.
    wait: available && minutes !== null && count > 0 ? newRegistrationWaitText(minutes) : ''
  }
}))

const displayedProfiles = computed(() => {
  const remembered = rememberedProfileId.value
  return [...profiles.value].sort((first, second) => {
    if (first.profileId === remembered) return -1
    if (second.profileId === remembered) return 1
    return 0
  })
})

const confirmationProfile = computed(() => {
  if (draftMode.value === 'NEW') {
    return {
      nickname: newProfileDraft.nickname.trim(),
      gender: newProfileDraft.gender,
      defaultPreference: newProfileDraft.default_preference,
      qqNumber: newProfileDraft.qq_number.trim(),
      setupComplete: true
    }
  }
  return selectedProfile.value
})

const machineConfiguration = computed(() => normalizeMachineConfiguration(
  session.value?.machine_configuration ?? session.value?.machineConfiguration,
  {
    id: session.value?.machine_id ?? session.value?.machineId,
    name: session.value?.machine_name ?? session.value?.machineName
  }
))

const sessionMachineName = computed(() => formatMiddleDots(
  String(session.value?.machine_name ?? session.value?.machineName ?? '当前机台')
))

const singlePlayerMachine = computed(() => machineConfiguration.value.capacity === 1)

const needsCurrentPreference = computed(() => (
  !singlePlayerMachine.value &&
  confirmationProfile.value?.defaultPreference === 'ASK_EVERY_TIME'
))

// What each play preference means, in the words of 更改游玩偏好 and the terminal's join step.
const PREFERENCE_DESCRIPTIONS = Object.fromEntries(
  PREFERENCE_OPTIONS.map((option) => [option.value, option.description])
)

// The machine that forms a pair with this session's machine, if the venue has set one up.
const pairedMachineName = computed(() => {
  const name = session.value?.paired_machine_name ?? session.value?.pairedMachineName
  return name ? formatMiddleDots(String(name)) : null
})

// The tick box is offered only where the system can arrange registrations between this
// machine and the one paired with it.
const showsPairedTickBox = computed(() => (
  session.value?.paired_machine_queueing_available === true && Boolean(pairedMachineName.value)
))

// This registration's play preference, as it will be submitted.
const effectivePreference = computed(() => (
  singlePlayerMachine.value
    ? 'SOLO'
    : needsCurrentPreference.value
    ? selectedPreference.value
    : confirmationProfile.value?.defaultPreference
))

// Offered where the terminal knows the choice and only for 单人游玩 on a machine for two.
const passingAvailable = computed(() => (
  !singlePlayerMachine.value &&
  terminalSupportsQueueOperation(sessionCapabilities.value, 'SET_ALLOWS_PASSING')
))

const showsPassingTickBox = computed(() => (
  passingAvailable.value && effectivePreference.value === 'SOLO'
))

// A profile that always plays alone gets the tick box on its own, as on the status page.
const passingForSoloDefault = computed(() => (
  showsPassingTickBox.value && !needsCurrentPreference.value
))

// The tick row under the play preference, where the terminal offers it: the profile asks every
// time and the machine takes two players (rememberPreferenceOffered).
const rememberOffered = computed(() => (
  rememberPreferenceOffered(needsCurrentPreference.value, sessionCapabilities.value?.queue_operations)
))

function sessionMachineEntry(machineId) {
  if (!machineId) return null
  return sessionMachines.value.find((machine) => machine?.id === machineId) || null
}

function newRegistrationWaitMinutes(machine) {
  const minutes = machine?.estimated_wait_minutes
  return typeof minutes === 'number' && Number.isFinite(minutes) && minutes >= 0
    ? Math.trunc(minutes)
    : null
}

const currentMachineEntry = computed(() => (
  sessionMachineEntry(session.value?.machine_id ?? session.value?.machineId)
))

// 新登记预计等待 of this session's machine, as the online join shows it. With the tick box for
// the two machines on, the registration may play at the other machine first: that machine's wait
// is shown when it is the earlier one, as the earliest.
const newRegistrationWaitSummary = computed(() => {
  const machine = currentMachineEntry.value
  if (machine?.available !== true) return null
  const pairedMachine = showsPairedTickBox.value && allowsPairedArrangement.value
    ? sessionMachineEntry(session.value?.paired_machine_id ?? session.value?.pairedMachineId)
    : null
  return newRegistrationWaitTextWithPaired(
    newRegistrationWaitMinutes(machine),
    pairedMachine?.available === true ? newRegistrationWaitMinutes(pairedMachine) : null
  )
})

// The closing time of the business hours in force, or null.
const closesAtMillis = computed(() => {
  const hours = sessionBusinessHours.value
  const value = hours?.enabled === true ? hours.closes_at : null
  if (typeof value !== 'number' || !Number.isFinite(value)) return null
  return value < 1_000_000_000_000 ? value * 1000 : value
})

// The sentence of the warning, as the online join and the terminal write it. No other machine is
// named in it: where the machine is chosen on this page, the choice stands above the button.
const closingWarningSentence = computed(() => closingWarningText({
  machineName: sessionMachineName.value,
  minutes: newRegistrationWaitMinutes(currentMachineEntry.value),
  closingTime: closesAtMillis.value === null ? null : pairedQueueClockTime(closesAtMillis.value)
}))

function needsClosingWarning() {
  return !closingWarningAcknowledged.value && waitExtendsPastClosing(
    newRegistrationWaitMinutes(currentMachineEntry.value),
    closesAtMillis.value
  )
}

function confirmClosingWarning() {
  closingWarningVisible.value = false
  closingWarningAcknowledged.value = true
  submitRegistration()
}

const newProfileValid = computed(() => (
  inRange(codePointLength(newProfileDraft.nickname.trim()), [1, 18]) &&
  /^\d{5,12}$/.test(newProfileDraft.qq_number.trim()) &&
  ['MALE', 'FEMALE', 'UNDISCLOSED'].includes(newProfileDraft.gender) &&
  ['SOLO', 'OPEN_TO_JOIN', 'ASK_EVERY_TIME'].includes(newProfileDraft.default_preference)
))

// Why 继续核对 is grey, in the terminal's words (its 创建玩家资料), above the button.
const qqNumberProblem = (value) => {
  if (!value.trim()) return '请输入 QQ 号。'
  return /^\d{5,12}$/.test(value.trim()) ? '' : 'QQ 号应为 5 至 12 位数字。'
}
const newProfileProblem = computed(() => {
  if (newProfileValid.value) return ''
  return newProfileDraft.nickname.trim() ? qqNumberProblem(newProfileDraft.qq_number) : '请填写昵称。'
})

const completionValid = computed(() => (
  selectedProfile.value?.qqPresent || /^\d{5,12}$/.test(completionDraft.qq_number.trim())
))

function inRange(value, [minimum, maximum]) {
  return value >= minimum && value <= maximum
}

function createCompletionDraft() {
  return {
    qq_number: '',
    qq_visibility: 'TERMINAL_ONLY',
    ...DEFAULT_NOTIFICATIONS
  }
}

function createNewProfileDraft() {
  return {
    nickname: '',
    gender: 'UNDISCLOSED',
    default_preference: 'ASK_EVERY_TIME',
    qq_number: '',
    qq_visibility: 'PUBLIC_WEBSITE',
    ...DEFAULT_NOTIFICATIONS
  }
}

function resetDraft(target, source) {
  Object.keys(target).forEach((key) => delete target[key])
  Object.assign(target, source)
}

function updateDraft(target, { key, value }) {
  if (Object.prototype.hasOwnProperty.call(target, key)) target[key] = value
}

function createRequestId() {
  if (typeof crypto !== 'undefined' && typeof crypto.randomUUID === 'function') {
    return crypto.randomUUID()
  }
  return 'xxxxxxxx-xxxx-4xxx-yxxx-xxxxxxxxxxxx'.replace(/[xy]/g, (character) => {
    const random = Math.floor(Math.random() * 16)
    const value = character === 'x' ? random : (random & 0x3) | 0x8
    return value.toString(16)
  })
}

function codePointLength(value) {
  return [...String(value || '')].length
}

function readRememberedProfileId() {
  if (typeof document === 'undefined') return null
  const item = document.cookie.split(';').map((part) => part.trim()).find((part) => (
    part.startsWith(`${PROFILE_COOKIE}=`)
  ))
  if (!item) return null
  try {
    return decodeURIComponent(item.slice(PROFILE_COOKIE.length + 1)) || null
  } catch {
    return null
  }
}

function rememberProfile(profileId) {
  if (!profileId || typeof document === 'undefined') return
  const secure = window.location.protocol === 'https:' ? '; Secure' : ''
  document.cookie = `${PROFILE_COOKIE}=${encodeURIComponent(profileId)}` +
    `; Max-Age=31536000; Path=/; SameSite=Lax${secure}`
  rememberedProfileId.value = profileId
}

function forgetRememberedProfile() {
  if (typeof document === 'undefined') return
  const secure = window.location.protocol === 'https:' ? '; Secure' : ''
  document.cookie = `${PROFILE_COOKIE}=; Max-Age=0; Path=/; SameSite=Lax${secure}`
  rememberedProfileId.value = null
}

// A request without a response throws ConnectionLostError (commandDelivery.js).
async function requestJson(url, options = {}) {
  const response = await fetchWithTimeout(url, {
    cache: 'no-store',
    headers: { Accept: 'application/json', ...(options.headers || {}) },
    ...options
  }, undefined, props.request || fetch)
  const payload = await response.json().catch(() => ({}))
  if (!response.ok) {
    const error = new Error(payload.error || '请求暂时无法完成。')
    error.code = payload.code
    error.status = response.status
    throw error
  }
  return payload
}

function normalizeProfile(source) {
  if (!source?.profile_id || !source?.nickname) return null
  return {
    profileId: source.profile_id,
    publicPlayerId: source.public_player_id || null,
    publicPlayerIdAliases: Array.isArray(source.public_player_id_aliases)
      ? source.public_player_id_aliases.filter((value) => /^\d{6}$/.test(value))
      : [],
    nickname: source.nickname,
    gender: source.gender || 'UNDISCLOSED',
    defaultPreference: source.default_preference,
    qqNumber: source.qq_number || null,
    qqPresent: source.qq_present === true,
    qqPublic: source.qq_public === true,
    notificationSettings: notificationSettings(source),
    setupComplete: source.setup_complete === true,
    // Whether this profile's player has already been shown the explanation of the tick box.
    pairedQueueExplanationShown: source.paired_machine_queueing_introduced === true,
    // The same for the explanation of letting others pass.
    passingExplanationShown: source.passing_introduced === true,
    // The player's last answer to the passing tick box.
    lastAllowsPassing: source.last_allows_passing === true,
    // The machine this profile joined last, by its letter; the confirm page selects it again.
    lastJoinedMachineId: source.last_joined_machine_id || null,
    lastJoinedAt: Number(source.last_joined_at) || null,
    revision: Number(source.profile_revision) || 1,
    usageCount: Number(source.usage_count) || 0,
    lastUsedAt: Number(source.last_used_at) || null
  }
}

async function initialize() {
  step.value = 'LOADING'
  errorDetail.value = ''
  try {
    const result = await requestJson(`${sessionEndpoint.value}/result`)
    if (result.status !== 'OPEN') {
      applyCommandResult(result)
      return
    }
    const kept = await readKeptProfile(props.request || fetch)
    profileKept.value = Boolean(kept?.kept?.profile?.profile_id)
    keptProfileId.value = kept?.kept?.profile?.profile_id || ''
    if (profileKept.value) rememberProfile(kept.kept.profile.profile_id)
    const loaded = await loadProfiles('')
    if (!loaded) return
    // A code without a machine: the profile comes first and its confirm page chooses the
    // machine, as on the terminal (join-flow-redesign-2026-12).
    await continueWithProfiles()
  } catch (error) {
    if (isTemporaryRequestError(error)) {
      step.value = 'ERROR'
      errorDetail.value = error?.message || '暂时无法读取这张二维码的信息。'
    } else {
      step.value = 'REJECTED'
      resultDetail.value = error?.message || '这张二维码已经失效。'
    }
  }
}

// The signed-in player's profile, or the one this browser remembers, or the choice of profiles.
async function continueWithProfiles() {
  try {
    const accountProfile = await readLoggedInProfile()
    signedIn.value = Boolean(accountProfile)
    if (accountProfile) {
      // Already in the queue: say where, rather than a confirm page that cannot be submitted
      // (handoff 8.70, third point; as the player app).
      const queued = await readLoggedInRegistration()
      // The on-site code read a moment after joining online, before the server held the new
      // registration, opened a new one; the queue read now holds it, so the code checks in
      // (2026-12-06). Once only: anything else is told 已在排队 as before.
      if (queued && props.onSiteCode && queued.online_registration_pending_check_in && !onSiteCheckInRetried) {
        onSiteCheckInRetried = true
        onSiteRequestId = createRequestId()
        await openOnSiteCode()
        return
      }
      if (queued) {
        alreadyQueuedRegistration.value = queued
        step.value = 'ALREADY_QUEUED'
        return
      }
      const loggedInProfile = findLoggedInProfile(accountProfile)
      if (loggedInProfile) {
        accountProfileUsed.value = true
        selectProfile(loggedInProfile)
        return
      }
      // The account may belong to another venue or the terminal has not
      // received its latest profile sync. Do not infer identity from QQ or
      // nickname; let the player explicitly choose a local profile instead.
      errorDetail.value = '当前登录的玩家资料暂未出现在当前机厅的玩家资料库中，请重新登录或手动选择玩家资料。'
    }
    // A kept profile already in the queue is told where, as a signed-in one is.
    if (!accountProfile && profileKept.value) {
      const keptQueue = await readKeptQueue(props.request || fetch)
      const keptRegistration = keptQueue.queue?.registrations?.[0] || null
      keptCheckInShown.value = !keptQueue.queue || Boolean(keptRegistration)
      if (keptRegistration) {
        alreadyQueuedRegistration.value = keptRegistration
        step.value = 'ALREADY_QUEUED'
        return
      }
    }
    const rememberedProfile = accountProfile
      ? null
      : profiles.value.find((profile) => profile.profileId === rememberedProfileId.value)
    if (rememberedProfile) {
      rememberedUsed.value = true
      selectProfile(rememberedProfile)
      return
    }
    if (rememberedProfileId.value) forgetRememberedProfile()
    step.value = 'SELECT'
  } catch (error) {
    if (isTemporaryRequestError(error)) {
      step.value = 'ERROR'
      errorDetail.value = error?.message || '暂时无法读取这张二维码的信息。'
    } else {
      step.value = 'REJECTED'
      resultDetail.value = error?.message || '这张二维码已经失效。'
    }
  }
}

async function readLoggedInProfile() {
  try {
    const payload = await requestJson(PLAYER_ACCOUNT_API_URL, {
      credentials: 'include'
    })
    return payload?.account?.profile || null
  } catch {
    // A missing account is the normal anonymous path. An unavailable account
    // endpoint must not prevent the QR registration flow from working.
    return null
  }
}

// The signed-in player's registration in the queue, or null (none, or the account API cannot say).
async function readLoggedInRegistration() {
  try {
    const payload = await requestJson(`${PLAYER_ACCOUNT_API_URL}/queue`, { credentials: 'include' })
    const registrations = Array.isArray(payload?.registrations) ? payload.registrations : []
    return registrations[0] || null
  } catch {
    return null
  }
}

function findLoggedInProfile(accountProfile) {
  const profileId = String(accountProfile?.profile_id || '')
  const publicPlayerId = String(accountProfile?.public_player_id || '')
  if (profileId) {
    const exactProfile = profiles.value.find((profile) => profile.profileId === profileId)
    if (exactProfile) return exactProfile
  }
  if (!/^\d{6}$/.test(publicPlayerId)) return null
  return profiles.value.find((profile) => (
    profile.publicPlayerId === publicPlayerId ||
    profile.publicPlayerIdAliases.includes(publicPlayerId)
  )) || null
}

async function loadProfiles(query) {
  const sequence = ++searchSequence
  searching.value = true
  try {
    const url = new URL(sessionEndpoint.value, window.location.href)
    if (query.trim()) url.searchParams.set('q', query.trim())
    // Without a signed-in player, the one profile this browser chose last time is still given.
    if (rememberedProfileId.value) url.searchParams.set('remembered', rememberedProfileId.value)
    // The player account's cookie goes along, so that a signed-in player's own profile is listed
    // (the server lists profiles without a search only for a signed-in player).
    const payload = await requestJson(url, { credentials: 'include' })
    if (sequence !== searchSequence) return
    session.value = payload.session || null
    searchOnly.value = payload.search_only === true
    machineChosenOnPhone.value = Boolean(session.value) &&
      !(session.value.machine_id ?? session.value.machineId)
    sessionCapabilities.value = payload.capabilities || null
    sessionMachines.value = Array.isArray(payload.machines) ? payload.machines : []
    sessionBusinessHours.value = payload.business_hours || null
    if (machineChosenOnPhone.value && chosenMachineId.value) applyChosenMachine()
    profiles.value = Array.isArray(payload.profiles)
      ? payload.profiles.map(normalizeProfile).filter(Boolean)
      : []
    const canonicalRememberedProfile = payload.profile_aliases?.[rememberedProfileId.value]
    if (
      canonicalRememberedProfile &&
      profiles.value.some((profile) => profile.profileId === canonicalRememberedProfile)
    ) {
      rememberProfile(canonicalRememberedProfile)
    }
    errorDetail.value = ''
    return true
  } catch (error) {
    if (sequence !== searchSequence) return
    errorDetail.value = error?.message || '玩家资料库暂时无法读取。'
    if (!session.value) step.value = 'ERROR'
    return false
  } finally {
    if (sequence === searchSequence) searching.value = false
  }
}

function selectProfile(profile) {
  selectedProfile.value = profile
  if (machineChosenOnPhone.value) preselectMachine(profile)
  allowsPairedArrangement.value = false
  rememberPreference.value = false
  allowsPassing.value = profile.lastAllowsPassing === true
  selectedPreference.value = singlePlayerMachine.value
    ? 'SOLO'
    : profile.defaultPreference === 'ASK_EVERY_TIME'
    ? null
    : profile.defaultPreference
  errorDetail.value = ''
  if (profile.setupComplete) {
    draftMode.value = 'EXISTING'
    step.value = 'CONFIRM'
    return
  }
  resetDraft(completionDraft, {
    ...createCompletionDraft(),
    ...profile.notificationSettings,
    qq_visibility: profile.qqPublic ? 'PUBLIC_WEBSITE' : 'TERMINAL_ONLY'
  })
  draftMode.value = 'COMPLETE'
  step.value = 'COMPLETE'
}

function beginNewProfile() {
  selectedProfile.value = null
  allowsPairedArrangement.value = false
  rememberPreference.value = false
  allowsPassing.value = false
  selectedPreference.value = null
  requestId.value = createRequestId()
  resetDraft(newProfileDraft, createNewProfileDraft())
  draftMode.value = 'NEW'
  step.value = 'NEW'
  errorDetail.value = ''
}

function continueNewProfile() {
  if (!newProfileValid.value) return
  if (machineChosenOnPhone.value) preselectMachine(null)
  selectedPreference.value = singlePlayerMachine.value
    ? 'SOLO'
    : newProfileDraft.default_preference === 'ASK_EVERY_TIME'
    ? null
    : newProfileDraft.default_preference
  errorDetail.value = ''
  step.value = 'CONFIRM'
}

function continueProfileCompletion() {
  if (!completionValid.value) return
  errorDetail.value = ''
  step.value = 'CONFIRM'
}

function returnFromConfirmation() {
  if (draftMode.value === 'NEW') step.value = 'NEW'
  else if (draftMode.value === 'COMPLETE') step.value = 'COMPLETE'
  else step.value = 'SELECT'
}

function notificationPayload(draft) {
  return {
    qq_visibility: draft.qq_visibility,
    ...notificationSettings(draft)
  }
}

async function submitRegistration() {
  const profile = confirmationProfile.value
  const preference = singlePlayerMachine.value
    ? 'SOLO'
    : needsCurrentPreference.value
    ? selectedPreference.value
    : profile?.defaultPreference
  if (machineChosenOnPhone.value && !chosenMachineId.value) {
    errorDetail.value = '请先选择机台。'
    return
  }
  if (!profile || !['SOLO', 'OPEN_TO_JOIN'].includes(preference)) {
    errorDetail.value = '请先选择本次游玩偏好。'
    return
  }
  // As the online join asks before it submits a registration that may come too late.
  if (needsClosingWarning()) {
    closingWarningVisible.value = true
    return
  }
  const payload = {
    request_id: requestId.value,
    preference
  }
  // The machine chosen here, for a session opened from a code without one.
  if (machineChosenOnPhone.value) payload.machine_id = chosenMachineId.value
  // Sent only when ticked: the terminal then stores the chosen preference as the profile's
  // default.
  if (rememberOffered.value && rememberPreference.value) payload.remember_preference = true
  // The tick box belongs to this registration alone. It is sent only where it was offered.
  if (showsPairedTickBox.value) {
    payload.also_queues_at_paired_machine = allowsPairedArrangement.value
  }
  // Sent, ticked or not, wherever the box was offered; the profile remembers the answer.
  if (passingAvailable.value && preference === 'SOLO') {
    payload.allows_passing = allowsPassing.value
  }
  if (draftMode.value === 'NEW') {
    payload.new_profile = {
      nickname: newProfileDraft.nickname.trim(),
      gender: newProfileDraft.gender,
      default_preference: newProfileDraft.default_preference,
      qq_number: newProfileDraft.qq_number.trim(),
      ...notificationPayload(newProfileDraft)
    }
  } else {
    payload.profile_id = selectedProfile.value.profileId
    payload.expected_profile_revision = selectedProfile.value.revision
    if (draftMode.value === 'COMPLETE') {
      payload.profile_completion = notificationPayload(completionDraft)
      if (!selectedProfile.value.qqPresent) {
        payload.profile_completion.qq_number = completionDraft.qq_number.trim()
      }
    }
  }

  await sendRegistration(payload)
}

// Sends the registration. A request that gets no answer is sent again unchanged, with the same
// request_id, so that the server returns the registration it already holds instead of creating
// another; meanwhile the page says the result is being confirmed (website review W-L7).
async function sendRegistration(payload, resending = false) {
  submittedPayload = payload
  step.value = 'SUBMITTING'
  confirming.value = resending
  errorDetail.value = ''
  try {
    const result = await retryWhileConnectionLost(() => requestJson(`${sessionEndpoint.value}/submit`, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    }), { onConnectionLost: () => { confirming.value = true } })
    confirming.value = false
    applyCommandResult(result)
  } catch (error) {
    confirming.value = false
    if (PROFILE_FORM_ERROR_CODES.has(error?.code) && draftMode.value === 'NEW') {
      step.value = 'NEW'
      errorDetail.value = error.message
      return
    }
    if (PROFILE_FORM_ERROR_CODES.has(error?.code) && draftMode.value === 'COMPLETE') {
      step.value = 'COMPLETE'
      errorDetail.value = error.message
      return
    }
    if (['PLAYER_ALREADY_REGISTERED', 'PLAYER_OPERATION_PENDING'].includes(error?.code)) {
      step.value = 'CONFIRM'
      errorDetail.value = error.message
      return
    }
    if (isConnectionLost(error)) {
      // The registration may have been created; 重新提交 sends the same request again.
      step.value = 'SUBMIT_ERROR'
      resultDetail.value = ''
    } else if (isTemporaryRequestError(error)) {
      step.value = 'SUBMIT_ERROR'
      resultDetail.value = error?.message || ''
    } else {
      step.value = 'ERROR'
      errorDetail.value = error?.message || '这次登记未能提交，请重新核对资料。'
    }
  }
}

// 重新提交 when the result is unknown: the same request, with the same request_id.
function resendRegistration() {
  if (submittedPayload) sendRegistration(submittedPayload, true)
  else submitRegistration()
}

function applyCommandResult(result) {
  window.clearTimeout(resultTimer)
  resultTimer = null
  const status = result?.status
  if (status === 'PENDING' || status === 'CLAIMED') {
    step.value = 'PENDING'
    resultDetail.value = '正在等待现场终端确认。'
    resultTimer = window.setTimeout(pollResult, RESULT_POLL_INTERVAL)
    return
  }
  if (status === 'APPLIED') {
    if (result.profile_id) rememberProfile(result.profile_id)
    step.value = 'SUCCESS'
    resultDetail.value = result.result_detail || '已通过移动设备加入排队。'
    return
  }
  if (status === 'REJECTED' || status === 'TIMED_OUT' || status === 'UNAVAILABLE') {
    step.value = 'REJECTED'
    resultDetail.value = result.result_detail || '现场终端没有执行这次登记。'
    return
  }
  step.value = 'ERROR'
  errorDetail.value = '这张二维码的状态无法识别，请重新扫描现场终端上正在显示的二维码。'
}

// A reading that gets no answer is made again, a little later each time, while the page says the
// result is being confirmed (website review W-L7).
async function pollResult() {
  try {
    const result = await retryWhileConnectionLost(
      () => requestJson(`${sessionEndpoint.value}/result`),
      { onConnectionLost: () => { confirming.value = true } }
    )
    confirming.value = false
    applyCommandResult(result)
  } catch (error) {
    confirming.value = false
    if (isTemporaryRequestError(error)) {
      step.value = 'RESULT_ERROR'
      resultDetail.value = error?.message || ''
    } else {
      step.value = 'REJECTED'
      resultDetail.value = error?.message || '这张二维码已经失效。'
    }
  }
}

function isTemporaryRequestError(error) {
  return !Number.isInteger(error?.status) || error.status >= 500
}

function retryResult() {
  step.value = 'PENDING'
  resultDetail.value = '正在重新读取现场终端的处理结果。'
  pollResult()
}

// Back to the queue, or to one of its pages (#/mine).
// [replace]: in place of this page, so that 返回 does not open the code again.
function leaveFlow(hash = '', replace = false) {
  const url = new URL(window.location.href)
  url.searchParams.delete('mobile_registration')
  url.searchParams.delete('on_site')
  url.searchParams.delete('machine')
  url.searchParams.delete('venue')
  url.hash = hash
  const target = `${url.pathname}${url.search}${url.hash}`
  if (replace) window.location.replace(target)
  else window.location.assign(target)
}

function preferenceLabel(value) {
  if (value === 'SOLO') return '单人游玩'
  if (value === 'OPEN_TO_JOIN') return '允许他人加入'
  return '每次询问'
}

function genderLabel(value) {
  if (value === 'MALE') return '男'
  if (value === 'FEMALE') return '女'
  return '不愿透露'
}

function recentUsageText(profile) {
  if (!profile.lastUsedAt) return profile.usageCount ? `已使用 ${profile.usageCount} 次` : '尚未使用'
  return `${new Date(profile.lastUsedAt).toLocaleDateString('zh-CN')} 使用过`
}

watch(searchText, (value) => {
  window.clearTimeout(searchTimer)
  if (step.value !== 'SELECT') return
  searchTimer = window.setTimeout(() => loadProfiles(value), 280)
})

// The session's machine fields from the machine chosen here, so that the rest of the page reads
// them as it reads a session opened for a machine.
function applyChosenMachine() {
  if (!session.value) return
  const machine = sessionMachineEntry(chosenMachineId.value)
  if (!machine) {
    session.value = {
      ...session.value,
      machine_id: null,
      machine_name: null,
      machine_configuration: null,
      paired_machine_id: null,
      paired_machine_name: null
    }
    return
  }
  const paired = sessionMachineEntry(machine.paired_machine_id)
  session.value = {
    ...session.value,
    machine_id: machine.id,
    machine_name: machine.name,
    machine_configuration: machine.configuration,
    paired_machine_id: paired ? paired.id : null,
    paired_machine_name: paired ? paired.name : null
  }
}

// The machine the confirm page selects for a code without one: the one the profile joined last,
// else the shortest new wait; never one that cannot be chosen or may end after closing time
// (join-flow-redesign-2026-12, as the terminal). None when no machine can be selected so.
function preselectMachine(profile) {
  const candidates = machineChoices.value.filter((machine) => machine.available && !machine.late)
  const last = profile?.lastJoinedMachineId
    ? candidates.find((machine) => machine.id === profile.lastJoinedMachineId)
    : null
  const shortest = [...candidates].sort((first, second) => (
    (first.minutes ?? Number.MAX_SAFE_INTEGER) - (second.minutes ?? Number.MAX_SAFE_INTEGER)
  ))[0]
  const chosen = last || shortest || null
  chosenMachineId.value = chosen ? chosen.id : null
  machineCaption.value = !chosen
    ? ''
    : last
    ? '已选择上次加入排队的机台'
    : profile && !profile.lastJoinedMachineId
    ? '尚未加入排队，已选择新登记预计等待最短的机台'
    : '已选择新登记预计等待最短的机台'
  closingWarningAcknowledged.value = false
  applyChosenMachine()
}

// A machine chosen on the confirm page: the tick box of a pair starts again, and the preference
// follows a machine for one player, as on the terminal.
function chooseMachine(machine) {
  if (!machine.available || machine.id === chosenMachineId.value) return
  const wasForOnePlayer = singlePlayerMachine.value
  chosenMachineId.value = machine.id
  machineCaption.value = '已改选'
  applyChosenMachine()
  allowsPairedArrangement.value = false
  closingWarningAcknowledged.value = false
  errorDetail.value = ''
  if (singlePlayerMachine.value) {
    selectedPreference.value = 'SOLO'
  } else if (wasForOnePlayer) {
    const preference = confirmationProfile.value?.defaultPreference
    selectedPreference.value = preference === 'ASK_EVERY_TIME' ? null : preference || null
  }
}

function csrfHeaders() {
  const cookie = document.cookie.split('; ').find((part) => part.startsWith('maimai_q_session_csrf='))
  return cookie ? { 'X-CSRF-Token': decodeURIComponent(cookie.slice('maimai_q_session_csrf='.length)) } : {}
}

// Whether the on-site request carries accepts_on_site_confirmed; cleared for an older server.
let onSiteConfirmedAccepted = true
// The scan of 在现场扫码后可以操作 (1.4.1, spec 二.5): this code only confirms being on site, and
// the queue comes back to the page the scan was opened from with the result; never a join or
// 已在排队. A waiting online registration is still checked in, as by any scan.
const onSiteConfirmScan = props.onSiteCode ? takeOnSiteConfirmScan() : null
// Whether the request carries confirm_on_site; cleared for a server before 1.4.1.
let onSiteConfirmOnly = Boolean(onSiteConfirmScan)
// How every server up to 1.4.1 refuses a field of this request it does not know.
const UNKNOWN_FIELD_REFUSAL = '请求包含不支持的字段。'
// The request id of the scan: the same in every sending of one request (a lost answer, the
// server's REGISTRATION_SYNCING, an older server's field refusal), which the server answers with
// what the first sending did, as in the player app; a new one for a new request, after signing
// in or for the check-in retry (review 2026-12-16: a new id each time, and no resending).
let onSiteRequestId = createRequestId()

function leaveConfirmScan(result) {
  rememberOnSiteConfirmed({ result, target: onSiteConfirmScan.target })
  leaveFlow(onSiteConfirmScan.target?.kind === 'mine' ? '#/mine' : '', true)
}

// The terminal's on-site code: the server checks it, then checks in the signed-in player's
// online registration, or opens a session for this page (S7).
async function openOnSiteCode(syncAttempt = 0) {
  step.value = 'LOADING'
  errorDetail.value = ''
  onSiteSyncing.value = syncAttempt > 0
  // Whether to offer 登录并签到 or to say how a kept profile checks in.
  if (syncAttempt === 0) profileKept.value = Boolean((await readKeptProfile(props.request || fetch))?.kept?.profile?.profile_id)
  let payload
  try {
    payload = await retryWhileConnectionLost(() => requestJson(ON_SITE_API_URL, {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json', ...csrfHeaders() },
      body: JSON.stringify({
        request_id: onSiteRequestId,
        code: props.onSiteCode,
        ...(props.onSiteMachine ? { machine_id: props.onSiteMachine } : {}),
        // 玩家操作现场队列 (1.4.0, contract 五.2): a player already queueing is answered
        // ON_SITE_CONFIRMED rather than the old answers.
        ...(onSiteConfirmedAccepted ? { accepts_on_site_confirmed: true } : {}),
        // Only with accepts_on_site_confirmed (1.4.1).
        ...(onSiteConfirmedAccepted && onSiteConfirmOnly ? { confirm_on_site: true } : {})
      })
    }))
  } catch (error) {
    // A server refuses a field it does not know: one before 1.4.1 confirm_on_site, one before
    // 1.4.0 accepts_on_site_confirmed too. Asked again without the newer field each time; only
    // after that answer, as a confirming scan sent again without its field after any other 400
    // could open a new scan session (review 2026-12-16).
    if (
      (onSiteConfirmOnly || onSiteConfirmedAccepted) && error?.status === 400 && !error?.code &&
      error?.message === UNKNOWN_FIELD_REFUSAL
    ) {
      if (onSiteConfirmOnly) onSiteConfirmOnly = false
      else onSiteConfirmedAccepted = false
      await openOnSiteCode(syncAttempt)
      return
    }
    // The player's online registration made a moment ago is not on the server yet (it waited
    // ON_SITE_SYNC_WAIT_SECONDS): asked again a little later, three times at most.
    if (error?.code === 'REGISTRATION_SYNCING' && syncAttempt < ON_SITE_SYNC_RETRIES) {
      onSiteSyncing.value = true
      await new Promise((resolve) => { window.setTimeout(resolve, ON_SITE_SYNC_RETRY_DELAY) })
      await openOnSiteCode(syncAttempt + 1)
      return
    }
    onSiteSyncing.value = false
    // Back with the reason; a join refused by a server before 1.4.1 kept the scan all the same,
    // and the queue then says what may be done.
    if (onSiteConfirmScan) {
      leaveConfirmScan(JOIN_REFUSAL_CODES.has(error?.code) ? null : onSiteConfirmationError(error?.message))
      return
    }
    errorDetail.value = error?.message || '暂时无法读取这张二维码的信息。'
    const keptRegistrations = profileKept.value ? (await readKeptQueue(props.request || fetch)).queue?.registrations : null
    keptCheckInShown.value = !Array.isArray(keptRegistrations) || keptRegistrations.some((item) => item.online_registration_pending_check_in)
    // Nobody signed in and no new registration possible: the code still checks in (server
    // 1.2.0, CHECK_IN_ONLY), so the page offers 登录并签到 under the reason.
    if (error?.code === 'CHECK_IN_ONLY') {
      step.value = 'CHECK_IN_ONLY'
      return
    }
    // A signed-in player whose registration has already checked in, refused a new registration,
    // is told where it is; any other refusal (a check-in still waiting for the terminal, a stale
    // code) keeps the server's reason, which 已在排队 would hide (2026-12-05).
    const account = await readLoggedInProfile()
    signedIn.value = Boolean(account)
    const queued = account && JOIN_REFUSAL_CODES.has(error?.code) ? await readLoggedInRegistration() : null
    if (queued && !queued.online_registration_pending_check_in) {
      alreadyQueuedRegistration.value = queued
      step.value = 'ALREADY_QUEUED'
      return
    }
    step.value = 'ON_SITE_ERROR'
    return
  }
  onSiteSyncing.value = false
  // Confirmed on site: back to the queue, whose banner says so (W5's green banner).
  if (payload.kind === 'ON_SITE_CONFIRMED') {
    if (onSiteConfirmScan) {
      leaveConfirmScan(onSiteConfirmationResult(payload))
      return
    }
    rememberOnSiteConfirmed()
    leaveFlow('')
    return
  }
  const url = new URL(window.location.href)
  url.searchParams.delete('on_site')
  url.searchParams.delete('machine')
  if (payload.kind === 'CHECK_IN') {
    // 登录并签到: the session opened before signing in is not continued by a reload.
    url.searchParams.delete('mobile_registration')
    url.searchParams.delete('venue')
    window.history.replaceState({}, '', `${url.pathname}${url.search}${url.hash}`)
    await followCheckIn(payload.command?.command_id)
    return
  }
  // A server before 1.4.1 opened a join: not taken; the queue says what may be done now.
  if (onSiteConfirmScan) {
    leaveConfirmScan(null)
    return
  }
  // The page goes on as for the terminal's own link, which a reload opens again.
  sessionToken.value = payload.session_token
  url.searchParams.set('mobile_registration', payload.session_token)
  window.history.replaceState({}, '', `${url.pathname}${url.search}${url.hash}`)
  await initialize()
}

async function followCheckIn(commandId) {
  step.value = 'CHECKING_IN'
  const result = await followOnSiteCheckIn(() => (
    requestJson(`${COMMAND_API_BASE}/${encodeURIComponent(commandId)}`, { credentials: 'include' })
  ))
  if (result.kind === 'DONE') {
    step.value = 'CHECKED_IN'
    return
  }
  checkInFailureTitle.value = result.title
  resultDetail.value = result.detail
  step.value = 'CHECK_IN_FAILED'
}

function beginSignIn() {
  signInReturnStep = step.value
  signInForm.error = ''
  signInForm.stage = 'QQ'
  signInForm.password = ''
  signInForm.forgotVisible = false
  step.value = 'SIGN_IN'
}

// 继续: whether the QQ has a player account; with one, the password follows.
async function lookupSignIn() {
  if (signInForm.submitting) return
  if (!/^\d{5,12}$/.test(signInForm.qq)) {
    signInForm.error = signInForm.qq ? 'QQ 号应为 5 至 12 位数字。' : '请输入 QQ 号。'
    return
  }
  signInForm.submitting = true
  signInForm.error = ''
  try {
    const response = await requestJson(`${PLAYER_ACCOUNT_API_URL}/login-lookup`, {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ qq: signInForm.qq })
    })
    if (response.bound === true) {
      signInForm.stage = 'PASSWORD'
    } else {
      signInForm.lookup = ['PROFILE', 'NONE'].includes(response.state) ? response.state : null
      signInForm.stage = 'UNBOUND'
    }
  } catch (error) {
    signInForm.error = error?.message || '暂时无法查询，请稍后重试。'
  } finally {
    signInForm.submitting = false
  }
}

function changeSignInQq() {
  if (signInForm.submitting) return
  signInForm.stage = 'QQ'
  signInForm.password = ''
  signInForm.error = ''
  signInForm.forgotVisible = false
}

// Signs in and opens the code again: the player's waiting online registration is checked in, and
// without one the page goes on as for a signed-in player (the code is accepted for a few minutes).
async function signInAndCheckIn() {
  if (signInForm.submitting || signInForm.stage !== 'PASSWORD') return
  if (!signInForm.password) {
    signInForm.error = '请输入账户密码。'
    return
  }
  signInForm.submitting = true
  signInForm.error = ''
  try {
    await requestJson(`${PLAYER_ACCOUNT_API_URL}/login`, {
      method: 'POST',
      credentials: 'include',
      headers: { 'Content-Type': 'application/json' },
      body: JSON.stringify({ qq: signInForm.qq, password: signInForm.password })
    })
  } catch (error) {
    signInForm.error = error?.message || '暂时无法登录，请稍后重试。'
    return
  } finally {
    signInForm.submitting = false
  }
  signInForm.password = ''
  onSiteRequestId = createRequestId()
  await openOnSiteCode()
}

// ---------------------------------------------------------------- the pages (1.2.0 redraw)
const RESULT_STEPS = ['LOADING', 'SUBMITTING', 'PENDING', 'CHECKING_IN', 'SUCCESS', 'CHECKED_IN', 'CHECK_IN_FAILED',
  'ERROR', 'ON_SITE_ERROR', 'SUBMIT_ERROR', 'RESULT_ERROR', 'REJECTED', 'CHECK_IN_ONLY', 'ALREADY_QUEUED']

const backLabel = computed(() => {
  if (RESULT_STEPS.includes(step.value)) return '返回队列'
  return ['NEW', 'COMPLETE'].includes(step.value) ? '返回选择玩家资料' : '返回'
})

function navigateBack() {
  if (step.value === 'SELECT' || RESULT_STEPS.includes(step.value)) {
    leaveFlow()
  } else if (step.value === 'NEW' || step.value === 'COMPLETE') {
    step.value = 'SELECT'
  } else if (step.value === 'CONFIRM') {
    // The signed-in player's own profile has no choice of profiles to go back to; one chosen by
    // hand (the account's profile is not in this venue's library) goes back to the list.
    if (accountProfileUsed.value && draftMode.value === 'EXISTING') leaveFlow()
    else returnFromConfirmation()
  } else if (step.value === 'SIGN_IN') {
    if (signInForm.stage !== 'QQ') changeSignInQq()
    else step.value = signInReturnStep
  } else {
    leaveFlow()
  }
}

function chooseOtherProfile() {
  rememberedUsed.value = false
  errorDetail.value = ''
  step.value = 'SELECT'
}

const waitingTitle = computed(() => {
  if (step.value === 'LOADING' && onSiteSyncing.value) return '正在等待线上登记同步'
  if (step.value === 'LOADING') return '正在读取玩家资料库'
  if (confirming.value && ['SUBMITTING', 'PENDING'].includes(step.value)) return CONFIRMING_RESULT_TITLE
  return step.value === 'SUBMITTING' ? '正在提交登记' : '正在等待现场终端确认'
})

const waitingDetail = computed(() => {
  if (step.value === 'LOADING' && onSiteSyncing.value) return '刚提交的线上登记正在从现场终端同步，请保持页面打开。'
  if (step.value === 'LOADING') return '请稍候。'
  if (step.value === 'CHECKING_IN') return '请保持页面打开。'
  if (confirming.value) return CONFIRMING_REGISTRATION_DETAIL
  return '请保持页面打开。'
})

const failureTitle = computed(() => ({
  ERROR: '无法继续使用这张二维码',
  ON_SITE_ERROR: '无法继续使用这张二维码',
  SUBMIT_ERROR: '暂时无法确认登记是否已经提交',
  RESULT_ERROR: '暂时无法读取处理结果',
  CHECK_IN_FAILED: checkInFailureTitle.value,
  REJECTED: '这次登记没有执行'
}[step.value] || ''))

const failureNote = computed(() => {
  if (step.value === 'SUBMIT_ERROR') return '重新提交不会创建重复的登记。'
  return step.value === 'REJECTED' && !(resultDetail.value || '').includes('请重新扫描')
    ? '如需继续，请重新扫描现场终端上正在显示的二维码。'
    : ''
})

// The reason no new registration can be made, as the title of 不能新登记时扫码.
const checkInOnlyTitle = computed(() => String(errorDetail.value || '当前不接收新的排队登记').replace(/。$/, ''))

// The machine of a code with one, as a row of the choice.
const currentChoice = computed(() => (
  machineChoices.value.find((machine) => machine.id === (session.value?.machine_id ?? session.value?.machineId)) || null
))

// 上次加入 on the player card: the machine and the day, as the terminal's profile card.
const lastJoinedText = computed(() => {
  const profile = confirmationProfile.value
  if (!profile?.lastJoinedMachineId) return '尚未加入排队'
  const machine = machineChoices.value.find((candidate) => candidate.id === profile.lastJoinedMachineId)
  const name = machine?.name || `机台 ${profile.lastJoinedMachineId}`
  if (!profile.lastJoinedAt) return name
  const at = new Date(profile.lastJoinedAt)
  const now = new Date()
  const days = Math.round((
    new Date(now.getFullYear(), now.getMonth(), now.getDate()) - new Date(at.getFullYear(), at.getMonth(), at.getDate())
  ) / 86400000)
  return `${name}（${days <= 0 ? '今天' : days === 1 ? '昨天' : `${days} 天前`}）`
})

// Why 完成并加入排队 is grey, in the summary line above it.
const confirmBlockedReason = computed(() => {
  if (machineChosenOnPhone.value && !chosenMachineId.value) return '请选择当前可以接收新登记的机台。'
  if (needsCurrentPreference.value && !selectedPreference.value) return '请先选择本次游玩偏好。'
  return ''
})

// Where the signed-in player's registration is, for 已在排队.
const alreadyQueuedStatus = computed(() => {
  const registration = alreadyQueuedRegistration.value
  if (!registration) return null
  const playing = registration.position === 'PLAYING'
  const place = playing
    ? `游玩位置 ${registration.machine_id}`
    : `位置 ${registration.machine_id}${registration.position_index || ''}`
  // The others of the same position, as /api/player-account/queue names them (review 2026-12-16:
  // co_player_display_ids is another answer's field, so nobody was ever named here).
  const partners = Array.isArray(registration.partner_display_ids) ? registration.partner_display_ids : []
  const together = partners.length
    ? `${playing ? '正在与' : '将与'}${partners.map((name) => `“${name}”`).join('、')}共同游玩`
    : ''
  const minutes = registration.estimated_wait_minutes
  const title = registration.online_registration_pending_check_in
    ? '线上登记仍待现场签到'
    : playing
      ? '现在轮到你游玩'
      : Number.isFinite(minutes) ? (minutes <= 0 ? '很快可以游玩' : `${formatWaitAmount(minutes)}后游玩`) : '正在排队'
  return {
    title,
    line: registration.machine_name ? `${formatMiddleDots(registration.machine_name)} 的${place}` : place,
    together: formatMiddleDots(together)
  }
})

onMounted(() => (props.onSiteCode ? openOnSiteCode() : initialize()))
onBeforeUnmount(() => {
  window.clearTimeout(searchTimer)
  window.clearTimeout(resultTimer)
})
</script>

<template>
  <!-- 加入排队 by a scan of the terminal's codes and 现场签到 (1.2.0 redraw,
    docs/mockups/web-join-2026-12.html): full pages with ← 返回, the profile first and the machine
    on the confirm page, as the online join and the terminal. -->
  <div class="q-app q-white">
    <div class="q-shell">
      <div class="q-nav">
        <button v-if="!ended" class="q-back" type="button" @click="navigateBack">
          <ArrowLeft :size="18" aria-hidden="true" />{{ backLabel }}
        </button>
      </div>
      <div class="q-page">
        <!-- Heading -->
        <template v-if="checkingIn">
          <h1 class="q-page-title"><span class="q-title-icon"><OperationIcon name="check-in" :size="22" /></span>现场签到</h1>
        </template>
        <template v-else-if="['SELECT', 'CONFIRM', 'CHECK_IN_ONLY'].includes(step)">
          <h1 class="q-page-title"><span class="q-title-icon"><OperationIcon name="join-queue" :size="22" /></span>加入排队</h1>
        </template>

        <!-- Waiting -->
        <OutcomePage v-if="['LOADING', 'SUBMITTING', 'PENDING', 'CHECKING_IN'].includes(step)" mark="WAITING" :title="waitingTitle" :text="waitingDetail" />

        <!-- 选择玩家资料 -->
        <template v-else-if="step === 'SELECT'">
          <div class="q-search">
            <input v-model="searchText" class="q-input" type="search" maxlength="32" autocomplete="off"
              placeholder="搜索昵称、QQ 号或玩家编号" aria-label="搜索玩家资料" />
            <button v-if="searchText" class="q-clear" type="button" aria-label="清除搜索" @click="searchText = ''">
              <X :size="16" aria-hidden="true" />
            </button>
          </div>
          <p class="q-hint">输入昵称，或完整的 QQ 号、玩家编号，搜索你的玩家资料。</p>
          <p v-if="errorDetail" class="q-hint is-red" role="alert"><DotText :text="errorDetail" /></p>
          <div v-if="displayedProfiles.length" class="q-list scan-results">
            <button v-for="profile in displayedProfiles" :key="profile.profileId" type="button" class="q-li" @click="selectProfile(profile)">
              <span class="q-avatar" :style="{ width: '40px', height: '40px', fontSize: '16px', background: avatarColor(profile.profileId) }">{{ firstCharacter(profile.nickname) }}</span>
              <span class="q-li-main">
                <b>{{ profile.nickname }}<GenderMark :gender="profile.gender" /></b>
                <span v-if="!profile.setupComplete" class="is-warn">需要补全玩家资料</span>
                <span v-else><DotText :text="[preferenceLabel(profile.defaultPreference), profile.publicPlayerId ? `玩家编号 ${profile.publicPlayerId}` : ''].filter(Boolean).join('·')" /></span>
              </span>
              <ChevronRight class="q-chev" :size="16" aria-hidden="true" />
            </button>
          </div>
          <div v-else-if="!(searchOnly && !searchText.trim())" class="q-card q-center">
            <h4>{{ searching ? '正在搜索' : '没有找到玩家资料' }}</h4>
            <p>{{ searching ? '请稍候。' : '可以更换关键词，或创建一份玩家资料。' }}</p>
          </div>
          <p class="q-group-label">其他方式</p>
          <div class="q-list">
            <button type="button" class="q-li" @click="beginNewProfile">
              <span class="q-li-main"><b>创建玩家资料</b><span>还没有玩家资料时，在这里创建。</span></span>
              <ChevronRight class="q-chev" :size="16" aria-hidden="true" />
            </button>
            <button v-if="onSiteCode && !signedIn && !profileKept" type="button" class="q-li" @click="beginSignIn">
              <span class="q-li-main"><b><OperationIcon name="check-in" :size="18" />登录并签到</b><span>已有线上登记的玩家，登录玩家账户后即可完成签到。</span></span>
              <ChevronRight class="q-chev" :size="16" aria-hidden="true" />
            </button>
          </div>
        </template>

        <!-- 创建玩家资料 -->
        <form v-else-if="step === 'NEW'" @submit.prevent="continueNewProfile">
          <h1 class="q-page-title">创建玩家资料</h1>
          <label class="q-label" for="scan-new-nickname">昵称</label>
          <input id="scan-new-nickname" v-model="newProfileDraft.nickname" class="q-input" maxlength="18" autocomplete="off" placeholder="输入现场容易辨认的昵称" />
          <ProfileChoices v-model="newProfileDraft.gender" kind="gender" />
          <label class="q-label" for="scan-new-qq">QQ 号</label>
          <input id="scan-new-qq" v-model="newProfileDraft.qq_number" class="q-input" inputmode="numeric" maxlength="12" autocomplete="off" placeholder="输入 QQ 号"
            @input="newProfileDraft.qq_number = newProfileDraft.qq_number.replace(/\D/g, '').slice(0, 12)" />
          <p class="q-hint">QQ 号会显示在登记详情中，供现场联系。</p>
          <ProfileChoices v-model="newProfileDraft.default_preference" kind="preference" />
          <MobileProfileSettings :settings="newProfileDraft" @change="updateDraft(newProfileDraft, $event)" />
          <p v-if="errorDetail" class="q-hint is-red" role="alert"><DotText :text="errorDetail" /></p>
          <div class="q-fixed"><div>
            <p v-if="newProfileProblem" class="q-sum is-warn">{{ newProfileProblem }}</p>
            <button class="q-primary" :class="{ 'is-off': !newProfileValid }" type="submit">继续核对</button>
          </div></div>
        </form>

        <!-- 补全资料 -->
        <form v-else-if="step === 'COMPLETE'" @submit.prevent="continueProfileCompletion">
          <h1 class="q-page-title">补全资料</h1>
          <p class="q-intro">确认 QQ 显示范围和排队通知设置后，才能继续使用“{{ selectedProfile.nickname }}”这份资料。</p>
          <template v-if="!selectedProfile.qqPresent">
            <label class="q-label" for="scan-complete-qq">QQ 号</label>
            <input id="scan-complete-qq" v-model="completionDraft.qq_number" class="q-input" inputmode="numeric" maxlength="12" autocomplete="off" placeholder="输入 QQ 号"
              @input="completionDraft.qq_number = completionDraft.qq_number.replace(/\D/g, '').slice(0, 12)" />
          </template>
          <MobileProfileSettings :settings="completionDraft" @change="updateDraft(completionDraft, $event)" />
          <p v-if="errorDetail" class="q-hint is-red" role="alert"><DotText :text="errorDetail" /></p>
          <div class="q-fixed"><div>
            <p v-if="!completionValid" class="q-sum is-warn">{{ qqNumberProblem(completionDraft.qq_number) }}</p>
            <button class="q-primary" :class="{ 'is-off': !completionValid }" type="submit">继续核对</button>
          </div></div>
        </form>

        <!-- 确认 -->
        <template v-else-if="step === 'CONFIRM'">
          <div class="q-card scan-player">
            <div class="scan-player-top">
              <span class="q-avatar" :style="{ width: '44px', height: '44px', fontSize: '18px', background: avatarColor(confirmationProfile.profileId || confirmationProfile.nickname) }">{{ firstCharacter(confirmationProfile.nickname) }}</span>
              <span class="q-li-main">
                <b>{{ confirmationProfile.nickname }}<GenderMark :gender="confirmationProfile.gender" /></b>
                <span v-if="confirmationProfile.publicPlayerId">玩家编号 {{ confirmationProfile.publicPlayerId }}</span>
              </span>
            </div>
            <div class="q-rows">
              <div v-if="draftMode === 'NEW'" class="q-r"><span>QQ 号</span><b>{{ confirmationProfile.qqNumber }}</b></div>
              <div class="q-r"><span>默认游玩偏好</span><b>{{ preferenceLabel(confirmationProfile.defaultPreference) }}</b></div>
              <div v-if="draftMode !== 'NEW'" class="q-r"><span>上次加入排队</span><b><DotText :text="lastJoinedText" /></b></div>
            </div>
          </div>
          <p v-if="rememberedUsed && !signedIn" class="scan-alt-links">
            <button class="q-link" type="button" @click="chooseOtherProfile">选择其他玩家资料</button>
            <button v-if="onSiteCode && !profileKept" class="q-link" type="button" @click="beginSignIn"><OperationIcon name="check-in" :size="16" />登录并签到</button>
          </p>

          <p class="q-label">机台<span class="q-label-note">{{ machineChosenOnPhone ? machineCaption : '已选择二维码所属的机台' }}</span></p>
          <div class="q-list" :role="machineChosenOnPhone ? 'radiogroup' : undefined" aria-label="机台">
            <template v-if="machineChosenOnPhone">
              <button v-for="machine in machineChoices" :key="machine.id" type="button" class="q-li q-choice" role="radio"
                :class="{ 'is-on': machine.id === chosenMachineId, 'is-off': !machine.available }"
                :aria-checked="machine.id === chosenMachineId ? 'true' : 'false'" @click="machine.available ? chooseMachine(machine) : (errorDetail = machine.description)">
                <span class="q-radio" :class="{ 'is-on': machine.id === chosenMachineId }"></span>
                <span class="q-li-main"><b><span><DotText :text="machine.name" /></span></b><span :class="{ 'is-warn': machine.late }"><DotText :text="machine.description" /></span></span>
                <span v-if="machine.wait" class="q-li-right"><span>{{ NEW_REGISTRATION_WAIT_LABEL }}</span><b :class="{ 'is-soon': machine.wait === '很快可以游玩' }">{{ machine.wait }}</b></span>
              </button>
            </template>
            <div v-else class="q-li">
              <span class="q-li-main"><b><span><DotText :text="sessionMachineName" /></span></b><span v-if="currentChoice"><DotText :text="currentChoice.description" /></span></span>
              <span v-if="currentChoice?.wait" class="q-li-right"><span>{{ NEW_REGISTRATION_WAIT_LABEL }}</span><b :class="{ 'is-soon': currentChoice.wait === '很快可以游玩' }">{{ currentChoice.wait }}</b></span>
            </div>
          </div>
          <PairedQueueTickBox v-if="showsPairedTickBox" v-model="allowsPairedArrangement"
            :paired-machine-name="pairedMachineName"
            :explanation-shown="draftMode !== 'NEW' && selectedProfile?.pairedQueueExplanationShown === true"
            :explanation-key="draftMode === 'NEW' ? 'new-profile' : (selectedProfile?.profileId || '')" />

          <p class="q-label">本次游玩偏好<span v-if="needsCurrentPreference" class="q-label-note">这份资料设为每次询问</span></p>
          <div v-if="singlePlayerMachine" class="q-note">
            <p>单人游玩</p>
            <p><DotText :text="sessionMachineName" /> 仅能容纳一人游玩。玩家资料中的默认游玩偏好不会改变。</p>
          </div>
          <template v-else-if="needsCurrentPreference">
            <PreferenceOptions v-model="selectedPreference" v-model:passing="allowsPassing" :passing-available="passingAvailable" recommended
              :passing-explanation-shown="draftMode !== 'NEW' && selectedProfile?.passingExplanationShown === true"
              :passing-explanation-key="draftMode === 'NEW' ? 'new-profile' : (selectedProfile?.profileId || '')" />
            <div v-if="rememberOffered" class="scan-remember">
              <button type="button" class="q-tick" role="checkbox" :aria-checked="rememberPreference ? 'true' : 'false'" @click="rememberPreference = !rememberPreference">
                <span class="q-box" :class="{ 'is-on': rememberPreference }"><TickMark v-if="rememberPreference" :size="15" :stroke-width="3" aria-hidden="true" /></span>
                <span class="q-tick-text"><b>{{ REMEMBER_PREFERENCE_LABEL }}</b></span>
              </button>
            </div>
          </template>
          <template v-else>
            <div class="q-note">
              <p>{{ preferenceLabel(effectivePreference) }}</p>
              <p v-if="profileKept && draftMode !== 'NEW' && selectedProfile?.profileId === keptProfileId">{{ KEPT_PREFERENCE_NOTE }}</p>
              <p v-else>这是玩家资料中的默认游玩偏好；加入排队以后，可以在“我的排队”中更改游玩偏好。</p>
            </div>
            <SoloPassTickBox v-if="passingForSoloDefault" v-model="allowsPassing" class="is-plain"
              :explanation-shown="draftMode !== 'NEW' && selectedProfile?.passingExplanationShown === true"
              :explanation-key="draftMode === 'NEW' ? 'new-profile' : (selectedProfile?.profileId || '')" />
          </template>
          <div class="q-fixed"><div>
            <p v-if="errorDetail || confirmBlockedReason" class="q-sum is-warn" role="alert">{{ errorDetail || confirmBlockedReason }}</p>
            <p v-else class="q-sum">“{{ confirmationProfile.nickname }}”将加入 <b><DotText :text="sessionMachineName" /></b>，新登记预计等待 <b>{{ newRegistrationWaitSummary || '暂时无法估算' }}</b>。</p>
            <button class="q-primary" :class="{ 'is-off': confirmBlockedReason }" type="button"
              @click="confirmBlockedReason ? (errorDetail = confirmBlockedReason) : submitRegistration()"><OperationIcon name="join-queue" :size="18" />完成并加入排队</button>
          </div></div>
        </template>

        <!-- 不能新登记时扫码（未登录） -->
        <template v-else-if="step === 'CHECK_IN_ONLY'">
          <div class="q-status t-warn">
            <b class="q-status-title">{{ checkInOnlyTitle }}</b>
            <span>已经在排队的登记不受影响。</span>
          </div>
          <div v-if="profileKept && keptCheckInShown" class="q-card">
            <h4>已有线上登记</h4>
            <p>{{ KEPT_PROFILE_CHECK_IN }}</p>
          </div>
          <div v-else-if="!profileKept" class="q-card">
            <h4>线上登记签到</h4>
            <p>已有线上登记的玩家，登录玩家账户后即可完成签到。</p>
            <button class="q-primary" type="button" @click="beginSignIn"><OperationIcon name="check-in" :size="18" />登录并签到</button>
            <p class="q-hint" style="margin-top: 10px">还没有玩家账户时，请在现场终端点按你的登记。</p>
          </div>
        </template>

        <!-- 已登录、已在排队时扫码 -->
        <template v-else-if="step === 'ALREADY_QUEUED'">
          <OutcomePage title="已在排队" text="你已经有一份有效登记，不能重复加入。">
            <div v-if="alreadyQueuedStatus" class="q-status t-blue">
              <b><DotText :text="alreadyQueuedStatus.title" /></b>
              <span><DotText :text="alreadyQueuedStatus.line" /></span>
              <span v-if="alreadyQueuedStatus.together">{{ alreadyQueuedStatus.together }}</span>
            </div>
            <p v-if="profileKept && alreadyQueuedRegistration?.online_registration_pending_check_in" class="q-outcome-note">{{ KEPT_PROFILE_CHECK_IN }}</p>
            <template #actions><button class="q-primary" type="button" @click="leaveFlow('#/mine')">查看我的排队</button></template>
          </OutcomePage>
        </template>

        <!-- 登录并签到 -->
        <template v-else-if="step === 'SIGN_IN'">
          <p class="q-intro">登录后，为待签到的线上登记完成签到。</p>
          <form v-if="signInForm.stage === 'QQ'" @submit.prevent="lookupSignIn">
            <label class="q-label" for="scan-sign-in-qq">QQ 号</label>
            <input id="scan-sign-in-qq" v-model="signInForm.qq" class="q-input" type="text" inputmode="numeric" maxlength="12" autocomplete="username"
              placeholder="输入 QQ 号" @input="signInForm.qq = signInForm.qq.replace(/\D/g, '').slice(0, 12); signInForm.error = ''" />
            <p v-if="signInForm.error" class="q-hint is-red" role="alert">{{ signInForm.error }}</p>
            <div class="q-fixed"><div>
              <button class="q-primary" type="submit" :disabled="signInForm.submitting">{{ signInForm.submitting ? '正在查询' : '继续' }}</button>
            </div></div>
          </form>
          <form v-else-if="signInForm.stage === 'PASSWORD'" @submit.prevent="signInAndCheckIn">
            <p class="q-label">QQ 号</p>
            <div class="q-qq-row"><b>{{ signInForm.qq }}</b><button class="q-text-btn" type="button" :disabled="signInForm.submitting" @click="changeSignInQq">更换 QQ 号</button></div>
            <label class="q-label" for="scan-sign-in-password">账户密码</label>
            <input id="scan-sign-in-password" v-model="signInForm.password" class="q-input" type="password" maxlength="128" autocomplete="current-password"
              placeholder="输入账户密码" autofocus />
            <p class="q-hint"><button class="q-link" type="button" @click="signInForm.forgotVisible = !signInForm.forgotVisible">忘记密码？</button></p>
            <p v-if="signInForm.forgotVisible" class="q-hint">忘记密码时，请联系管理员核验身份并重置密码。</p>
            <p v-if="signInForm.error" class="q-hint is-red" role="alert">{{ signInForm.error }}</p>
            <div class="q-fixed"><div>
              <button class="q-primary" type="submit" :disabled="signInForm.submitting">
                <OperationIcon name="check-in" :size="18" />{{ signInForm.submitting ? '正在登录' : '登录并签到' }}
              </button>
            </div></div>
          </form>
          <template v-else>
            <div class="q-status t-warn">
              <template v-if="signInForm.lookup === 'PROFILE'">
                <b class="q-status-title">这个 QQ 仅绑定了本地玩家资料</b>
                <span><MoreIconText text="请在现场终端依次点按右上角的 ⋮ 和“玩家资料库”，打开这份资料后点按“绑定玩家账户”并扫码设置密码。完成后，再使用 QQ 号和密码登录。" /></span>
              </template>
              <template v-else-if="signInForm.lookup === 'NONE'">
                <b class="q-status-title">这个 QQ 尚未绑定玩家资料</b>
                <span>请在现场终端创建玩家资料时，用手机扫描二维码创建玩家账户。完成后，再使用 QQ 号和密码登录。</span>
              </template>
              <template v-else>
                <b class="q-status-title">这个 QQ 尚未绑定玩家账户</b>
                <span><MoreIconText text="请先在现场终端依次点按右上角的 ⋮ 和“玩家资料库”，打开对应的玩家资料后点按“绑定玩家账户”并扫码设置密码。完成绑定后，再使用 QQ 号和密码登录。" /></span>
              </template>
            </div>
            <div class="q-button-stack"><button class="q-secondary" type="button" @click="changeSignInQq">更换 QQ 号</button></div>
          </template>
        </template>

        <!-- Results -->
        <OutcomePage v-else-if="step === 'SUCCESS'" mark="DONE" title="已加入排队" :text="resultDetail" note="这份登记在现场扫码创建，无需签到。">
          <template #actions><button class="q-primary" type="button" @click="leaveFlow()">查看排队状态</button></template>
        </OutcomePage>
        <OutcomePage v-else-if="step === 'CHECKED_IN'" mark="DONE" title="现场签到已完成">
          <template #actions><button class="q-primary" type="button" @click="leaveFlow('#/mine')">查看我的排队</button></template>
        </OutcomePage>
        <OutcomePage v-else :mark="step === 'REJECTED' ? 'FAILED' : 'WARNING'" :title="failureTitle"
          :text="['ERROR', 'ON_SITE_ERROR'].includes(step) ? errorDetail : resultDetail" :note="failureNote">
          <div v-if="['REJECTED', 'ON_SITE_ERROR'].includes(step) && onSiteCode && !signedIn && (!profileKept || keptCheckInShown)" class="q-card">
            <h4>{{ profileKept ? '已有线上登记' : '线上登记签到' }}</h4>
            <p v-if="profileKept">{{ KEPT_PROFILE_CHECK_IN }}</p>
            <template v-else>
              <p>已有线上登记的玩家，登录玩家账户后即可完成签到。</p>
              <button class="q-secondary" type="button" @click="beginSignIn"><OperationIcon name="check-in" :size="18" />登录并签到</button>
            </template>
          </div>
          <template #actions>
            <button v-if="step === 'ERROR'" class="q-primary" type="button" @click="initialize">重试</button>
            <button v-if="step === 'SUBMIT_ERROR'" class="q-primary" type="button" @click="resendRegistration">重新提交</button>
            <button v-if="step === 'RESULT_ERROR'" class="q-primary" type="button" @click="retryResult">重新读取处理结果</button>
            <button :class="['ERROR', 'SUBMIT_ERROR', 'RESULT_ERROR'].includes(step) ? 'q-secondary' : 'q-primary'" type="button" @click="leaveFlow()">返回队列</button>
          </template>
        </OutcomePage>
      </div>
    </div>

    <div v-if="closingWarningVisible" class="q-dim" @click.self="closingWarningVisible = false">
      <section class="q-dialog" role="alertdialog" aria-modal="true" :aria-label="CLOSING_WARNING_TITLE">
        <h2 class="q-dialog-title">{{ CLOSING_WARNING_TITLE }}</h2>
        <p>{{ closingWarningSentence }}</p>
        <div class="q-confirm-row">
          <button class="q-secondary" type="button" @click="closingWarningVisible = false">取消</button>
          <button class="q-primary" type="button" @click="confirmClosingWarning"><OperationIcon name="join-queue" :size="18" />{{ CLOSING_WARNING_CONFIRM }}</button>
        </div>
      </section>
    </div>
  </div>
</template>

<style scoped>
.scan-player { padding-bottom: 4px; }
.scan-player-top { display: flex; align-items: center; gap: 12px; padding-bottom: 8px; }
.scan-player-top .q-li-main > b { display: flex; align-items: baseline; gap: 4px; font-size: var(--fs-section); font-weight: 600; }
.scan-player-top .q-li-main > span { display: block; margin-top: 1px; font-size: var(--fs-caption); color: var(--q-muted); }
.scan-player .q-rows .q-r:last-child { border-bottom: 0; }
.scan-alt-links { display: flex; justify-content: space-between; gap: 12px; margin: 8px 2px 0; }
.scan-alt-links .q-link { display: inline-flex; align-items: center; gap: 4px; }
.scan-results { margin-top: 12px; }
.scan-results .q-li-main > b { align-items: baseline; }
.q-li-main > b :deep(svg), .q-li-main > b svg { flex: none; }
/* A tick without a frame under the list, as the terminal's; the box under the radio dots. */
.scan-remember { padding: 4px 16px 0; }
.scan-remember .q-tick { gap: 10px; }
</style>
