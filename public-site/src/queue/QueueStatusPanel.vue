<script setup>
import {
  ArrowLeft,
  ChevronRight,
  X
} from '@lucide/vue'
import { computed, nextTick, onBeforeUnmount, onMounted, ref, watch } from 'vue'
import MobileRegistrationFlow from './MobileRegistrationFlow.vue'
import MoreIconText from './MoreIconText.vue'
import MobileProfileCreationFlow from './MobileProfileCreationFlow.vue'
import PlayerAccountDialog from './PlayerAccountDialog.vue'
import FriendPairFlow from './FriendPairFlow.vue'
import OperationCircleRow from './OperationCircleRow.vue'
import OperationIcon from './OperationIcon.vue'
import GenderMark from './GenderMark.vue'
import OutcomePage from './OutcomePage.vue'
import DotText from './DotText.vue'
import MenuLogBox from './MenuLogBox.vue'
import { logEntryIconName, menuLogRows } from './menuLogRows.js'
import OperationResultList from './OperationResultList.vue'
import PairedQueueTickBox from './PairedQueueTickBox.vue'
import PreferenceOptions from './PreferenceOptions.vue'
import RegistrationMenuTop from './RegistrationMenuTop.vue'
import RegistrationRenameForm from './RegistrationRenameForm.vue'
import SoloPassTickBox from './SoloPassTickBox.vue'
import QueueMachineCard from './QueueMachineCard.vue'
import QueueLogPage from './QueueLogPage.vue'
import QueueLogList from './QueueLogList.vue'
import QueueLogEntryDialog from './QueueLogEntryDialog.vue'
import QueueVenuePage from './QueueVenuePage.vue'
import PlayerVenuePicker from './PlayerVenuePicker.vue'
import QueueInstallPage from './QueueInstallPage.vue'
import QueuePullRefresh from './QueuePullRefresh.vue'
import QueueScanPage from './QueueScanPage.vue'
import PlayerQueuePositionActions from './PlayerQueuePositionActions.vue'
import PlayerQueueActionDialog from './PlayerQueueActionDialog.vue'
import OperationConfirmationPage from './OperationConfirmationPage.vue'
import {
  CHANGES_TITLE,
  NO_SHOW_CLEARS_NOTE,
  leaveDialog,
  postponeDialog,
  releasePairDialog,
  transferRows
} from './operationDialogs.js'
import {
  CONFIRMING_OPERATION_NOTICE,
  ENTER_PLAYING_POSITION,
  MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND,
  ON_SITE_CONFIRMATION_TEXT,
  ON_SITE_CONFIRMATION_TITLE,
  QUEUE_CHANGED_TEXT,
  SUBMITTED_NOTICE,
  accessGate,
  collectRegistrationExtras,
  enterPlayingButton,
  machineRoundButton,
  nextWaitingGroup,
  onSiteConfirmationOutcome,
  ownActions,
  ownWaitingPositions,
  playerQueueActionBody,
  playerQueueActionOutcome,
  playerQueueActionRun,
  positionActions,
  readPlayerQueueAccess,
  registrationActions,
  noShowRegistrationsOf,
  sendPlayerQueueAction,
  successTitle,
  takeOnSiteConfirmed
} from './playerQueueActions.js'
import { leavePage, openPage, pageRoute, replacePage, returnToHome } from './pageRoute.js'
import { applySiteUpdate, installOffered, isStandalone, siteUpdateWaiting } from './pwa.js'
import PushSwitch from './PushSwitch.vue'
import KeptBindingGuide from './KeptBindingGuide.vue'
import {
  BIND_ACCOUNT, KEPT_CARD_FOOT, KEPT_PREFERENCE_NOTE, keptEndedCard, PROFILE_MEMORY_API_URL,
  PROFILE_MEMORY_CSRF_COOKIE, readKeptProfile, readKeptQueue
} from './keptProfile.js'
import './ui.css'
import {
  PAIRED_QUEUE_LEAD_MINUTES,
  PAIRED_QUEUE_PREVIEW_DESTINATION_LABEL,
  PAIRED_QUEUE_PREVIEW_HOME_LABEL,
  PAIRED_QUEUE_PREVIEW_MOVE_SECTION,
  PAIRED_QUEUE_PREVIEW_OPEN_REGISTRATION,
  PAIRED_QUEUE_PREVIEW_PAUSED_TILE_STATE,
  PAIRED_QUEUE_UNCERTAIN_ESTIMATE_NOTE,
  pairedQueueClockTime,
  pairedQueuePreviewFootnote,
  pairedQueuePreviewIntro,
  pairedQueuePreviewMoveSentence,
  pairedQueuePreviewPartnerLine,
  pairedQueuePreviewProgress,
  pairedQueuePreviewStartLabel,
  pairedQueuePreviewWaits,
  pairedQueueUncertainEstimateText,
  pairedQueueAnnouncementSentence,
  pairedQueueEntryNotice,
  pairedQueueStatusParts,
  pairedQueueTransferNotice
} from './pairedQueueCopy.js'
import {
  CLOSING_WARNING_CONFIRM,
  CLOSING_WARNING_TITLE,
  NEW_REGISTRATION_WAIT_LABEL,
  closingWarningText,
  machineQueueSummary,
  newRegistrationWaitText,
  newRegistrationWaitTextWithPaired,
  formatWaitAmount,
  noArrangementWaitNote,
  onlineMissingWaitNote,
  waitExtendsPastClosing
} from './waitEstimateCopy.js'
import {
  soloPassStatesByRegistrationId,
  soloPassStatusParts,
  soloPassTileText,
  terminalSupportsFixedPairPassing,
  terminalSupportsQueueOperation
} from './soloPassCopy.js'
import { compactMiddleDots, formatMiddleDots, normalizeMachineConfiguration } from './machineConfiguration.js'
import {
  FRIEND_PAIR_SECTION_LABEL,
  POSTPONEMENT_CANCEL_OPERATIONS,
  OTHER_PREFERENCE_NOTE,
  PREFERENCE_OPTIONS,
  PREFERENCE_RECOMMENDED_BADGE,
  QUEUE_ACTION_MODE_BY_OPERATION,
  SKIP_ONE_TURN_EXPLANATION,
  skipOneTurnLimitNotice,
  STOPPED_MACHINE_ACTION_NOTICE,
  TRANSFER_CHOOSER_TITLE,
  TRANSFER_FIXED_PAIR_NOTE,
  fixedPairPassingChanged,
  friendPairCandidateRows,
  friendPairEntry,
  friendPairOffered,
  initialPassingChoices,
  initialPreferenceChoice,
  leaveConfirmation,
  onlineCheckInExistingText,
  onlineCheckInExpiryText,
  onlineCheckInLimitParts,
  onlineCheckInNoticeTitle,
  onlineCheckInTurnNotice,
  ONLINE_CHECK_IN_BEFORE_1_1_0,
  onlineCheckInForOtherText,
  onlineCheckInHow,
  onlineCheckInHowForOther,
  postponeChoiceCards,
  postponeChooserHeading,
  postponeConfirmation,
  preferenceChangeCommands,
  preferenceChangeReleasesFixedPair,
  preferenceChooserText,
  queueActionUnavailableReason,
  registrationRenameOffered,
  releaseFixedPairConfirmation,
  transferChooserRows,
  transferConfirmation,
  transferEntryLabel,
  transferEntryUnavailableReason,
  transferTargetUnavailableReason
} from './queueActionAvailability.js'
import {
  QUEUE_COMMAND_SUBMITTED_NOTICE,
  queueCommandOutcome,
  queueCommandRun,
  queueCommandRunNotice,
  runQueueCommands
} from './queueCommandChain.js'
import {
  CONFIRMING_REGISTRATION_DETAIL,
  CONFIRMING_RESULT_TITLE,
  fetchWithTimeout,
  isConnectionLost,
  retryDelay,
  retryWhileConnectionLost,
  waitForConnection
} from './commandDelivery.js'

import {
  DEFAULT_MACHINE_GROUP_ID,
  SUPPORTED_MACHINE_IDS,
  absenceLabel,
  createEmptyMachine,
  defaultMachineDefinitions,
  defaultMachineStableId,
  eventOutcomeTitle,
  hasRestartedOnlineCheckInWindow,
  machineGameTypeLabel,
  machineServerLabel,
  machineSummary,
  logEntryTimeText,
  registrationLogTitle,
  normalizeInternalId,
  normalizeLogEvent,
  LOG_SOURCE_FILTER_DEFINITIONS,
  logGroupDefinitions,
  logSourceMatches,
  normalizePairedMachineId,
  normalizeQqNumber,
  normalizeSnapshotFields,
  normalizeSnapshotMachines,
  operationSourceLabel,
  operationSourceRowLabel,
  pairedPreviewTileState,
  parseDate,
  positionLabel,
  preferenceLabel,
  preferencePillLabel,
  queueAccountSelfResolution,
  queueAvailability,
  queueClosingGrace,
  queueClosingSoon,
  queueFixedPartnerName,
  queueLogMachineLabel,
  queueMachineCountSummary,
  queueMachineGroupName,
  queueOnlineRegistrationAvailable,
  queueOnlineRegistrationSummary,
  queueOutsideBusinessHours,
  queuePagePlacesOf,
  queuePageRegistrationsOf,
  queuePairedPreviewPosition,
  queuePlayingLabel,
  queuePlayingOvertime,
  queuePlayingStatus,
  queuePositionEstimateText,
  queuePositionEstimateUnavailableText,
  queuePositionEstimateUncertain,
  queueRegistrationLabel,
  queueRegistrationLocations,
  queueRegistrationNamesById,
  queueRegistrationPassingText,
  queueSelfPartnerText,
  queueSelfStatusDetail,
  queueSelfStatusTitle,
  queueSelfTone,
  queueSnapshotAgeMillis,
  queueSnapshotStale,
  staleNoticeText,
  queueTerminalOnline,
  queueTerminalStatusLabel,
  queueTotalRegistrationCount,
  queueVenueHeading,
  queueWaitingPositionCounts,
  registrationIsAnnounced,
  registrationPartnerText,
  registrationTone,
  registrationWaitEstimate,
  stopReasonLabel,
  toNonNegativeInteger,
  uncertainEstimateNote,
  nestLogEvents,
  logClockText
} from './queueSnapshot.js'
import { concernsRegistration, refreshLogPages } from './queueLogPages.js'
import { fetchApiResponse } from './fetchApiResponse.js'
import { parseTerminalLink } from './qrScan.js'
import { playerVenueFetch, readPlayerDirectory, resolvePlayerVenue } from './playerVenues.js'
import {
  TEST_BEGUN_JOIN_TEXT,
  TEST_BEGUN_TITLE,
  TEST_ENDED_JOIN_TEXT,
  TEST_ENDED_TITLE,
  TEST_NOTICE_LINE,
  TEST_NOTICE_TEXT,
  TEST_NOTICE_TITLE
} from './testNotice.js'
// The confirmations reached from the cards under 延后游玩; their 返回 goes back to the cards.
const POSTPONE_CONFIRMATION_MODES = ['defer', 'skip_one_turn', 'temporary_leave']

// What each play preference means, in the words of 更改游玩偏好; the join step says the same.
const PREFERENCE_DESCRIPTIONS = Object.fromEntries(
  PREFERENCE_OPTIONS.map((option) => [option.value, option.description])
)

const QUEUE_API_URL = import.meta.env.VITE_QUEUE_STATUS_API_URL ||
  (typeof window !== 'undefined' ? `${window.location.origin}/api/queue-status` : '/api/queue-status')
const PLAYER_ACCOUNT_API_URL = import.meta.env.VITE_PLAYER_ACCOUNT_API_URL ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'player-account')
const QUEUE_LOG_API_URL = import.meta.env.VITE_QUEUE_LOG_API_URL ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'queue-logs')
const QUEUE_VERSIONS_API_URL = import.meta.env.VITE_QUEUE_VERSIONS_API_URL ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'queue-versions')
// The version list every client reads (docs/plans/version-api-plan.md); the older address
// above is used only when a venue server does not have it yet.
const VERSIONS_API_URL = import.meta.env.VITE_VERSIONS_API_URL ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'versions')
// The version of this page, set at build time (vite.config.js). A copy of these files built
// elsewhere may not set it; the page then does not compare itself.
// eslint-disable-next-line no-undef
const PAGE_VERSION = typeof __QUEUE_SITE_VERSION__ === 'string' ? __QUEUE_SITE_VERSION__ : null
const QUEUE_ONLINE_PROFILE_API_URL = import.meta.env.VITE_QUEUE_ONLINE_PROFILE_API_URL ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'queue-online/profile')
const QUEUE_ONLINE_JOIN_API_URL = import.meta.env.VITE_QUEUE_ONLINE_JOIN_API_URL ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'queue-online/join')
const QUEUE_ONLINE_COMMAND_API_BASE = import.meta.env.VITE_QUEUE_ONLINE_COMMAND_API_BASE ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'queue-online/commands')
const OPERATION_FEEDBACK_TTL_MS = 10_000
const REFRESH_INTERVAL = 10000
const ONLINE_COMMAND_POLL_INTERVAL = 1500
const SELF_STORAGE_KEY = 'maimai-q:marked-registration:v1'
const MAX_SELF_REGISTRATION_HISTORY = 24
// 来源 and 类别 of 操作日志 (docs/plans/log-categories-titles-2026-12.md 一, 1.4.0), 全部 first.
const logSourceDefinitions = [{ value: 'ALL', label: '全部' }, ...LOG_SOURCE_FILTER_DEFINITIONS]
const logGroupFilters = [{ value: 'ALL', label: '全部' }, ...logGroupDefinitions(false)]

const machines = ref(defaultMachineDefinitions.slice(0, 2).map(createEmptyMachine))
const machineGroups = ref([{ id: DEFAULT_MACHINE_GROUP_ID, name: '分组 1' }])
const defaultMachineGroupId = ref(DEFAULT_MACHINE_GROUP_ID)
const activeMachineGroupId = ref(DEFAULT_MACHINE_GROUP_ID)
const registrationOpen = ref(null)
const mobileDownloadUrl = ref(null)
const onlineCheckIn = ref(ONLINE_CHECK_IN_BEFORE_1_1_0)
const defaultBusinessHours = {
  enabled: false,
  outside: false,
  closingSoon: false,
  closingGrace: false,
  closesAt: null,
  registrationClosesAt: null
}
const businessHours = ref(defaultBusinessHours)
const terminal = ref(null)
const venue = ref(null)
const playerVenueDirectory = ref(null)
const playerVenue = ref(null)
// UNKNOWN is the short window before the public directory has been read. LEGACY is an
// explicitly confirmed old single-venue server (queue-venues returned 404). READY means the
// directory was read, while WAITING or ERROR means no unscoped player request may be sent.
const playerVenueDirectoryState = ref('UNKNOWN')
const playerVenueDirectoryNotice = ref('')
const playerVenuePickerOpen = ref(false)
const PLAYER_VENUE_STORAGE_KEY = 'maimai-q:player-venue'
const capabilities = ref({})
const testData = ref(false)
// The queue of the test that is or was shown.
const testQueueId = ref(null)
const capturedAt = ref(null)
const queueId = ref(null)
const machineConfigurationRevision = ref(1)
// 玩家操作现场队列 (playerQueueActions.js): the queue's revision and the registrations' flags
// queueSnapshot.js does not keep, both as the terminal uploaded them.
const queueRevision = ref(null)
const registrationExtras = ref(new Map())
const hasSnapshot = ref(false)
const loading = ref(true)
const refreshing = ref(false)
const loadError = ref(false)
const activeView = ref('queue')
const selectedDetail = ref(null)
const detailActionMode = ref(null)
const detailActionTargetMachineId = ref('')
const detailActionPreference = ref('SOLO')
// The tick box in the preference panel of the player's own registration.
const detailActionPairedQueue = ref(false)
// The tick box inside 单人游玩 in the same panel: whether registrations behind may pass over it.
const detailActionPassing = ref(false)
// The same choice of a fixed pair, shown with the pair's state: one choice for both
// registrations of the pair.
const detailActionPairPassing = ref(false)
// Commands run on the page (queueCommandChain.js): one goes on when the detail or the account
// dialog that started it is closed, and nothing else is sent until it ends.
const detailActionSubmitting = computed(() => queueCommandRun.value !== null)
const detailActionError = ref('')
const detailActionNotice = ref('')
const operationFeedback = ref([])
const versionDialogVisible = ref(false)
const clientVersions = ref(null)
const clientVersionsLoading = ref(false)
const clientVersionsError = ref(false)
const pendingSelfRegistration = ref(null)
const markedSelf = ref(null)
const playerAccount = ref(null)
const playerAccountQueueState = ref(null)
const accountSelfIdentity = ref(null)
const playerAccountSessionReady = ref(false)
// 在此设备上记住这份资料 (1.4.0, keptProfile.js): the profile this browser keeps without an account
// ({ profile, venue, csrf_token }), its registrations as the account's queue reports them, and
// why it ended when the server says so ({ bound, message, qq }, A7). 我的排队 follows it as it
// follows an account; the operations stay the account's.
const keptProfile = ref(null)
const keptQueueState = ref(null)
const keptProfileEnded = ref(null)
const keptBindingGuideVisible = ref(false)
// The profile whose registrations 我的排队 shows: the account's, or the kept one.
const selfProfile = computed(() => playerAccount.value?.profile || keptProfile.value?.profile || null)
const profileKept = computed(() => !playerAccount.value && Boolean(keptProfile.value))
const currentLogs = ref([])
const currentLogsQueueId = ref(null)
const currentLogsNextCursor = ref(null)
const logsLoading = ref(false)
const logsLoadingMore = ref(false)
const logsError = ref(false)
let logRead = 0
let registrationLogRead = 0
// 查看日志 in a registration's details: that registration's public log (2026-11-28, as the
// terminal's registration menu; registration-log-mockup.html).
const registrationLogs = ref([])
const registrationLogsCursor = ref(null)
const registrationLogsLoading = ref(false)
const registrationLogsError = ref(false)
const logFilter = ref('ALL')
const logGroupFilter = ref('ALL')
const logSourceFilter = ref('ALL')
// One entry of 操作日志 or of a registration's 查看日志 opened (操作日志可视化, mockup W2): the entry
// and the queue whose log it was read from.
const openedLogEntry = ref(null)
const markedSelfLogs = ref([])
const selfStorageAvailable = ref(true)
const currentTime = ref(Date.now())
const onlineJoinVisible = ref(false)
const onlineJoinStep = ref('LOOKUP')
const onlineJoinAudience = ref('OTHER')
const onlineJoinQq = ref('')
const onlineJoinMachineId = ref('A')
const onlineJoinProfile = ref(null)
const onlineJoinMachines = ref([])
const onlineJoinGroups = ref([])
const onlineJoinExistingRegistration = ref(null)
const onlineJoinPreference = ref(null)
// The tick box of the registration being created, remembered with the machine and the
// profile it was ticked for: choosing another machine or profile leaves it unticked again, and
// every new join starts unticked (website review W6).
const onlineJoinPairedAnswer = ref(null)
// The tick box inside 单人游玩 of the registration being created, remembered in the same way.
// Unticked unless the player ticks it; choosing 允许他人加入 clears it.
const onlineJoinPassingAnswer = ref(null)
// 将本次选择保存为默认游玩偏好 of the registration being created, remembered in the same way; every
// new join starts unticked, as on the terminal.
// The warning that a new registration at a machine may not play before closing time, as on the
// terminal: { machineId, continuation }, where the continuation is choosing that machine or
// submitting the registration. A machine whose warning has been acknowledged does not
// warn again during this join.
const onlineJoinClosingWarning = ref(null)
const onlineJoinClosingAcknowledgedMachineIds = ref([])
const onlineJoinLoading = ref(false)
const onlineJoinError = ref('')
const onlineJoinCommandId = ref(null)
const onlineJoinQueueId = ref(null)
const onlineJoinMachineConfigurationRevision = ref(null)
const onlineJoinResultDetail = ref('')
const onlineJoinResultRegistrationId = ref(null)
const onlineJoinTerminalApplied = ref(false)
// While the online registration, or the reading of its result, gets no answer and is made again
// (website review W-L7).
const onlineJoinConfirming = ref(false)
const mobileRegistrationToken = ref('')
// The terminal's on-site code (S7, 1.1.0): ?on_site=<code>[&machine=<A>], opened by the scan page.
const onSiteCode = ref('')
const onSiteMachine = ref('')
const mobileProfileCreationToken = ref('')
const playerAccountBindingToken = ref('')
const playerAccountDialogVisible = ref(false)
const playerAccountFocusRegistrationId = ref('')
// A QR link may name another venue on the same instance. It remains a candidate until the
// player confirms it, including when the link was opened directly instead of scanned here.
const qrVenueConfirmation = ref(null)
const qrVenueError = ref(null)
const qrDialog = ref(null)
const qrDialogReturnFocus = ref(null)
// Keep QR tokens outside the rendered flows until the directory and the player agree.
let pendingQrLink = null
const venueReady = computed(() => (
  ['READY', 'LEGACY'].includes(playerVenueDirectoryState.value) &&
  !qrVenueConfirmation.value && !qrVenueError.value
))
let refreshTimer
let clockTimer
let onlineCommandTimer
// The online registration last sent, { requestId, payload }, for 重新提交 when its result is
// unknown; kept in memory only.
let onlineJoinPendingRequest = null
// Readings of the online registration's result in a row that got no answer.
let onlineJoinPollFailures = 0
let onlineJoinReadSerial = 0
const operationFeedbackTimers = new Map()

function addOperationFeedback(kind, title, detail, retry = false) {
  const item = {
    id: `${Date.now()}-${Math.random().toString(36).slice(2)}`,
    kind,
    title,
    detail,
    retry
  }
  operationFeedback.value = [item, ...operationFeedback.value].slice(0, 3)
  const timer = window.setTimeout(() => {
    operationFeedbackTimers.delete(item.id)
    operationFeedback.value = operationFeedback.value.filter((entry) => entry.id !== item.id)
  }, OPERATION_FEEDBACK_TTL_MS)
  operationFeedbackTimers.set(item.id, timer)
  for (const [id, discardedTimer] of operationFeedbackTimers) {
    if (!operationFeedback.value.some((entry) => entry.id === id)) {
      window.clearTimeout(discardedTimer)
      operationFeedbackTimers.delete(id)
    }
  }
}

function dismissOperationFeedback(id) {
  const timer = operationFeedbackTimers.get(id)
  if (timer) window.clearTimeout(timer)
  operationFeedbackTimers.delete(id)
  operationFeedback.value = operationFeedback.value.filter((entry) => entry.id !== id)
}

function clearOperationFeedback() {
  for (const timer of operationFeedbackTimers.values()) window.clearTimeout(timer)
  operationFeedbackTimers.clear()
  operationFeedback.value = []
}

function retrySafeRefresh() {
  // A retry only reads authoritative state; it never repeats a queued command.
  loadQueue()
  if (selfProfile.value) refreshLoggedInPlayerQueue()
}

// Back in front: a phone pauses the timers of a page it puts away (the home-screen app above
// all), so the queue is read at once rather than up to 10 seconds later, the 10 seconds count
// from now, and the shown times move on. A page restored from the browser's back-forward cache
// (pageshow, persisted) counts as coming back too.
function refreshOnReturn(event) {
  if (event?.type === 'pageshow' && !event.persisted) return
  if (document.visibilityState !== 'visible') return
  currentTime.value = Date.now()
  loadQueue(true)
  if (refreshTimer) window.clearInterval(refreshTimer)
  refreshTimer = window.setInterval(() => loadQueue(true), REFRESH_INTERVAL)
}

// 刷新页面 under 这台设备 on 机厅与系统, only when opened from the home screen: there the browser
// has no reload of its own (it was in ⋮ 更多 until 2026-12-15).
const openedFromHomeScreen = isStandalone()

// 下拉刷新 (maintainer 2026-12-15) on the queue and the log: reads them again at once (loadQueue
// also reads the log while it is open).
const pullRefreshOffered = computed(() => (
  !operationConfirmationToken.value && (pageRoute.name === 'home' || pageRoute.name === 'log' || !knownPage.value)
))
async function pullRefresh() {
  currentTime.value = Date.now()
  // A read already under way (the regular one every few seconds) brings the queue anew: the
  // spinner waits for it instead of starting nothing.
  if (refreshing.value) {
    await new Promise((resolve) => {
      const stop = watch(refreshing, (running) => { if (!running) { stop(); resolve() } })
    })
    return
  }
  await loadQueue(true)
}

const totalRegistrationCount = computed(() => queueTotalRegistrationCount(machines.value))

const machineCountSummary = computed(() => queueMachineCountSummary(machines.value))

const venueHeading = computed(() => queueVenueHeading(venue.value))

const configuredMachineGroups = computed(() => machineGroups.value.map((group) => ({
  ...group,
  machines: machines.value.filter((machine) => machine.groupId === group.id)
})).filter((group) => group.machines.length > 0))

const activeMachineGroup = computed(() => (
  configuredMachineGroups.value.find((group) => group.id === activeMachineGroupId.value) ||
  configuredMachineGroups.value[0] || null
))

const visibleMachines = computed(() => activeMachineGroup.value?.machines ?? machines.value)
const playerVenueDisplay = computed(() => playerVenue.value || venueHeading.value)
const playerVenueDetails = computed(() => playerVenue.value || venue.value || venueHeading.value)
const playerVenueSelectionRequired = computed(() => (
  playerVenueDirectoryState.value === 'WAITING' && !playerVenue.value
))
const playerVenueUnavailable = computed(() => (
  playerVenueDirectoryState.value === 'ERROR' && playerVenueDirectory.value?.venues?.length === 0
))

// 机厅与系统 → 版本信息, as the approved mockup (versions-mockup.html, 2026-11-28) and the apps
// (VersionInfo.kt) show it: the same labels, lines and caption.
const VERSION_STATUS_LABELS = {
  LATEST: ['已是最新版本', 'latest'],
  UPDATE_AVAILABLE: ['有新版本', 'update-available'],
  PROJECT_UPDATE: ['项目已发布新版本', 'update-available'],
  AHEAD: ['高于公开版本', 'ahead'],
  UNAVAILABLE: ['暂时不可用', 'unknown'],
  UNKNOWN: ['暂时无法确认', 'unknown']
}

function versionText(source) {
  const version = normalizeClientVersion(source?.version)
  if (!version) return null
  return Number.isInteger(source.build) && source.build > 0 ? `${version}（构建 ${source.build}）` : version
}

function compareClientVersions(left, right) {
  const parts = (value) => normalizeClientVersion(value)?.split(/[-+]/)[0].split('.').map(Number)
  const a = parts(left)
  const b = parts(right)
  if (!a || !b) return null
  for (let index = 0; index < 3; index += 1) {
    if (a[index] !== b[index]) return a[index] < b[index] ? -1 : 1
  }
  return 0
}

const clientVersionCaption = computed(() => {
  if (clientVersions.value?.format !== 1) return null
  const published = clientVersions.value.published
  if (!published?.enabled) return '机厅未开启项目最新版本查询，以下只显示机厅当前的版本。'
  if (published.checked_at) return `项目最新版本查询于 ${fullTimeText(published.checked_at)}。`
  return '暂时无法查询项目最新版本，以下只显示机厅当前的版本。'
})

const clientVersionRows = computed(() => {
  const source = clientVersions.value
  if (source?.format === 1 && Array.isArray(source.components)) {
    return source.components.filter((component) => component && component.name).map((component) => {
      let [statusLabel, tone] = VERSION_STATUS_LABELS[component.status] || VERSION_STATUS_LABELS.UNKNOWN
      const lines = []
      let notice = typeof component.notice === 'string' && component.notice ? component.notice : null
      let refresh = false
      if (component.available !== false) {
        const current = versionText(component.current)
        lines.push(['当前版本', current || (component.key === 'terminal' ? '尚未上报' : '未知')])
        const offered = component.key === 'terminal' ? versionText(component.offered) : null
        if (offered && offered !== current) lines.push(['可安装版本', offered])
        const published = versionText(component.published)
        if (published) lines.push(['项目最新版本', published])
        if (component.key === 'terminal' && component.current?.reported_at) {
          lines.push(['最后上报', fullTimeText(component.current.reported_at)])
        }
        // The open page is older than the one deployed here: refreshing brings the new one.
        if (component.key === 'website' && PAGE_VERSION &&
          compareClientVersions(PAGE_VERSION, component.current?.version) === -1) {
          ;[statusLabel, tone] = VERSION_STATUS_LABELS.UPDATE_AVAILABLE
          lines.push(['当前页面', normalizeClientVersion(PAGE_VERSION)])
          notice = '当前打开的页面版本较旧，刷新后即可使用新版本。'
          refresh = true
        }
      }
      return { key: component.key, name: component.name, statusLabel, tone, lines, notice, refresh }
    })
  }
  return legacyClientVersionRows.value
})

// For a venue server without /api/versions (1.0.1 and earlier).
const legacyClientVersionRows = computed(() => {
  const definitions = [
    { key: 'terminal', name: '现场终端' },
    { key: 'website', name: '网页端' },
    { key: 'bot', name: 'QQ Bot' }
  ]
  return definitions.map((definition) => {
    const source = clientVersions.value?.components?.[definition.key]
    const status = ['LATEST', 'UPDATE_AVAILABLE', 'AHEAD'].includes(source?.status)
      ? source.status
      : 'UNKNOWN'
    return {
      key: definition.key,
      name: typeof source?.name === 'string' && source.name.trim()
        ? source.name.trim()
        : definition.name,
      statusLabel: VERSION_STATUS_LABELS[status][0],
      tone: VERSION_STATUS_LABELS[status][1],
      lines: [
        ['当前版本', normalizeClientVersion(source?.current_version) || '未知'],
        ['最新版本', normalizeClientVersion(source?.latest_version) || '未知'],
        ['最后上报', fullTimeText(source?.updated_at ?? null, '尚未上报')]
      ],
      notice: null,
      refresh: false
    }
  })
})

const snapshotAgeMillis = computed(() => queueSnapshotAgeMillis(capturedAt.value, currentTime.value))

const snapshotStale = computed(() => queueSnapshotStale(hasSnapshot.value, snapshotAgeMillis.value))

const terminalOnline = computed(() => (
  queueTerminalOnline(hasSnapshot.value, snapshotStale.value, terminal.value)
))

const terminalStatusLabel = computed(() => (
  queueTerminalStatusLabel(hasSnapshot.value, snapshotStale.value, terminal.value)
))

const onlineRegistrationAvailable = computed(() => queueOnlineRegistrationAvailable(queuePageState()))

const onlineRegistrationSummary = computed(() => queueOnlineRegistrationSummary(queuePageState()))

const onlineJoinMachineOptions = computed(() => {
  const remote = onlineJoinMachines.value
  if (remote.length) return remote
  return machines.value.map((machine) => ({
    id: machine.id,
    stableId: machine.stableId,
    groupId: machine.groupId,
    name: machine.name,
    configuration: machine.configuration,
    capacity: machine.capacity,
    operational: machine.operational,
    registrationCount: machine.registrationCount,
    // The public queue carries no wait of a new registration; the rows leave it out until the
    // profile has been looked up, which returns the machines with it.
    estimatedWaitMinutes: null,
    estimatedWaitKnown: false,
    available: !businessHoursClosingGrace.value && machine.synced &&
      machine.operational && machine.registrationCount < 20,
    unavailableReason: !machine.operational
      ? '机台已停止使用'
      : machine.registrationCount >= 20 ? '登记已满' : null
  }))
})

const selectedOnlineJoinMachine = computed(() => (
  onlineJoinMachineOptions.value.find((machine) => machine.id === onlineJoinMachineId.value) || null
))

const onlineJoinSinglePlayerMachine = computed(() => (
  selectedOnlineJoinMachine.value?.capacity === 1
))

const onlineJoinNeedsPreference = computed(() => (
  !onlineJoinSinglePlayerMachine.value &&
  onlineJoinProfile.value?.defaultPreference === 'ASK_EVERY_TIME'
))

// The machine that forms a pair with the chosen one, if the venue has set one up.
const onlineJoinPairedMachine = computed(() => {
  const pairedMachineId = selectedOnlineJoinMachine.value?.pairedMachineId
  if (!pairedMachineId) return null
  return onlineJoinMachineOptions.value.find((machine) => machine.id === pairedMachineId) || null
})

// Whether the system may arrange the registration being created between the chosen machine
// and the machine paired with it. Unticked unless the player ticks it; no profile stores it.
const onlineJoinPairedTick = computed({
  get() {
    const answer = onlineJoinPairedAnswer.value
    return Boolean(
      answer &&
      answer.machineId === onlineJoinMachineId.value &&
      answer.profileId === (onlineJoinProfile.value?.profileId ?? null) &&
      answer.queuesAtBoth
    )
  },
  set(queuesAtBoth) {
    if (!onlineJoinPairedMachine.value || onlineJoinLoading.value) return
    onlineJoinPairedAnswer.value = {
      machineId: onlineJoinMachineId.value,
      profileId: onlineJoinProfile.value?.profileId ?? null,
      queuesAtBoth: queuesAtBoth === true
    }
    // Another answer is another request for the server.
    onlineJoinCommandId.value = null
    onlineJoinError.value = ''
  }
})

// The tick box that lets others pass sits inside 单人游玩 of the preference step, where the
// terminal knows the choice.
const onlineJoinPassingAvailable = computed(() => (
  (onlineJoinNeedsPreference.value || onlineJoinSoloByDefault.value) &&
  terminalSupportsQueueOperation(capabilities.value, 'SET_ALLOWS_PASSING')
))

// A profile that always plays alone gets the same tick box, on its own, as on the terminal.
const onlineJoinSoloByDefault = computed(() => (
  !onlineJoinSinglePlayerMachine.value &&
  onlineJoinProfile.value?.defaultPreference === 'SOLO'
))

const onlineJoinPassing = computed({
  get() {
    const answer = onlineJoinPassingAnswer.value
    if (!onlineJoinPassingAvailable.value) return false
    if (!onlineJoinSoloByDefault.value && onlineJoinPreference.value !== 'SOLO') return false
    const answered = answer &&
      answer.machineId === onlineJoinMachineId.value &&
      answer.profileId === (onlineJoinProfile.value?.profileId ?? null)
    // Until the player answers here, the box shows the profile's last answer (maintainer,
    // 2026-11-26: "如果是玩家资料的话，这个勾选框记忆上次状态").
    return answered ? answer.allowsPassing === true : onlineJoinProfile.value?.lastAllowsPassing === true
  },
  set(allowsPassing) {
    if (!onlineJoinPassingAvailable.value || onlineJoinLoading.value) return
    onlineJoinPassingAnswer.value = {
      machineId: onlineJoinMachineId.value,
      profileId: onlineJoinProfile.value?.profileId ?? null,
      allowsPassing: allowsPassing === true
    }
    // Another answer is another request for the server.
    onlineJoinCommandId.value = null
    onlineJoinError.value = ''
  }
})

// The online join has no 将本次选择保存为默认游玩偏好 row: anyone may type a QQ number here, and
// a profile's default preference is not theirs to change. A signed-in player changes it under
// 资料与偏好 (maintainer, 2026-11-28: “干脆把这一行去掉都没事”). The phone page, used on site,
// keeps the row as the terminal does.

const onlineJoinCanSubmit = computed(() => (
  selectedOnlineJoinMachine.value?.available === true &&
  (!onlineJoinNeedsPreference.value || ['SOLO', 'OPEN_TO_JOIN'].includes(onlineJoinPreference.value))
))

// What the functions of queueSnapshot.js read of the page: the snapshot as the page holds it,
// and how fresh it is.
function queuePageState() {
  return {
    hasSnapshot: hasSnapshot.value,
    loading: loading.value,
    loadError: loadError.value,
    snapshotStale: snapshotStale.value,
    terminalOnline: terminalOnline.value,
    capabilities: capabilities.value,
    businessHours: businessHours.value,
    closingGrace: businessHoursClosingGrace.value,
    outsideBusinessHours: outsideBusinessHours.value,
    registrationOpen: registrationOpen.value,
    onlineCheckIn: onlineCheckIn.value,
    machines: machines.value
  }
}

const availability = computed(() => queueAvailability(queuePageState()))

const outsideBusinessHours = computed(() => queueOutsideBusinessHours(businessHours.value))

const businessHoursClosingGrace = computed(() => (
  queueClosingGrace(businessHours.value, terminalOnline.value)
))

const businessHoursClosingSoon = computed(() => (
  queueClosingSoon(businessHours.value, terminalOnline.value)
))

// The day of the last update when the data is stale, as people say it (maintainer, 2026-11-29):
// 今天、昨天、前天, then the date; the year only when it is not this year.
function staleDayText(date, now) {
  const startOfDay = (value) => new Date(value.getFullYear(), value.getMonth(), value.getDate()).getTime()
  const days = Math.round((startOfDay(new Date(now)) - startOfDay(date)) / 86400000)
  if (days === 0) return '今天'
  if (days === 1) return '昨天'
  if (days === 2) return '前天'
  const monthDay = `${date.getMonth() + 1} 月 ${date.getDate()} 日`
  return date.getFullYear() === new Date(now).getFullYear() ? monthDay : `${date.getFullYear()} 年 ${monthDay}`
}

const capturedTimeText = computed(() => {
  const date = parseDate(capturedAt.value)
  if (!date) return ''
  if (snapshotStale.value) {
    // Times never show seconds (2026-12-22), as on the terminal.
    const clock = date.toLocaleTimeString('zh-CN', {
      hour: '2-digit',
      minute: '2-digit',
      hour12: false
    })
    return `${staleDayText(date, currentTime.value)} ${clock}`
  }
  return date.toLocaleTimeString('zh-CN', {
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  })
})

const registrationLocations = computed(() => queueRegistrationLocations(machines.value))

const markedSelfResolution = computed(() => {
  // Logged-in accounts and kept profiles are resolved only by server-issued registration IDs.
  // QQ/nickname matching remains available only for the legacy local marker.
  if (selfProfile.value) {
    return queueAccountSelfResolution(registrationLocations.value, accountRegistrationIds())
  }
  const identity = markedSelf.value
  if (!identity) return { location: null, ambiguous: false }

  const exactLocation = registrationLocations.value.find((location) => (
    location.registration.registrationId === identity.registrationId
  ))
  if (exactLocation) return { location: exactLocation, ambiguous: false }

  const qqNumber = normalizeQqNumber(identity.qqNumber)
  if (qqNumber) {
    const qqMatches = registrationLocations.value.filter((location) => (
      location.registration.qqNumber === qqNumber
    ))
    if (qqMatches.length === 1) return { location: qqMatches[0], ambiguous: false }
    if (qqMatches.length > 1) return { location: null, ambiguous: true }
  }

  const nickname = normalizePlayerNickname(identity.displayId)
  if (!nickname) return { location: null, ambiguous: false }
  const nicknameMatches = registrationLocations.value.filter((location) => (
    normalizePlayerNickname(location.registration.displayId) === nickname
  ))
  if (nicknameMatches.length === 1) {
    return { location: nicknameMatches[0], ambiguous: false }
  }
  return { location: null, ambiguous: nicknameMatches.length > 1 }
})

const markedSelfLocation = computed(() => markedSelfResolution.value.location)
const markedSelfAmbiguous = computed(() => markedSelfResolution.value.ambiguous)
const activeSelfIdentity = computed(() => selfProfile.value ? accountSelfIdentity.value : markedSelf.value)
const accountSessionActive = computed(() => Boolean(playerAccount.value))

const markedSelfLastEvent = computed(() => {
  const registrationIds = knownSelfRegistrationIds()
  if (!registrationIds.length) return null
  return markedSelfLogs.value.find((event) => (
    event.registrationIds.some((registrationId) => registrationIds.includes(registrationId))
  )) || null
})

const markedSelfPartnerText = computed(() => queueSelfPartnerText(markedSelfLocation.value))

const onlineJoinPostApplyEvent = computed(() => {
  const registrationId = onlineJoinResultRegistrationId.value
  if (!registrationId) return null
  if (
    onlineJoinQueueId.value && queueId.value &&
    onlineJoinQueueId.value !== queueId.value
  ) {
    // Made in a test that is over, or hidden by one that began.
    const joinedInTest = onlineJoinQueueId.value === testQueueId.value
    return {
      type: 'QUEUE_RESET',
      title: joinedInTest ? TEST_ENDED_TITLE : testData.value ? TEST_BEGUN_TITLE : '现场已开始新的队列',
      detail: joinedInTest
        ? TEST_ENDED_JOIN_TEXT
        : testData.value ? TEST_BEGUN_JOIN_TEXT : '这份线上登记不再有效。',
      registrationIds: [registrationId]
    }
  }
  if (registrationLocations.value.some(({ registration }) => (
    registration.registrationId === registrationId
  ))) return null
  const terminalExitTypes = new Set([
    'ONLINE_CHECK_IN_TIMED_OUT',
    'ONLINE_CHECK_IN_MISSED',
    'REGISTRATION_REMOVED',
    'REGISTRATION_CLOSED',
    'QUEUE_RESET'
  ])
  return [...markedSelfLogs.value, ...currentLogs.value]
    .filter((event, index, events) => (
      events.findIndex((candidate) => candidate.eventId === event.eventId) === index
    ))
    .sort((first, second) => (second.cursor || 0) - (first.cursor || 0))
    .find((event) => (
      terminalExitTypes.has(event.type) && event.registrationIds.includes(registrationId)
    )) || null
})

// 机台 lists only that machine's entries; those of the venue (no machine) are under 全部 alone.
const filteredLogs = computed(() => {
  const machineFiltered = logFilter.value === 'ALL'
    ? currentLogs.value
    : currentLogs.value.filter((event) => {
        if (event.machineStableId) return event.machineStableId === logFilter.value
        const selectedMachine = machines.value.find(
          (machine) => machine.stableId === logFilter.value
        )
        return Boolean(event.machineId) && event.machineId === selectedMachine?.id
      })
  return machineFiltered.filter((event) => (
    (logGroupFilter.value === 'ALL' || event.operationGroup === logGroupFilter.value) &&
    logSourceMatches(event.operationSource, logSourceFilter.value)
  ))
})

const logMachineFilters = computed(() => [
  { value: 'ALL', label: '全部' },
  ...machines.value.map((machine) => ({
    value: machine.stableId,
    label: `机台 ${machine.id}`
  }))
])

const onlineJoinMachineGroups = computed(() => {
  const groups = onlineJoinGroups.value.length
    ? onlineJoinGroups.value
    : configuredMachineGroups.value.map(({ id, name }) => ({ id, name }))
  const fallbackGroup = groups[0] || { id: DEFAULT_MACHINE_GROUP_ID, name: '分组 1' }
  const validGroupIds = new Set(groups.map((group) => group.id))
  return groups.map((group) => ({
    ...group,
    machines: onlineJoinMachineOptions.value.filter((machine) => (
      (validGroupIds.has(machine.groupId) ? machine.groupId : fallbackGroup.id) === group.id
    )).map((machine) => ({ ...machine, row: onlineJoinMachineRow(machine) }))
  })).filter((group) => group.machines.length > 0)
})

// The number of waiting positions of each machine by machine id: the machine's own positions,
// without previews of the other machine of a pair, as the terminal counts them in its machine
// lists. The account dialog takes them from here.
const waitingPositionCounts = computed(() => queueWaitingPositionCounts(machines.value))

// The planned times as the terminal's 机台详情 says them (machineRoundTimeLabel of queueSnapshot.js
// says them longer, and they broke within 分钟 on a phone).
function machineRoundTimeText(configuration) {
  const solo = `单人 ${configuration.soloRoundMinutes} 分钟`
  return configuration.capacity === 1 ? solo : `${solo}，共同游玩 ${configuration.sharedRoundMinutes} 分钟`
}

// One row of the machine list while joining, as the terminal's 选择机台: what waits at the
// machine and the wait of a new registration, or the reason and a grey word for a machine that
// is stopped or full.
function onlineJoinMachineRow(machine) {
  if (snapshotStale.value) return { description: '队列数据已过期', badge: '', wait: '' }
  if (!terminalOnline.value) return { description: '现场终端离线', badge: '', wait: '' }
  if (!machine.operational) {
    const pageMachine = machines.value.find((candidate) => candidate.id === machine.id)
    return {
      description: `机台已停止使用：${stopReasonLabel(pageMachine?.stopReason, pageMachine?.stopReasonDetail)}。`,
      badge: '已停止使用',
      wait: ''
    }
  }
  if (machine.registrationCount >= 20) {
    return { description: '机台已有 20 份登记，暂不能创建新的登记。', badge: '登记已满', wait: '' }
  }
  if (!machine.available) {
    return { description: machine.unavailableReason || '当前不可加入', badge: '', wait: '' }
  }
  return {
    description: machineQueueSummary({
      registrationCount: machine.registrationCount,
      waitingPositionCount: waitingPositionCounts.value[machine.id],
      emptyText: '当前没有登记，可以直接开始。'
    }),
    badge: '',
    // A machine without registrations says 可以直接开始 already.
    wait: machine.estimatedWaitKnown === false || !machine.registrationCount ? '' : newRegistrationWaitText(machine.estimatedWaitMinutes)
  }
}

// 新登记预计等待 of the chosen machine, as the terminal shows it while joining. With the tick box
// for the two machines on, the registration may play at the other machine first: that machine's
// wait is shown when it is the earlier one, as the earliest.
const onlineJoinWaitSummary = computed(() => {
  const machine = selectedOnlineJoinMachine.value
  if (!machine?.available) return null
  const pairedMachine = onlineJoinPairedTick.value ? onlineJoinPairedMachine.value : null
  return newRegistrationWaitTextWithPaired(
    machine.estimatedWaitMinutes,
    pairedMachine?.available ? pairedMachine.estimatedWaitMinutes : null
  )
})


// Whether a new registration at [machine] is likely to be reached only after closing time, by
// the terminal's rule (estimatedWaitExtendsPastClosing): its wait, counted from now, ends later
// than the closing time of the business hours in force.
function onlineJoinLikelyAfterClosing(machine) {
  const closesAt = parseDate(businessHours.value.closesAt)
  return waitExtendsPastClosing(machine?.estimatedWaitMinutes, closesAt ? closesAt.getTime() : null)
}

function onlineJoinNeedsClosingWarning(machine) {
  return Boolean(machine) &&
    !onlineJoinClosingAcknowledgedMachineIds.value.includes(machine.id) &&
    onlineJoinLikelyAfterClosing(machine)
}

// The sentence of the warning, as the terminal's JoinClosingWarningDialog writes it for one
// machine. Other machines are offered only where a new registration is not late there as well.
const onlineJoinWarningMachine = computed(() => onlineJoinMachineOptions.value.find(
  (candidate) => candidate.id === onlineJoinClosingWarning.value?.machineId
))
const onlineJoinWarningSubmitting = computed(() => onlineJoinClosingWarning.value?.continuation === 'SUBMIT')
const onlineJoinClosingWarningText = computed(() => {
  const machine = onlineJoinWarningMachine.value
  if (!machine) return ''
  const closesAt = parseDate(businessHours.value.closesAt)
  return closingWarningText({
    submitting: onlineJoinWarningSubmitting.value,
    machineName: machine.name,
    minutes: machine.estimatedWaitMinutes,
    closingTime: closesAt ? pairedQueueClockTime(closesAt.getTime()) : null,
    alternativeMachineNames: onlineJoinMachineOptions.value
      .filter((candidate) => (
        candidate.available && candidate.id !== machine.id && !onlineJoinLikelyAfterClosing(candidate)
      ))
      .map((candidate) => candidate.name)
  })
})

function applyServerData(data) {
  const sources = data?.machines
  if (!sources || typeof sources !== 'object') throw new Error('Invalid queue snapshot')

  const previousQueueId = queueId.value
  const fields = normalizeSnapshotFields(data)
  const nextQueueId = fields.queueId
  const nextMachineConfigurationRevision = fields.machineConfigurationRevision
  if (previousQueueId && (previousQueueId !== nextQueueId || testData.value !== fields.testData)) {
    selectedDetail.value = null
    openedLogEntry.value = null
    logRead += 1
    registrationLogRead += 1
    logsLoading.value = logsLoadingMore.value = registrationLogsLoading.value = false
    currentLogs.value = []
    currentLogsQueueId.value = null
    currentLogsNextCursor.value = null
  }
  const { layout, machines: normalizedMachines } = normalizeSnapshotMachines(data)
  if (
    ['CONFIRM', 'EXISTING'].includes(onlineJoinStep.value) &&
    (
      (onlineJoinQueueId.value && nextQueueId !== onlineJoinQueueId.value) ||
      (
        onlineJoinMachineConfigurationRevision.value &&
        nextMachineConfigurationRevision !== onlineJoinMachineConfigurationRevision.value
      )
    )
  ) {
    invalidateOnlineJoinConfirmation('现场队列或机台配置已更新，请重新查询玩家资料后再提交。')
  }
  machines.value = normalizedMachines
  machineConfigurationRevision.value = nextMachineConfigurationRevision
  queueRevision.value = Number.isSafeInteger(data.revision) ? data.revision : null
  registrationExtras.value = collectRegistrationExtras(data)
  machineGroups.value = layout.groups
  defaultMachineGroupId.value = layout.defaultGroupId
  const availableGroupIds = new Set(layout.groups.map((group) => group.id))
  if (!hasSnapshot.value || !availableGroupIds.has(activeMachineGroupId.value)) {
    activeMachineGroupId.value = layout.defaultGroupId
  }
  const machineIds = new Set(normalizedMachines.map((machine) => machine.id))
  const machineStableIds = new Set(normalizedMachines.map((machine) => machine.stableId))
  if (logFilter.value !== 'ALL' && !machineStableIds.has(logFilter.value)) {
    logFilter.value = 'ALL'
  }
  if (!machineIds.has(onlineJoinMachineId.value)) {
    onlineJoinMachineId.value = normalizedMachines.find((machine) => (
      machine.synced && machine.operational && machine.registrationCount < 20
    ))?.id || normalizedMachines[0].id
  }
  registrationOpen.value = fields.registrationOpen
  onlineCheckIn.value = fields.onlineCheckIn
  businessHours.value = fields.businessHours
  terminal.value = fields.terminal
  venue.value = fields.venue
  capabilities.value = fields.capabilities
  const testEnded = testData.value && !fields.testData
  testData.value = fields.testData
  if (fields.testData) testQueueId.value = nextQueueId
  queueId.value = nextQueueId
  if (testEnded) {
    // Back to the mark of before the test.
    markedSelf.value = null
    markedSelfLogs.value = []
    pendingSelfRegistration.value = null
    restoreMarkedSelf()
  }
  capturedAt.value = fields.capturedAt
  hasSnapshot.value = true
  loadError.value = false
  reconcileSelectedDetail()
  reconcileMarkedSelfIdentity()
}

// A reading asked for while another is in flight (requestQueueReload) runs once that one ends,
// so that the readings after an operation are not lost to one the clock started before it.
let queueReloadQueued = false
let activeQueueController = null
let queueLoadSerial = 0

async function loadQueue(silent = false) {
  if (!venueReady.value || refreshing.value) return
  const requestSerial = queueLoadSerial
  refreshing.value = true
  if (!silent && !hasSnapshot.value) loading.value = true
  const controller = new AbortController()
  activeQueueController = controller
  const timeout = window.setTimeout(() => controller.abort(), 5000)

  try {
    const request = playerVenueRequestFor(playerVenue.value)
    const response = await request(QUEUE_API_URL, {
      cache: 'no-store',
      headers: { Accept: 'application/json' },
      signal: controller.signal
    })
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    const data = await response.json()
    if (requestSerial !== queueLoadSerial) return
    applyServerData(data)
    if (selfProfile.value) await refreshLoggedInPlayerQueue()
    if (requestSerial !== queueLoadSerial) return
    await refreshMarkedSelfLogs()
    if (requestSerial !== queueLoadSerial) return
    if (pageRoute.name === 'log') await loadCurrentLogs(true, currentLogsQueueId.value === queueId.value)
  } catch {
    if (requestSerial !== queueLoadSerial) return
    loadError.value = true
  } finally {
    window.clearTimeout(timeout)
    if (activeQueueController === controller) activeQueueController = null
    if (requestSerial !== queueLoadSerial) return
    loading.value = false
    refreshing.value = false
    if (queueReloadQueued) {
      queueReloadQueued = false
      loadQueue(true)
    }
  }
}

/** Reads the queue now, or as soon as the reading in flight ends rather than not at all. */
function requestQueueReload() {
  if (refreshing.value) queueReloadQueued = true
  else loadQueue(true)
}

function normalizeClientVersion(value) {
  if (typeof value !== 'string') return null
  const trimmed = value.trim()
  if (
    trimmed.length > 32 ||
    !/^v?(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)\.(0|[1-9][0-9]*)(?:-[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?(?:\+[0-9A-Za-z-]+(?:\.[0-9A-Za-z-]+)*)?$/.test(trimmed)
  ) return null
  return trimmed.startsWith('v') ? trimmed.slice(1) : trimmed
}

async function loadClientVersions() {
  if (clientVersionsLoading.value || !venueReady.value) return
  const serial = queueLoadSerial
  const venueRequest = playerVenueRequestFor(playerVenue.value)
  clientVersionsLoading.value = true
  clientVersionsError.value = false
  const controller = new AbortController()
  activeVersionController = controller
  // The venue server may ask GitHub for the project's latest release first (up to 5 seconds).
  const timeout = window.setTimeout(() => controller.abort(), 9000)
  try {
    const request = (url) => venueRequest(url, {
      cache: 'no-store',
      headers: { Accept: 'application/json' },
      signal: controller.signal
    })
    let response = await request(VERSIONS_API_URL)
    if (serial !== queueLoadSerial) return
    if (response.status === 404) response = await request(QUEUE_VERSIONS_API_URL)
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    const data = await response.json()
    if (!data?.components || typeof data.components !== 'object') {
      throw new Error('Invalid version response')
    }
    if (serial === queueLoadSerial) clientVersions.value = data
  } catch {
    if (serial === queueLoadSerial) clientVersionsError.value = true
  } finally {
    window.clearTimeout(timeout)
    if (activeVersionController === controller) activeVersionController = null
    if (serial === queueLoadSerial) clientVersionsLoading.value = false
  }
}

function reloadPage() {
  window.location.reload()
}

// The player app's package this venue offers, from the manifest the app itself checks for updates
// (mobile-updates/mobile-update.json beside the site); null where the venue offers none.
async function loadMobileDownload() {
  try {
    const response = await fetch('/mobile-updates/mobile-update.json', { cache: 'no-store' })
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    const { tag, asset } = await response.json()
    mobileDownloadUrl.value = /^[A-Za-z0-9_-][A-Za-z0-9._-]*$/.test(tag) &&
      /^[A-Za-z0-9_-][A-Za-z0-9._-]*\.apk$/.test(asset)
      ? `/mobile-updates/${tag}/${asset}`
      : null
  } catch {
    mobileDownloadUrl.value = null
  }
}

function openVersionDialog() {
  versionDialogVisible.value = true
  loadClientVersions()
  loadMobileDownload()
}

function closeVersionDialog() {
  versionDialogVisible.value = false
}

function syncAccountSelfIdentity() {
  const profile = selfProfile.value
  const state = playerAccount.value ? playerAccountQueueState.value : keptQueueState.value
  if (!profile || !state) {
    accountSelfIdentity.value = null
    return
  }
  const registrations = Array.isArray(state.registrations) ? state.registrations : []
  const registrationIds = registrations
    .map((registration) => registration?.registration_id)
    .filter((registrationId) => typeof registrationId === 'string' && registrationId)
  const onlyRegistration = registrations.length === 1 ? registrations[0] : null
  accountSelfIdentity.value = {
    isAccount: true,
    queueId: state.queue?.queue_id || queueId.value,
    registrationId: onlyRegistration?.registration_id || null,
    registrationIds,
    displayId: onlyRegistration?.display_id || profile.nickname || '已登录玩家',
    qqNumber: normalizeQqNumber(profile.qq_number),
    machineId: onlyRegistration?.machine_id || null
  }
}

function handlePlayerAccountSession(account) {
  const currentProfile = playerAccount.value?.profile || null
  const nextProfile = account?.profile || null
  const profileKey = (profile) => profile?.public_player_id || profile?.qq_number || ''
  const accountChanged = profileKey(currentProfile) !== profileKey(nextProfile)
  playerAccount.value = account || null
  if (!account) {
    playerAccountQueueState.value = null
    accountSelfIdentity.value = null
    markedSelfLogs.value = []
    return
  }
  // A browser keeps a profile or is signed in, never both: signing in ended what it kept.
  if (keptProfile.value || keptProfileEnded.value) {
    keptProfile.value = null
    keptQueueState.value = null
    keptProfileEnded.value = null
    accountSelfIdentity.value = null
  }
  if (accountChanged) {
    playerAccountQueueState.value = null
    accountSelfIdentity.value = null
  }
  syncAccountSelfIdentity()
}

function handlePlayerAccountQueueState(state) {
  playerAccountQueueState.value = state || null
  syncAccountSelfIdentity()
  // The dialog reads its queue again after every command; the public queue follows, so that
  // what the dialog learns from it (whether its registration is being passed over) is as new.
  if (state && playerAccountDialogVisible.value) loadQueue(true)
}

function playerVenueRequestFor(targetVenue) {
  if (!venueReady.value || (!targetVenue && playerVenueDirectoryState.value !== 'LEGACY')) {
    return () => { throw new Error('Player venue is not selected') }
  }
  return playerVenueFetch(targetVenue, (...args) => fetch(...args))
}

function readSavedPlayerVenueKey() {
  try {
    const value = window.localStorage.getItem(PLAYER_VENUE_STORAGE_KEY)
    return typeof value === 'string' && value ? value : null
  } catch {
    return null
  }
}

function savePlayerVenueKey(targetVenue) {
  try {
    if (targetVenue?.key) window.localStorage.setItem(PLAYER_VENUE_STORAGE_KEY, targetVenue.key)
    else window.localStorage.removeItem(PLAYER_VENUE_STORAGE_KEY)
  } catch {
    // A browser with disabled storage can still select a venue for this page view.
  }
}

const activeLogControllers = new Set()
const activeAccountControllers = new Set()

function abortActiveLogRequests() {
  for (const controller of activeLogControllers) controller.abort()
  activeLogControllers.clear()
}

function abortActiveAccountRequests() {
  for (const controller of activeAccountControllers) controller.abort()
  activeAccountControllers.clear()
}

function clearVenueScopedState() {
  queueLoadSerial += 1
  activeDirectoryController?.abort()
  activeDirectoryController = null
  activeVersionController?.abort()
  activeVersionController = null
  activeOnlineJoinProfileController?.abort()
  activeOnlineJoinProfileController = null
  abortActiveLogRequests()
  abortActiveAccountRequests()
  playerVenueDirectoryNotice.value = ''
  clientVersions.value = null
  clientVersionsLoading.value = false
  clientVersionsError.value = false
  queueReloadQueued = false
  activeQueueController?.abort()
  activeQueueController = null
  refreshing.value = false
  loading.value = true
  logFilter.value = 'ALL'
  logsError.value = false
  selectedDetail.value = null
  openedLogEntry.value = null
  logRead += 1
  registrationLogRead += 1
  logsLoading.value = logsLoadingMore.value = registrationLogsLoading.value = false
  currentLogs.value = []
  currentLogsQueueId.value = null
  currentLogsNextCursor.value = null
  registrationLogs.value = []
  registrationLogsCursor.value = null
  registrationLogsError.value = false
  playerAccountQueueState.value = null
  accountSelfIdentity.value = null
  keptQueueState.value = null
  markedSelf.value = null
  markedSelfLogs.value = []
  pendingSelfRegistration.value = null
  playerQueueAction.value = null
  onlineJoinCommandId.value = null
  onlineJoinPendingRequest = null
  onlineJoinVisible.value = false
  onlineJoinReadSerial += 1
  onlineJoinStep.value = 'LOOKUP'
  onlineJoinError.value = ''
  onlineJoinClosingWarning.value = null
  if (onlineCommandTimer) window.clearTimeout(onlineCommandTimer)
  onlineCommandTimer = null
  if (queueFollowUpTimer) window.clearTimeout(queueFollowUpTimer)
  queueFollowUpTimer = null
  clearOperationFeedback()
  hasSnapshot.value = false
  loadError.value = false
  registrationOpen.value = null
  onlineCheckIn.value = ONLINE_CHECK_IN_BEFORE_1_1_0
  businessHours.value = defaultBusinessHours
  terminal.value = null
  capabilities.value = {}
  testData.value = false
  testQueueId.value = null
  queueRevision.value = null
  registrationExtras.value = new Map()
  defaultMachineGroupId.value = activeMachineGroupId.value = DEFAULT_MACHINE_GROUP_ID
  machineConfigurationRevision.value = 1
  venue.value = null
  queueId.value = null
  capturedAt.value = null
  machines.value = []
  machineGroups.value = []
}

function selectPlayerVenue(targetVenue) {
  if (!targetVenue || queueCommandRun.value || playerQueueActionRun.value) return
  const closingQrDialog = Boolean(qrVenueConfirmation.value)
  playerVenuePickerOpen.value = false
  if (targetVenue.key === playerVenue.value?.key && venueReady.value) return
  clearVenueScopedState()
  playerVenue.value = targetVenue
  savePlayerVenueKey(targetVenue)
  playerVenueDirectoryState.value = 'READY'
  qrVenueConfirmation.value = null
  startVenuePage()
  if (closingQrDialog) restoreQrDialogFocus()
}

async function discoverPlayerVenueDirectory() {
  playerVenueDirectoryNotice.value = ''
  playerVenueDirectoryState.value = 'UNKNOWN'
  const serial = queueLoadSerial
  const controller = new AbortController()
  activeDirectoryController = controller
  const timeout = window.setTimeout(() => controller.abort(), 5000)
  let directory
  try {
    directory = await readPlayerDirectory(QUEUE_API_URL, (url, init) =>
      fetch(url, { ...init, signal: controller.signal }))
  } catch {
    if (serial !== queueLoadSerial) return
    // A retry on a queue we already opened may keep that confirmed target.
    if (playerVenue.value && !pendingQrLink) {
      playerVenueDirectoryState.value = 'READY'
      playerVenueDirectoryNotice.value = '当前仍使用已选择的机厅。'
      startVenuePage()
    } else {
      playerVenueDirectoryState.value = 'ERROR'
    }
    return
  } finally {
    window.clearTimeout(timeout)
    if (activeDirectoryController === controller) activeDirectoryController = null
  }
  if (serial !== queueLoadSerial) return
  playerVenueDirectory.value = directory
  const currentKey = playerVenue.value?.key || readSavedPlayerVenueKey()
  const selected = directory && resolvePlayerVenue(directory, { currentKey })
  if (playerVenue.value && selected?.venue?.key !== playerVenue.value.key) clearVenueScopedState()
  playerVenue.value = selected?.venue || null
  if (!directory) {
    // Only a confirmed directory 404 permits unscoped requests to an older server.
    playerVenueDirectoryState.value = 'LEGACY'
  } else if (playerVenue.value) {
    playerVenueDirectoryState.value = 'READY'
    savePlayerVenueKey(playerVenue.value)
  } else {
    playerVenuePickerOpen.value = selected.kind === 'CHOOSE'
    playerVenueDirectoryState.value = playerVenuePickerOpen.value ? 'WAITING' : 'ERROR'
  }

  if (pendingQrLink?.venueCode) {
    const target = directory && resolvePlayerVenue(directory, {
      currentKey, scannedCode: pendingQrLink.venueCode
    })
    if (target?.kind === 'CONFIRM_SCAN') {
      playerVenuePickerOpen.value = false
      qrDialogReturnFocus.value = document.activeElement instanceof HTMLElement
        ? document.activeElement
        : null
      qrVenueConfirmation.value = target.venue
      await nextTick()
      qrCancelButton.value?.focus()
      return
    }
    if (target?.kind !== 'SELECTED') {
      qrVenueError.value = qrVenueUnavailableError()
      return
    }
  }
  if (venueReady.value) startVenuePage()
}

let activeDirectoryController = null
let activeVersionController = null
let activeOnlineJoinProfileController = null
const qrCancelButton = ref(null)

function restoreQrDialogFocus() {
  const previous = qrDialogReturnFocus.value
  qrDialogReturnFocus.value = null
  nextTick(() => {
    if (previous && document.contains(previous)) {
      previous.focus()
      return
    }
    document.querySelector('.q-venue-title, .q-venue-row')?.focus()
  })
}

function handleQrDialogKeydown(event) {
  if (event.key === 'Escape') {
    event.preventDefault()
    cancelQrVenueFlow()
    return
  }
  if (event.key !== 'Tab') return
  const focusable = [...(qrDialog.value?.querySelectorAll(
    'button:not([disabled]), [href], input:not([disabled]), select:not([disabled]), textarea:not([disabled]), [tabindex]:not([tabindex="-1"])'
  ) || [])]
  if (!focusable.length) return
  const first = focusable[0]
  const last = focusable[focusable.length - 1]
  if (event.shiftKey && document.activeElement === first) {
    event.preventDefault()
    last.focus()
  } else if (!event.shiftKey && document.activeElement === last) {
    event.preventDefault()
    first.focus()
  }
}

function qrVenueUnavailableError() {
  return {
    title: '无法继续使用这张二维码',
    detail: '这张二维码已经失效。如需继续，请重新扫描现场终端上正在显示的二维码。'
  }
}

function clearQrFlowQuery() {
  const url = new URL(window.location.href)
  for (const key of ['mobile_registration', 'player_profile_creation', 'account_binding', 'on_site', 'operation_confirmation', 'venue', 'machine']) {
    url.searchParams.delete(key)
  }
  url.hash = ''
  window.history.replaceState({}, '', `${url.pathname}${url.search}`)
}

function openConfirmedQrLink({ parameter, value, machine }) {
  if (parameter === 'mobile_registration') mobileRegistrationToken.value = value
  if (parameter === 'player_profile_creation') mobileProfileCreationToken.value = value
  if (parameter === 'on_site') {
    onSiteCode.value = value
    onSiteMachine.value = machine
  }
  if (parameter === 'operation_confirmation') {
    operationConfirmationToken.value = value
    if (pageRoute.name !== 'home') replacePage('')
  }
  if (parameter === 'account_binding') {
    playerAccountBindingToken.value = value
    clearQrFlowQuery()
    replacePage('account')
  }
}

function cancelQrVenueFlow() {
  // Keep the gate closed until navigation finishes. No QR component has been mounted.
  clearQrFlowQuery()
  window.location.replace(window.location.href)
}

// The profile this browser keeps, from the account page (W1, W3) or read below: the mark of
// 我的排队 gives way to it (W1 says so), and its registrations are read at once.
function handleKeptProfile(kept) {
  const previous = keptProfile.value?.profile?.public_player_id || keptProfile.value?.profile?.qq_number || ''
  keptProfile.value = kept || null
  if (!kept) {
    keptQueueState.value = null
    accountSelfIdentity.value = null
    markedSelfLogs.value = []
    return
  }
  keptProfileEnded.value = null
  if (markedSelf.value) clearMarkedSelf()
  if ((kept.profile?.public_player_id || kept.profile?.qq_number || '') !== previous) {
    keptQueueState.value = null
    accountSelfIdentity.value = null
  }
  refreshKeptQueue()
}

// The memory ended (bound elsewhere, QQ changed, profile gone, forgotten from 管理端): 我的排队
// says why, with 登录 and the QQ filled in (A7).
function handleKeptProfileEnded(ended) {
  keptProfileEnded.value = { ...ended, qq: keptProfile.value?.profile?.qq_number || '' }
  handleKeptProfile(null)
}

async function refreshKeptQueue() {
  if (!keptProfile.value) return
  const serial = queueLoadSerial
  const controller = new AbortController()
  activeAccountControllers.add(controller)
  try {
    const result = await readKeptQueue(playerVenueRequestFor(playerVenue.value), { signal: controller.signal })
    if (serial !== queueLoadSerial || !keptProfile.value) return
    if (result.queue) {
      keptQueueState.value = result.queue
      syncAccountSelfIdentity()
    } else if (result.ended) {
      handleKeptProfileEnded(result.ended)
    } else if (result.unavailable) {
      // A test whose terminal lacks the profile: kept, read again after it.
      keptQueueState.value = null
      syncAccountSelfIdentity()
    } else if (result.gone) {
      handleKeptProfile(null)
    }
  } finally {
    activeAccountControllers.delete(controller)
  }
}

async function refreshLoggedInPlayerQueue() {
  const serial = queueLoadSerial
  if (!playerAccount.value) {
    await refreshKeptQueue()
    return
  }
  const controller = new AbortController()
  activeAccountControllers.add(controller)
  try {
    const request = playerVenueRequestFor(playerVenue.value)
    const response = await request(`${PLAYER_ACCOUNT_API_URL}/queue`, {
      credentials: 'include',
      cache: 'no-store',
      headers: { Accept: 'application/json' },
      signal: controller.signal
    })
    if (serial !== queueLoadSerial) return
    if (response.status === 401) {
      handlePlayerAccountSession(null)
      return
    }
    if (!response.ok) return
    const state = await response.json()
    if (serial === queueLoadSerial) handlePlayerAccountQueueState(state)
  } catch {
    // The public queue remains usable if the optional account refresh fails.
  } finally {
    activeAccountControllers.delete(controller)
  }
}

async function refreshLoggedInPlayerSession() {
  const serial = queueLoadSerial
  if (playerAccountBindingToken.value) return
  const controller = new AbortController()
  activeAccountControllers.add(controller)
  try {
    const request = playerVenueRequestFor(playerVenue.value)
    const response = await request(PLAYER_ACCOUNT_API_URL, {
      credentials: 'include',
      cache: 'no-store',
      headers: { Accept: 'application/json' },
      signal: controller.signal
    })
    if (serial !== queueLoadSerial) return
    if (response.status === 401) {
      await refreshKeptProfile()
      return
    }
    if (!response.ok) return
    const payload = await response.json()
    if (serial !== queueLoadSerial || !payload?.account) return
    handlePlayerAccountSession(payload.account)
    await refreshLoggedInPlayerQueue()
  } catch {
    // Account detection is best effort and must never block queue status.
  } finally {
    activeAccountControllers.delete(controller)
    if (serial === queueLoadSerial) playerAccountSessionReady.value = true
  }
}

// Nobody is signed in: the profile this browser keeps, if any, or why it no longer does.
async function refreshKeptProfile() {
  const serial = queueLoadSerial
  const controller = new AbortController()
  activeAccountControllers.add(controller)
  try {
    const result = await readKeptProfile(playerVenueRequestFor(playerVenue.value), { signal: controller.signal })
    if (serial !== queueLoadSerial) return
    if (result?.kept) handleKeptProfile(result.kept)
    else if (result?.ended) handleKeptProfileEnded(result.ended)
    else if (result && !result.unavailable && !result.failed) handleKeptProfile(null)
  } finally {
    activeAccountControllers.delete(controller)
  }
}

function openPlayerAccount(focusRegistrationId = '') {
  playerAccountFocusRegistrationId.value = focusRegistrationId || ''
  playerAccountDialogVisible.value = true
}

function closePlayerAccount() {
  playerAccountDialogVisible.value = false
  playerAccountFocusRegistrationId.value = ''
  if (playerAccountBindingToken.value) {
    playerAccountBindingToken.value = ''
    const url = new URL(window.location.href)
    url.searchParams.delete('account_binding')
    window.history.replaceState({}, '', `${url.pathname}${url.search}${url.hash}`)
  }
}

function handlePlayerAccountBound() {
  playerAccountBindingToken.value = ''
  const url = new URL(window.location.href)
  url.searchParams.delete('account_binding')
  window.history.replaceState({}, '', `${url.pathname}${url.search}${url.hash}`)
}

async function fetchLogs(targetQueueId, before = null, limit = 50, registrationId = null) {
  const url = new URL(QUEUE_LOG_API_URL, window.location.href)
  if (targetQueueId) url.searchParams.set('queue_id', targetQueueId)
  url.searchParams.set('limit', String(limit))
  if (before) url.searchParams.set('before', String(before))
  if (registrationId) url.searchParams.set('registration_id', registrationId)
  const controller = new AbortController()
  activeLogControllers.add(controller)
  const timeout = window.setTimeout(() => controller.abort(), 5000)
  try {
    const request = playerVenueRequestFor(playerVenue.value)
    const response = await fetchApiResponse(url, {
      cache: 'no-store',
      headers: { Accept: 'application/json' },
      signal: controller.signal
    }, request)
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    const data = await response.json()
    return {
      logs: Array.isArray(data?.logs) ? data.logs.map(normalizeLogEvent) : [],
      nextCursor: toNonNegativeInteger(data?.next_cursor),
      queueId: data?.queue_id ?? targetQueueId
    }
  } finally {
    window.clearTimeout(timeout)
    activeLogControllers.delete(controller)
  }
}

async function loadCurrentLogs(reset = true, background = false) {
  if (!queueId.value || logsLoading.value || logsLoadingMore.value) return
  const requestedQueueId = queueId.value
  const mine = ++logRead
  if (!reset) logsLoadingMore.value = true
  else if (!background) logsLoading.value = true
  logsError.value = false
  try {
    const result = await fetchLogs(
      requestedQueueId,
      reset ? null : currentLogsNextCursor.value
    )
    if (mine !== logRead || requestedQueueId !== queueId.value) return
    const page = background ? refreshLogPages(currentLogs.value, currentLogsNextCursor.value, result) : result
    currentLogs.value = reset
      ? page.logs
      : [...currentLogs.value, ...page.logs.filter((event) => (
        !currentLogs.value.some((existing) => existing.eventId === event.eventId)
      ))]
    currentLogsQueueId.value = requestedQueueId
    currentLogsNextCursor.value = page.nextCursor
  } catch {
    if (mine === logRead && (!background || !currentLogs.value.length)) logsError.value = true
  } finally {
    if (mine === logRead) {
      logsLoading.value = false
      logsLoadingMore.value = false
    }
  }
}

// The queue right after one entry (GET /api/queue-logs/<event_id>, its layout): null where the
// server has none (an entry of an older terminal).
async function fetchLogEntryLayout(event, targetQueueId) {
  if (!event?.eventId) throw new Error('日志编号无效')
  const url = new URL(QUEUE_LOG_API_URL, window.location.href)
  url.pathname = `${url.pathname.replace(/\/+$/, '')}/${encodeURIComponent(event.eventId)}`
  if (targetQueueId) url.searchParams.set('queue_id', targetQueueId)
  const controller = new AbortController()
  activeLogControllers.add(controller)
  const timeout = window.setTimeout(() => controller.abort(), 5000)
  try {
    const request = playerVenueRequestFor(playerVenue.value)
    const response = await fetchApiResponse(url, {
      cache: 'no-store',
      headers: { Accept: 'application/json' },
      signal: controller.signal
    }, request)
    if (!response.ok) throw new Error(`HTTP ${response.status}`)
    const data = await response.json()
    return data?.log?.layout ?? null
  } finally {
    window.clearTimeout(timeout)
    activeLogControllers.delete(controller)
  }
}

// A row of 操作日志 or of 查看日志 opens its entry over the page.
function openLogEntry(event, targetQueueId) {
  openedLogEntry.value = { event, queueId: targetQueueId || queueId.value }
}

function closeLogEntry() {
  openedLogEntry.value = null
}

function loadOpenedLogEntry(event) {
  return fetchLogEntryLayout(event, openedLogEntry.value?.queueId)
}

// The last entries of one registration's log, for the log rows of its menu (我的排队 and another
// player's details), read when the menu opens.
const menuLogState = ref({ id: '', events: [] })
let menuLogRead = 0

async function loadMenuLogs(registrationId) {
  if (!registrationId || !queueId.value) return
  const mine = ++menuLogRead
  try {
    const result = await fetchLogs(queueId.value, null, 50, registrationId)
    if (mine !== menuLogRead) return
    menuLogState.value = { id: registrationId, events: result.logs.filter((event) => concernsRegistration(event, registrationId)) }
  } catch {
    if (mine === menuLogRead && menuLogState.value.id !== registrationId) menuLogState.value = { id: registrationId, events: [] }
  }
}

function menuLogRowsFor(registrationId) {
  if (!registrationId || menuLogState.value.id !== registrationId) return []
  return menuLogRows(nestLogEvents(menuLogState.value.events).map(({ event }) => ({
    title: event.title,
    clock: logClockText(event.occurredAt),
    icon: logEntryIconName(event),
    time: parseDate(event.occurredAt)?.getTime() ?? null
  })))
}

const ownMenuLogRows = computed(() => menuLogRowsFor(ownDetail.value?.registration?.registrationId))
const detailMenuLogRows = computed(() => (
  selectedDetail.value?.kind === 'registration' ? menuLogRowsFor(selectedDetail.value.registration.registrationId) : []
))

// Opens the log of the registration whose details are open, in the same details.
function openRegistrationLog() {
  const detail = selectedDetail.value
  if (detail?.kind !== 'registration' || !detail.registration.registrationId) return
  resetDetailAction()
  selectedDetail.value = {
    kind: 'registrationLog',
    title: registrationLogTitle(detail.registration.displayId),
    machine: detail.machine,
    registration: detail.registration
  }
  registrationLogs.value = []
  registrationLogsCursor.value = null
  loadRegistrationLogs(true)
}

async function loadRegistrationLogs(reset = true) {
  const detail = selectedDetail.value
  if (detail?.kind !== 'registrationLog' || (!reset && registrationLogsLoading.value)) return
  const mine = ++registrationLogRead
  const registrationId = detail.registration.registrationId
  registrationLogsLoading.value = true
  registrationLogsError.value = false
  try {
    const result = await fetchLogs(
      queueId.value,
      reset ? null : registrationLogsCursor.value,
      50,
      registrationId
    )
    if (mine !== registrationLogRead || selectedDetail.value !== detail) return
    // Servers before registration_id return the whole page.
    const own = result.logs.filter((event) => concernsRegistration(event, registrationId))
    registrationLogs.value = reset
      ? own
      : [...registrationLogs.value, ...own.filter((event) => (
        !registrationLogs.value.some((existing) => existing.eventId === event.eventId)
      ))]
    registrationLogsCursor.value = result.nextCursor
  } catch {
    if (mine === registrationLogRead && selectedDetail.value === detail) registrationLogsError.value = true
  } finally {
    if (mine === registrationLogRead) registrationLogsLoading.value = false
  }
}

// 返回: back to the details of the registration, as the terminal goes back to its menu.
function closeRegistrationLog() {
  const detail = selectedDetail.value
  if (detail?.kind !== 'registrationLog') return
  const location = registrationLocations.value.find(({ registration }) => (
    registration.registrationId === detail.registration.registrationId
  ))
  if (!location) {
    selectedDetail.value = null
    return
  }
  openRegistration(
    location.machine,
    location.registration,
    location.label,
    location.kind === 'PLAYING' ? null : location.estimate,
    location.kind !== 'PLAYING' && location.estimateUncertain,
    location.registrations,
    location.commonPlayPreview,
    location.kind === 'PLAYING'
  )
}

async function refreshMarkedSelfLogs() {
  const serial = queueLoadSerial
  if (selfProfile.value && !accountSelfIdentity.value) {
    markedSelfLogs.value = []
    return
  }
  const identity = accountSelfIdentity.value || markedSelf.value
  if (!identity?.queueId) {
    markedSelfLogs.value = []
    return
  }
  try {
    const result = await fetchLogs(identity.queueId, null, 100)
    const trackedQueueId = accountSelfIdentity.value?.queueId || markedSelf.value?.queueId
    if (serial === queueLoadSerial && trackedQueueId === identity.queueId) {
      markedSelfLogs.value = result.logs
    }
  } catch {
    if (serial === queueLoadSerial) markedSelfLogs.value = []
  }
}

function switchView(view) {
  activeView.value = view
  if (view === 'logs') loadCurrentLogs(true)
}

function selectMachineGroup(groupId) {
  if (configuredMachineGroups.value.some((group) => group.id === groupId)) {
    activeMachineGroupId.value = groupId
  }
}

function showMachineGroup(machine) {
  if (machine?.groupId) selectMachineGroup(machine.groupId)
}

function selfStorageKey() {
  return playerVenue.value ? `${SELF_STORAGE_KEY}:${playerVenue.value.key}` : SELF_STORAGE_KEY
}

function restoreMarkedSelf() {
  try {
    const storageKey = selfStorageKey()
    const stored = window.localStorage.getItem(storageKey)
    const migrate = !stored && playerVenueDirectory.value?.venues.length === 1
    const parsed = JSON.parse(stored ?? (migrate ? window.localStorage.getItem(SELF_STORAGE_KEY) : null))
    if (
      parsed && typeof parsed.queueId === 'string' &&
      typeof parsed.registrationId === 'string' && typeof parsed.displayId === 'string'
    ) {
      persistMarkedSelf(parsed)
      if (migrate && selfStorageAvailable.value) window.localStorage.removeItem(SELF_STORAGE_KEY)
    }
  } catch {
    selfStorageAvailable.value = false
    try {
      window.localStorage.removeItem(selfStorageKey())
    } catch {
      // Some browsers disable local storage entirely. The mark can still work for this page view.
    }
  }
}

function requestMarkAsSelf(registration) {
  if (selfProfile.value) return
  if (!registration.registrationId || !queueId.value) return
  const nextIdentity = {
    queueId: queueId.value,
    registrationId: registration.registrationId,
    registrationIds: [
      registration.registrationId,
      ...knownSelfRegistrationIds()
    ],
    displayId: registration.displayId,
    qqNumber: normalizeQqNumber(registration.qqNumber),
    markedAt: Date.now(),
    machineId: selectedDetail.value?.machine?.id || null
  }
  if (
    markedSelf.value &&
    !isSameMarkedPlayer(markedSelf.value, nextIdentity)
  ) {
    pendingSelfRegistration.value = nextIdentity
    selectedDetail.value = null
    return
  }
  saveMarkedSelf(nextIdentity)
  showMachineGroup(selectedDetail.value?.machine)
  selectedDetail.value = null
}

function confirmReplaceMarkedSelf() {
  if (pendingSelfRegistration.value) {
    saveMarkedSelf(pendingSelfRegistration.value)
    showMachineGroup(machines.value.find((machine) => (
      machine.id === pendingSelfRegistration.value.machineId
    )))
  }
  pendingSelfRegistration.value = null
}

function saveMarkedSelf(identity) {
  persistMarkedSelf(identity)
  refreshMarkedSelfLogs()
}

function persistMarkedSelf(identity) {
  const normalizedIdentity = normalizeMarkedSelfIdentity(identity)
  markedSelf.value = normalizedIdentity
  // A mark of a test sync is gone with it; the one kept in the browser is the venue's.
  if (testData.value) return
  try {
    window.localStorage.setItem(selfStorageKey(), JSON.stringify(normalizedIdentity))
    selfStorageAvailable.value = true
  } catch {
    selfStorageAvailable.value = false
  }
}

function normalizeMarkedSelfIdentity(identity) {
  const registrationIds = [...new Set([
    identity?.registrationId,
    ...(Array.isArray(identity?.registrationIds) ? identity.registrationIds : [])
  ].filter((registrationId) => typeof registrationId === 'string' && registrationId))]
    .slice(0, MAX_SELF_REGISTRATION_HISTORY)
  return {
    ...identity,
    qqNumber: normalizeQqNumber(identity?.qqNumber),
    registrationIds
  }
}

function isSameMarkedPlayer(first, second) {
  const firstQqNumber = normalizeQqNumber(first?.qqNumber)
  const secondQqNumber = normalizeQqNumber(second?.qqNumber)
  if (firstQqNumber && secondQqNumber) return firstQqNumber === secondQqNumber
  return normalizePlayerNickname(first?.displayId) === normalizePlayerNickname(second?.displayId)
}

// The registrations of the account, or of the kept profile: they are 我的排队. Only an account's
// can be operated (accountQueueRegistrationFor).
function accountRegistrationIds() {
  const state = playerAccount.value ? playerAccountQueueState.value : keptQueueState.value
  return Array.isArray(state?.registrations)
    ? state.registrations
      .map((registration) => registration.registration_id)
      .filter((registrationId) => typeof registrationId === 'string' && registrationId)
    : []
}

function knownSelfRegistrationIds(identity = accountSelfIdentity.value || markedSelf.value) {
  const accountIds = accountRegistrationIds()
  if (selfProfile.value) return [...new Set(accountIds)]
  if (!identity) return [...new Set(accountIds)]
  return [...new Set([
    ...accountIds,
    ...normalizeMarkedSelfIdentity(identity).registrationIds
  ])]
}

function normalizePlayerNickname(value) {
  return String(value || '').trim().normalize('NFC').toLocaleLowerCase('zh-CN')
}

function reconcileSelectedDetail() {
  const detail = selectedDetail.value
  if (!detail) return
  // The log stays as loaded; 返回 finds the registration again.
  if (detail.kind === 'registrationLog') return

  if (detail.kind === 'pairedPreview') {
    // The explanation stays open only while the entry it explains is still shown.
    const machine = machines.value.find(({ id }) => id === detail.machine.id)
    const preview = machine?.waitingPositions
      .flatMap((position) => position.pairedPreviews || [])
      .find(({ registrationId }) => registrationId === detail.registration.registrationId)
    if (!machine || !preview) {
      selectedDetail.value = null
      return
    }
    openPairedPreview(machine, preview)
    return
  }

  if (detail.kind === 'machine') {
    const machine = machines.value.find(({ stableId }) => stableId === detail.machine.stableId)
    if (!machine) {
      selectedDetail.value = null
      return
    }
    openMachineDetails(machine)
    return
  }

  if (detail.kind === 'registration') {
    const location = registrationLocations.value.find(({ registration }) => (
      registration.registrationId && registration.registrationId === detail.registration.registrationId
    ))
    if (!location) {
      selectedDetail.value = null
      return
    }
    openRegistration(
      location.machine,
      location.registration,
      location.label,
      location.kind === 'PLAYING' ? null : location.estimate,
      location.kind !== 'PLAYING' && location.estimateUncertain,
      location.registrations,
      location.commonPlayPreview,
      location.kind === 'PLAYING',
      true
    )
    return
  }

  const machine = machines.value.find(({ id }) => id === detail.machine.id)
  const position = detail.isPlaying
    ? null
    : machine?.waitingPositions.find(({ positionId }) => positionId === detail.positionId)
  if (!machine || (detail.isPlaying ? machine.playing.length === 0 : !position)) {
    selectedDetail.value = null
    return
  }
  openPosition(machine, position)
}

function reconcileMarkedSelfIdentity() {
  if (selfProfile.value) return
  const identity = markedSelf.value
  const location = markedSelfResolution.value.location
  if (!identity || !location?.registration.registrationId || !queueId.value) return

  const registration = location.registration
  if (
    identity.queueId === queueId.value &&
    identity.registrationId === registration.registrationId &&
    identity.displayId === registration.displayId &&
    normalizeQqNumber(identity.qqNumber) === registration.qqNumber
  ) return

  persistMarkedSelf({
    ...identity,
    queueId: queueId.value,
    registrationId: registration.registrationId,
    registrationIds: [registration.registrationId, ...knownSelfRegistrationIds(identity)],
    displayId: registration.displayId,
    qqNumber: registration.qqNumber,
    lastMatchedAt: Date.now()
  })
}

function clearMarkedSelf() {
  markedSelf.value = null
  markedSelfLogs.value = []
  pendingSelfRegistration.value = null
  if (testData.value) return
  try {
    window.localStorage.removeItem(selfStorageKey())
  } catch {
    selfStorageAvailable.value = false
  }
}

function isMarkedRegistration(registration) {
  if (accountRegistrationIds().includes(registration.registrationId)) return true
  return Boolean(markedSelfLocation.value?.registration.registrationId &&
    markedSelfLocation.value.registration.registrationId === registration.registrationId)
}

function isAccountRegistration(registration) {
  return accountRegistrationIds().includes(registration.registrationId)
}

function machineGroupName(machine) {
  return queueMachineGroupName(machineGroups.value, machine)
}

function playingLabel(machine) {
  return queuePlayingLabel(machine, terminalOnline.value, currentTime.value)
}

function playingOvertime(machine) {
  return queuePlayingOvertime(machine, terminalOnline.value, currentTime.value)
}

// For every registration that lets others pass over it: whether that is only allowed, about to
// happen or happening now, read from the other registrations' passing_over.
const soloPassStates = computed(() => soloPassStatesByRegistrationId(machines.value))

const registrationNamesById = computed(() => queueRegistrationNamesById(machines.value))

// The small line of a waiting registration at [machine] that will pass over registrations that
// play alone: 将越过“小王”, in place of its play preference. Null otherwise.
function registrationPassingText(registration, machine) {
  return queueRegistrationPassingText(registration, machine, registrationNamesById.value)
}

// The sentence of the registration's menu about passing, in three parts. Where to cancel it is
// told only to the player of that registration, who can act on it (usability U10).
function detailSoloPassParts(detail) {
  if (!detail || detail.kind !== 'registration') return null
  return soloPassStatusParts(soloPassStates.value[detail.registration.registrationId], {
    tellsHowToCancel: Boolean(accountQueueRegistrationFor(detail.registration)),
    fixedPair: detail.registration.fixedPair === true
  })
}

// Where the page shows each of the player's own registrations: the account dialog names its
// position and time as the page does, including the renumbering around previews of the other
// machine (website review W4).
const queuePagePlaces = computed(() => (
  queuePagePlacesOf(machines.value, registrationLocations.value, accountRegistrationIds())
))

// Every registration the page shows, for 与朋友共同游玩 (the other registrations that wait at the
// same machine, each with its position as the page names it) and 修改登记昵称 (the nicknames in
// use) in the two action panels; see `pageRegistrations` in queueActionAvailability.js. The
// account's own queue API lists only the player's registrations.
const queuePageRegistrations = computed(() => queuePageRegistrationsOf(registrationLocations.value))

// The name of the other registration of the fixed pair of [registration] (a registration of the
// public queue), or null: the account's own queue API names only the player's registration.
function fixedPartnerName(registration) {
  return queueFixedPartnerName(registrationLocations.value, registration)
}

// Where the other machine of a pair shows the preview of the registration with
// [registrationId], such as B1; null when no machine shows one. Named as the terminal names it
// (maintainer, 2026-11-25: "合理引用位置编号").
function pairedPreviewPosition(registrationId) {
  return queuePairedPreviewPosition(machines.value, registrationId)
}

function registrationLabel(registration, machine = null) {
  return queueRegistrationLabel(registration, machine, machines.value, registrationNamesById.value)
}

// Registration tiles follow the terminal's rule (usability U5): a tile is as wide as the longer
// of its two lines, the nickname counted up to six characters, so that a nickname of up to six
// characters never ends in an ellipsis and the small line is shown in full. Tiles that do not
// fit side by side in their position take a row each (see .queue-registration-grid).
const TILE_FONT_FAMILY = '-apple-system, BlinkMacSystemFont, "Segoe UI", "Noto Sans SC", sans-serif'
const TILE_NICKNAME_FONT = `570 14px ${TILE_FONT_FAMILY}`
// The small line is set at 570 where it is coloured; measured at that weight in every case.
const TILE_SMALL_LINE_FONT = `570 10px ${TILE_FONT_FAMILY}`
// Padding 10 on the left, 28 on the right for the arrow, and the border; 10 on the right for a
// preview without an arrow.
const TILE_HORIZONTAL_SPACE = 40
const TILE_WITHOUT_ARROW_HORIZONTAL_SPACE = 22
const TILE_MIN_WIDTH = 96
const TILE_NICKNAME_CHARACTERS = 6
const tileTextWidths = new Map()
let tileMeasureContext

function tileTextWidth(text, font) {
  const key = `${font}|${text}`
  if (tileTextWidths.has(key)) return tileTextWidths.get(key)
  if (tileMeasureContext === undefined) {
    tileMeasureContext = typeof document === 'undefined'
      ? null
      : document.createElement('canvas').getContext('2d')
  }
  let width = Array.from(text).length * (font === TILE_NICKNAME_FONT ? 14 : 10)
  if (tileMeasureContext) {
    tileMeasureContext.font = font
    width = Math.ceil(tileMeasureContext.measureText(text).width)
  }
  if (tileTextWidths.size > 2000) tileTextWidths.clear()
  tileTextWidths.set(key, width)
  return width
}

// The width a tile asks for, as the CSS value of --tile-width.
function registrationTileWidth(nickname, smallLine, horizontalSpace = TILE_HORIZONTAL_SPACE) {
  const shownNickname = Array.from(String(nickname || ''))
    .slice(0, TILE_NICKNAME_CHARACTERS)
    .join('')
  const textWidth = Math.max(
    tileTextWidth(shownNickname, TILE_NICKNAME_FONT),
    tileTextWidth(String(smallLine || ''), TILE_SMALL_LINE_FONT)
  )
  return `${Math.max(TILE_MIN_WIDTH, textWidth + horizontalSpace + 1)}px`
}

// What the estimate of a waiting position reads of the page (queueSnapshot.js).
function queueEstimateState() {
  return { snapshotStale: snapshotStale.value, terminalOnline: terminalOnline.value }
}

// Why a waiting position shows no estimate at the moment, or null when it shows one.
function positionEstimateUnavailableText(minutes, registrations = [], machine = null) {
  return queuePositionEstimateUnavailableText(minutes, registrations, machine, queueEstimateState())
}

// [uncertain] is the terminal's mark that the estimate may be inaccurate; it then reads as the
// earliest time.
function positionEstimateText(minutes, registrations = [], machine = null, uncertain = false) {
  return queuePositionEstimateText(minutes, registrations, machine, uncertain, queueEstimateState())
}

// Why a position plays earlier than one ahead of it, as the terminal says it (earlierThanAheadNote):
// a registration ahead is sure to be arranged to the other machine, or one of the other machine is
// about to arrive here, while the page still shows the order as it stands (review X-B1,
// 2026-11-28). Every such case is told (maintainer, 2026-11-28: “只要非寻常情况都按格式标明”):
// only moves between the two machines of a pair can put a later position ahead in time.
function earlierThanAheadNote(detail) {
  if (!detail || detail.isPlaying) return null
  const machine = detail.machine
  const keys = detail.kind === 'position'
    ? (detail.registrations || []).map((registration) => registration.registrationId)
    : [detail.registration?.registrationId]
  if (keys.some((key) => !key)) return null
  const minutes = detail.kind === 'position' ? detail.estimate : detail.estimatedWaitMinutes
  const registrations = detail.kind === 'position' ? detail.registrations : detail.locationRegistrations
  if (minutes === null || minutes === undefined) return null
  if (positionEstimateUnavailableText(minutes, registrations, machine) !== null) return null
  const positions = machine?.waitingPositions || []
  const index = positions.findIndex((position) => (
    position.registrations.some((registration) => keys.includes(registration.registrationId))
  ))
  if (index <= 0) return null
  const ahead = positions.slice(0, index)
  if (!ahead.some((position) => (position.estimatedWaitMinutes ?? -1) > minutes)) return null
  return detail.kind === 'position'
    ? '受系统在两台机台之间安排登记的影响，这个位置预计早于前方的部分位置游玩。'
    : '受系统在两台机台之间安排登记的影响，这份登记预计早于前方的部分登记游玩。'
}

// Whether the estimate shown is one marked as possibly inaccurate. A detail view then adds
// PAIRED_QUEUE_UNCERTAIN_ESTIMATE_NOTE once; list cells leave the note out.
function positionEstimateUncertain(minutes, registrations = [], machine = null, uncertain = false) {
  return queuePositionEstimateUncertain(minutes, registrations, machine, uncertain, queueEstimateState())
}

// The earlier time for when the pending online registrations ahead do not check in, for a
// whole position: only when every registration of it would play earlier.
function positionOnlineMissingNote(detail) {
  if (detail.isPlaying) return null
  if (positionEstimateUnavailableText(detail.estimate, detail.registrations, detail.machine) !== null) return null
  const minutes = (detail.registrations || []).map((registration) => registration.waitMinutesIfOnlineMissing)
  if (!minutes.length || minutes.some((value) => value === null || value === undefined)) return null
  return onlineMissingWaitNote('这个位置', Math.min(...minutes))
}

// The same for one registration.
function registrationOnlineMissingNote(detail) {
  if (positionEstimateUnavailableText(detail.estimatedWaitMinutes, detail.locationRegistrations, detail.machine) !== null) return null
  return onlineMissingWaitNote('这份登记', detail.registration?.waitMinutesIfOnlineMissing)
}

function fullTimeText(value, fallback = '尚无记录') {
  const date = parseDate(value)
  if (!date) return fallback
  return date.toLocaleString('zh-CN', {
    month: 'numeric',
    day: 'numeric',
    hour: '2-digit',
    minute: '2-digit',
    hour12: false
  })
}

function openPosition(machine, position = null) {
  const isPlaying = position === null
  const registrations = isPlaying ? machine.playing : position.registrations
  if (!registrations.length) return
  selectedDetail.value = {
    kind: 'position',
    title: isPlaying ? `游玩位置 ${machine.id}` : positionLabel(machine, position, position.index),
    machine,
    registrations,
    isPlaying,
    estimate: isPlaying ? null : position.estimatedWaitMinutes,
    estimateUncertain: !isPlaying && position.estimatedWaitUncertain === true,
    estimateUpper: isPlaying ? null : position.estimatedWaitUpperMinutes ?? null,
    playingText: isPlaying ? playingLabel(machine) : null,
    positionId: isPlaying ? null : position.positionId,
    commonPlayPreview: isPlaying ? null : position.commonPlayPreview
  }
}

function openMachineDetails(machine) {
  selectedDetail.value = {
    kind: 'machine',
    title: machine.name,
    machine
  }
}

function openPairedPreview(machine, preview) {
  if (!preview) return
  selectedDetail.value = {
    kind: 'pairedPreview',
    // The nickname, as the details of any registration (approved mockup, 2026-11-28).
    title: preview.displayId,
    machine,
    registration: preview
  }
}

// A machine by its configured name (备注·机台 B), as the terminal names the machines in these
// sentences and as the account dialog does; the registration tiles keep the short 机台 B.
function machineNameById(machineId) {
  return machines.value.find((machine) => machine.id === machineId)?.name || `机台 ${machineId}`
}

// What the details of a preview tell, as the terminal's dialog does: the position the
// registration holds at its machine and the one it may go to, with their waits where they agree
// with the preview, when the move may happen, and the bar up to that moment.
function pairedPreviewDetail(detail) {
  const registration = detail.registration
  const previewMachineName = detail.machine.name
  const previewPosition = pairedPreviewPosition(registration.registrationId)
  const location = registrationLocations.value.find((entry) => (
    entry.kind === 'WAITING' && entry.registration.registrationId === registration.registrationId
  )) ?? null
  const shownAt = detail.machine.waitingPositions.find((position) => (
    (position.pairedPreviews || []).some((preview) => preview.registrationId === registration.registrationId)
  ))
  const partner = shownAt?.registrations?.[0] ?? null
  const waits = pairedQueuePreviewWaits(
    registration.estimatedWaitHereMinutes === null || registration.estimatedWaitHereMinutes === undefined
      ? null
      : { minutes: registration.estimatedWaitHereMinutes, uncertain: registration.estimatedWaitHereUncertain },
    location && location.estimate !== null && location.estimate !== undefined
      ? { minutes: location.estimate, uncertain: location.estimateUncertain }
      : null
  )
  // The terminal sends the earliest moment once it has timed the preview, and none while it
  // holds the count; the preview started the lead time before that moment.
  const announced = registration.pairedArrangementAnnounced === true
  const notBefore = announced ? registration.pairedArrangementNotBefore : null
  const timed = typeof notBefore === 'number' && Number.isFinite(notBefore)
  const startedAt = timed ? notBefore - PAIRED_QUEUE_LEAD_MINUTES * 60000 : null
  return {
    intro: pairedQueuePreviewIntro({
      homeMachineName: machineNameById(registration.homeMachineId),
      previewMachineName
    }),
    location,
    homePosition: location?.label ?? null,
    homeLines: [machineNameById(registration.homeMachineId), waits.home].filter(Boolean),
    destinationPosition: previewPosition ? `位置 ${previewPosition}` : null,
    destinationLines: [
      previewMachineName,
      waits.destination,
      partner ? pairedQueuePreviewPartnerLine(partner.displayId) : null
    ].filter(Boolean),
    moveSentence: pairedQueuePreviewMoveSentence({
      previewPosition: previewPosition ?? '',
      notBeforeMillis: timed ? notBefore : null,
      nowMillis: currentTime.value,
      paused: announced && !timed
    }),
    // No bar while the count is held (the page does not know where it stopped; the terminal
    // shows it standing still); empty before the preview is timed.
    progress: timed
      ? pairedQueuePreviewProgress(startedAt, notBefore, currentTime.value)
      : (announced ? null : 0),
    startLabel: pairedQueuePreviewStartLabel(startedAt),
    endLabel: timed ? pairedQueueClockTime(notBefore) : null,
    footnote: pairedQueuePreviewFootnote(previewMachineName)
  }
}

const selectedPairedPreview = computed(() => (
  selectedDetail.value?.kind === 'pairedPreview' ? pairedPreviewDetail(selectedDetail.value) : null
))

// 查看这份登记: the details of the registration itself, at its own machine.
function openPairedPreviewRegistration() {
  const location = selectedPairedPreview.value?.location
  if (!location) return
  if (isOwnLocation(location.registration)) {
    closeDetail()
    openOwnRegistration()
    return
  }
  showMachineGroup(location.machine)
  openRegistration(
    location.machine,
    location.registration,
    location.label,
    location.estimate,
    location.estimateUncertain,
    location.registrations,
    location.commonPlayPreview,
    false
  )
}

// What the detail of a registration says while a preview at the other machine announces a
// move. The player's own registration says the same inside its status line instead.
function detailArrangementSentence(detail) {
  if (!detail || detail.kind !== 'registration' || detail.isPlaying) return ''
  if (!registrationIsAnnounced(detail.registration, detail.machine)) return ''
  if (accountPairedQueueStatusParts(accountQueueRegistrationFor(detail.registration))) return ''
  return pairedQueueAnnouncementSentence({
    pairedMachineName: machineNameById(detail.machine.pairedMachineId),
    notBeforeMillis: detail.registration.pairedArrangementNotBefore,
    nowMillis: currentTime.value,
    previewPosition: pairedPreviewPosition(detail.registration.registrationId)
  })
}

function resetDetailAction() {
  detailActionMode.value = null
  detailActionTargetMachineId.value = ''
  detailActionPreference.value = 'SOLO'
  detailActionError.value = ''
  detailActionNotice.value = ''
}

function accountQueueRegistrationFor(registration) {
  if (!registration?.registrationId) return null
  return playerAccountQueueState.value?.registrations?.find((candidate) => (
    candidate.registration_id === registration.registrationId
  )) || null
}

// The name of the machine that forms a pair with the registration's machine, if there is one.
function accountPairedMachineName(registration) {
  const pairedMachineId = registration?.paired_machine_id
  if (!pairedMachineId) return null
  return playerAccountQueueState.value?.queue?.machines?.find((machine) => (
    machine.id === pairedMachineId
  ))?.name || null
}

// One small line on the player's own registration whose tick box is on: what the system may
// do with it, and where the box can be cleared again. It also says so while the system leaves
// the registration at its own machine until it has played a round.
function accountPairedQueueStatusParts(registration) {
  if (!registration?.also_queues_at_paired_machine) return null
  const pairedMachineName = accountPairedMachineName(registration)
  if (!pairedMachineName) return null
  return pairedQueueStatusParts({
    pairedMachineName,
    skipsThisRound: registration.skips_paired_machine_this_round === true,
    announced: registration.paired_arrangement_announced === true,
    notBeforeMillis: registration.paired_arrangement_not_before ?? null,
    nowMillis: currentTime.value,
    previewPosition: pairedPreviewPosition(registration.registration_id)
  })
}

function detailActionPrompt(registration, mode) {
  if (!registration) return null
  const postponement = postponeConfirmation(registration, mode)
  if (postponement) return postponement
  if (mode === 'leave') return leaveConfirmation(registration)
  return null
}

function detailTransferPrompt(registration) {
  const target = playerAccountQueueState.value?.queue?.machines?.find((machine) => (
    machine.id === detailActionTargetMachineId.value
  ))
  if (!target) return null
  // The tick box is on: say what a transfer by hand means for it.
  const pairedMachineName = registration.also_queues_at_paired_machine
    ? accountPairedMachineName(registration)
    : null
  return transferConfirmation(
    registration,
    target,
    pairedMachineName
      ? pairedQueueTransferNotice({
          displayId: registration.display_id || registration.displayId,
          sourceMachineName: registration.machine_name,
          pairedMachineName,
          destinationIsPairedMachine: target.id === registration.paired_machine_id,
          destinationMachineName: target.name
        })
      : ''
  )
}

// The time limit of a pending online registration in the detail, in the terminal's words; the
// player's own registration adds where and how to check in.
function detailCheckInLimitParts(detail) {
  return onlineCheckInLimitParts({
    restarted: hasRestartedOnlineCheckInWindow(detail.registration),
    tellsHowToCheckIn: isMarkedRegistration(detail.registration),
    signedIn: accountSessionActive.value,
    profileKept: profileKept.value,
    rule: onlineCheckIn.value,
    skippedTurns: detail.registration.temporaryAwaySkippedTurns
  })
}

// The machines of 选择要转至的机台, each with what waits there and the wait after moving, or
// the reason why it cannot take the registration.
function detailTransferRows(registration) {
  return transferChooserRows(registration, detailOtherMachines(registration), waitingPositionCounts.value)
}

// A machine row of 转至其他机台 as the terminal's (and the app's) radio row: what is there, then the
// wait after moving, without a second 后; a grey row says why without repeating the machine.
function transferRowSentence(row) {
  if (row.reason) return row.reason.replace(`${row.name} `, '').replace(/^的/, '')
  const wait = row.wait || ''
  const after = wait.endsWith('可以游玩')
    ? `，转入后${wait}`
    : (wait.startsWith('约') || /^\d/.test(wait) ? `，转入后预计等待${wait}` : '')
  return `${row.description.replace(/。$/, '')}${after}。`
}

function chooseDetailTransferTarget(row) {
  if (row.reason || detailActionSubmitting.value) return
  detailActionTargetMachineId.value = row.id
}

// Why the entry for moving machines is grey, or an empty string.
function detailTransferUnavailableReason(registration) {
  return detailActionUnavailableReason(registration, 'transfer') ||
    transferEntryUnavailableReason(registration, detailOtherMachines(registration))
}

// With only one other machine there is nothing to choose: the confirmation opens at once, as
// on the terminal. A machine that cannot take the registration says so before (website review
// W5), as the terminal's grey entry does.
function requestDetailTransfer(registration) {
  const reason = transferEntryUnavailableReason(registration, detailOtherMachines(registration))
  if (reason && !detailActionUnavailableReason(registration, 'transfer')) {
    detailActionError.value = reason
    detailActionNotice.value = ''
    return
  }
  const others = detailOtherMachines(registration)
  detailActionTargetMachineId.value = others.length === 1 ? others[0].id : ''
  requestDetailAction('transfer')
}

// Why the chosen machine cannot take the registration, should that have changed since the
// confirmation opened; the confirmation is then grey.
function detailTransferTargetReason(registration) {
  const target = playerAccountQueueState.value?.queue?.machines?.find((machine) => (
    machine.id === detailActionTargetMachineId.value
  ))
  return transferTargetUnavailableReason(registration, target)
}

function submitDetailTransfer(registration) {
  const reason = detailTransferTargetReason(registration)
  if (reason) {
    detailActionError.value = reason
    detailActionNotice.value = ''
    return
  }
  submitDetailQueueAction(registration, 'TRANSFER_MACHINE', {
    target_machine_id: detailActionTargetMachineId.value,
    expected_target_machine_stable_id: playerAccountQueueState.value?.queue?.machines?.find((machine) => (
      machine.id === detailActionTargetMachineId.value
    ))?.stable_id
  })
}

function detailAccountCsrfHeaders() {
  if (typeof document === 'undefined') return {}
  const cookie = document.cookie.split(';').map((part) => part.trim()).find((part) => (
    part.startsWith('maimai_q_session_csrf=')
  ))
  if (!cookie) return {}
  try {
    return { 'X-CSRF-Token': decodeURIComponent(cookie.slice('maimai_q_session_csrf='.length)) }
  } catch {
    return {}
  }
}

// Every command on the player's own registration runs through queueCommandChain.js, which
// carries on when the detail is closed (website review W3).
function submitDetailQueueCommands(accountRegistration, commands, pairedMachineName = null) {
  const state = playerAccountQueueState.value
  if (!accountRegistration || !state?.queue || detailActionSubmitting.value || !commands?.length) return
  const unavailableReason = detailActionUnavailableReason(
    accountRegistration,
    QUEUE_ACTION_MODE_BY_OPERATION[commands[0].operation]
  )
  if (unavailableReason) {
    detailActionError.value = unavailableReason
    detailActionNotice.value = ''
    return
  }
  detailActionError.value = ''
  detailActionNotice.value = QUEUE_COMMAND_SUBMITTED_NOTICE
  runQueueCommands({
    source: 'registration-detail',
    registration: accountRegistration,
    state,
    commands,
    pairedMachineName,
    queueOperations: capabilities.value?.queue_operations,
    accountApiUrl: PLAYER_ACCOUNT_API_URL,
    commandApiBase: QUEUE_ONLINE_COMMAND_API_BASE,
    csrfHeaders: detailAccountCsrfHeaders,
    request: playerVenueRequestFor(playerVenue.value)
  })
}

function submitDetailQueueAction(accountRegistration, operation, extra = {}) {
  submitDetailQueueCommands(accountRegistration, [{ operation, extra }])
}

// The progress line of the open detail while a command on its registration runs, also when the
// detail was opened after the command was sent.
// While a request without an answer is sent again, the line says so and why nothing else can be
// sent (website review W-L7).
const detailActionNoticeText = computed(() => {
  const run = queueCommandRun.value
  const ownRun = run && selectedDetail.value?.kind === 'registration' &&
    selectedDetail.value.registration.registrationId === run.registrationId
  if (ownRun && run.confirming) return queueCommandRunNotice()
  if (detailActionNotice.value) return detailActionNotice.value
  return ownRun ? queueCommandRunNotice() : ''
})

// The outcome of a run on the player's own registration. The banner tells it unless the account
// dialog that started it is still open and tells it there; the open detail of the registration
// shows what was applied beside what was not.
watch(queueCommandOutcome, (outcome) => {
  if (!outcome) return
  const detail = selectedDetail.value
  if (detail?.kind === 'registration' && detail.registration.registrationId === outcome.registrationId) {
    detailActionMode.value = null
    detailActionNotice.value = outcome.notice
    detailActionError.value = outcome.error
  }
  if (outcome.source !== 'account-dialog' || !playerAccountDialogVisible.value) {
    if (outcome.kind === 'error') {
      addOperationFeedback('error', outcome.title, `${outcome.notice}${outcome.error}请刷新最新状态后重新确认。`, true)
    } else if (outcome.kind === 'unknown') {
      // The command may have been carried out: the banner says how to check, with 刷新最新状态.
      addOperationFeedback('unknown', outcome.title, `${outcome.notice}${outcome.error}`, true)
    } else {
      addOperationFeedback(outcome.kind, outcome.title, outcome.notice)
    }
  }
  if (outcome.loginRequired) {
    handlePlayerAccountSession(null)
  } else {
    refreshLoggedInPlayerQueue()
  }
  loadQueue(true)
})

// The preference panel holds the play preference of the registration and, where its machine
// has a paired machine, the tick box that lets the system arrange it between the two.
function openDetailPreferenceAction(accountRegistration) {
  if (!accountRegistration) return
  detailActionPreference.value = initialPreferenceChoice(accountRegistration)
  detailActionPairedQueue.value = accountRegistration.also_queues_at_paired_machine === true
  const passingChoices = initialPassingChoices(accountRegistration)
  detailActionPassing.value = passingChoices.passing
  detailActionPairPassing.value = passingChoices.pairPassing
  requestDetailAction('preference')
}

// The tick box that lets others pass is offered inside 单人游玩 where the preference can be
// chosen and the terminal knows the choice.
function detailPassingOffered(accountRegistration) {
  return accountRegistration?.machine_capacity > 1 &&
    terminalSupportsQueueOperation(capabilities.value, 'SET_ALLOWS_PASSING')
}

// A member of a fixed pair is offered the pair's tick box where the terminal lets a fixed pair
// allow passing.
function detailPairPassingOffered(accountRegistration) {
  return accountRegistration?.fixed_pair === true && detailPassingOffered(accountRegistration) &&
    terminalSupportsFixedPairPassing(capabilities.value)
}

// A new fixed pair is asked whether it lets others pass where the terminal lets a fixed pair
// allow passing, as on the terminal's confirmation.
function detailNewPairPassingOffered(accountRegistration) {
  return detailPassingOffered(accountRegistration) &&
    terminalSupportsFixedPairPassing(capabilities.value)
}

// 与朋友共同游玩, the row under 其他方式 in 更改游玩偏好: offered where the terminal has declared the
// operation, greyed with its reason.
function detailFriendPairOffered(accountRegistration) {
  return friendPairOffered(accountRegistration, capabilities.value?.queue_operations)
}

function detailFriendPairEntry(accountRegistration) {
  return friendPairEntry(accountRegistration, queuePageRegistrations.value)
}

function requestDetailFriendPair(accountRegistration) {
  if (detailFriendPairEntry(accountRegistration).reason) return
  requestDetailAction('friend_pair')
}

function submitDetailFriendPair(accountRegistration, { partnerRegistrationId, allowsPassing }) {
  submitDetailQueueAction(accountRegistration, 'CREATE_FIXED_PAIR', {
    partner_registration_id: partnerRegistrationId,
    // Sent, ticked or not, wherever the pair's box was offered.
    ...(allowsPassing === null ? {} : { allows_passing: allowsPassing })
  })
}

// 修改登记昵称: the pencil beside the heading of the player's own registration, as on the
// terminal's registration menu.
function detailRenameOffered(detail) {
  if (!detail || detail.kind !== 'registration' || !accountSessionActive.value) return false
  return registrationRenameOffered(
    accountQueueRegistrationFor(detail.registration),
    capabilities.value?.queue_operations
  )
}

// The form opens among the registration's actions, further down in the detail.
function openDetailRename() {
  requestDetailAction('rename')
  nextTick(() => {
    document.querySelector('.queue-detail-account-actions')?.scrollIntoView({ block: 'nearest' })
  })
}

function submitDetailRename(accountRegistration, displayId) {
  submitDetailQueueAction(accountRegistration, 'RENAME_REGISTRATION', { display_id: displayId })
}

function detailPairPassingChanged(accountRegistration) {
  return fixedPairPassingChanged({
    registration: accountRegistration,
    preference: detailActionPreference.value,
    pairPassing: detailPairPassingOffered(accountRegistration) ? detailActionPairPassing.value : null
  })
}

function detailPairedQueueChanged(accountRegistration) {
  return Boolean(accountPairedMachineName(accountRegistration)) &&
    detailActionPairedQueue.value !== (accountRegistration.also_queues_at_paired_machine === true)
}

// On a machine for one player the panel holds nothing but the tick box. A member of a fixed
// pair opens the panel with neither preference chosen; until it chooses one, only a change of
// a tick box can be confirmed: the one for the two machines, or the pair's own.
function detailPreferenceChangeIsEmpty(accountRegistration) {
  if (!accountRegistration) return true
  const preferenceChosen = accountRegistration.machine_capacity > 1 &&
    Boolean(detailActionPreference.value)
  return !preferenceChosen && !detailPairedQueueChanged(accountRegistration) &&
    !detailPairPassingChanged(accountRegistration)
}

// One confirmation, up to three commands for the terminal: the play preference and the two tick
// boxes, each sent once the one before has been applied (preferenceChangeCommands).
function submitDetailPreferenceChange(accountRegistration) {
  const pairedMachineName = accountPairedMachineName(accountRegistration)
  submitDetailQueueCommands(accountRegistration, preferenceChangeCommands({
    registration: accountRegistration,
    preference: detailActionPreference.value,
    pairedTick: pairedMachineName ? detailActionPairedQueue.value : null,
    passing: detailPassingOffered(accountRegistration) ? detailActionPassing.value : null,
    pairPassing: detailPairPassingOffered(accountRegistration) ? detailActionPairPassing.value : null
  }), pairedMachineName)
}

// A member of a fixed pair that has chosen a preference releases the pair: the terminal asks a
// second question first, and so does the panel. Otherwise the change is sent at once.
function confirmDetailPreferenceChange(accountRegistration) {
  if (preferenceChangeReleasesFixedPair(accountRegistration, detailActionPreference.value)) {
    openDetailAction('release_pair')
    return
  }
  submitDetailPreferenceChange(accountRegistration)
}

function detailReleasePairPrompt(accountRegistration) {
  return releaseFixedPairConfirmation(
    accountRegistration,
    detailActionPreference.value,
    fixedPartnerName(selectedDetail.value?.registration)
  )
}

function openDetailAction(mode) {
  detailActionMode.value = mode
  detailActionError.value = ''
  detailActionNotice.value = ''
}

// Cancelling 暂缓一次, 轮空一次 or 暂时离开 takes effect at once, as on the terminal.
function cancelDetailPostponement(mode) {
  const registration = selectedDetail.value?.kind === 'registration'
    ? accountQueueRegistrationFor(selectedDetail.value.registration)
    : null
  const unavailableReason = detailActionUnavailableReason(registration, mode)
  if (unavailableReason) {
    detailActionError.value = unavailableReason
    detailActionNotice.value = ''
    return
  }
  detailActionError.value = ''
  detailActionNotice.value = ''
  submitDetailQueueAction(registration, POSTPONEMENT_CANCEL_OPERATIONS[mode], {})
}

function detailOtherMachines(registration) {
  return playerAccountQueueState.value?.queue?.machines?.filter(
    (machine) => machine.id !== registration?.machine_id
  ) || []
}

function requestDetailAction(mode) {
  const registration = selectedDetail.value?.kind === 'registration'
    ? accountQueueRegistrationFor(selectedDetail.value.registration)
    : null
  const unavailableReason = detailActionUnavailableReason(registration, mode)
  if (unavailableReason) {
    detailActionError.value = unavailableReason
    detailActionNotice.value = ''
    return
  }
  openDetailAction(mode)
}

// Why the action of this mode cannot be carried out for the registration right now; empty
// when it can.
function detailActionUnavailableReason(registration, mode) {
  const state = playerAccountQueueState.value
  return queueActionUnavailableReason({
    terminalOnline: Boolean(state?.queue?.terminal_online),
    remoteActions: Boolean(state?.queue?.remote_actions),
    registration,
    mode,
    queueOperations: capabilities.value?.queue_operations
  })
}

function openRegistration(
  machine,
  registration,
  locationLabel,
  estimatedWaitMinutes = null,
  estimateUncertain = false,
  locationRegistrations = [],
  commonPlayPreview = null,
  isPlaying = false,
  preserveAction = false
) {
  if (!preserveAction) resetDetailAction()
  // The detail of a waiting registration tells that registration's wait, which may be later
  // than the one its position shows.
  // The position's second time comes from where the page lists the registration.
  const positionUpper = isPlaying
    ? null
    : registrationLocations.value.find((location) => location.registration === registration)?.estimateUpper ?? null
  const estimate = isPlaying
    ? { minutes: estimatedWaitMinutes, uncertain: estimateUncertain === true, upper: null }
    : registrationWaitEstimate(registration, estimatedWaitMinutes, estimateUncertain, positionUpper)
  selectedDetail.value = {
    kind: 'registration',
    title: registration.displayId,
    machine,
    locationLabel,
    estimatedWaitMinutes: estimate.minutes,
    estimateUncertain: estimate.uncertain,
    estimateUpper: estimate.upper,
    locationRegistrations,
    commonPlayPreview,
    isPlaying,
    registration
  }
}

function openRegistrationFromPosition(registration) {
  const detail = selectedDetail.value
  if (!detail || detail.kind !== 'position') return
  onSiteConfirmNotice.value = null
  // The own registration is 我的排队, never a dialog over the queue (review 2026-12-05).
  if (isOwnLocation(registration)) {
    closeDetail()
    openOwnRegistration()
    return
  }
  openRegistration(
    detail.machine,
    registration,
    compactMiddleDots(detail.title).replace('·固定组合', ''),
    detail.isPlaying ? null : detail.estimate,
    !detail.isPlaying && detail.estimateUncertain,
    detail.registrations,
    detail.commonPlayPreview,
    detail.isPlaying
  )
}

function closeDetail() {
  resetDetailAction()
  selectedDetail.value = null
  playerQueueAction.value = null
  playerQueueGate.value = null
  onSiteConfirmNotice.value = null
}

// What the three texts of 我的排队 read of the page (queueSnapshot.js).
function queueSelfState() {
  return {
    location: markedSelfLocation.value,
    identity: activeSelfIdentity.value,
    markedSelf: markedSelf.value,
    terminalOnline: terminalOnline.value,
    snapshotStale: snapshotStale.value,
    onlineCheckIn: onlineCheckIn.value,
    ambiguous: markedSelfAmbiguous.value,
    accountSessionActive: accountSessionActive.value,
    profileKept: profileKept.value,
    queueId: queueId.value,
    lastEvent: markedSelfLastEvent.value,
    partnerText: markedSelfPartnerText.value
  }
}

function markedSelfStatusTitle() {
  return queueSelfStatusTitle(queueSelfState())
}

function markedSelfStatusDetail() {
  return queueSelfStatusDetail(queueSelfState())
}

function markedSelfTone() {
  return queueSelfTone(queueSelfState())
}

function logMachineLabel(event) {
  return queueLogMachineLabel(machines.value, event)
}

// The machine and source of a log row: an entry of no machine is the venue's (机厅, as the 范围 filter says).
function logRowMeta(event) {
  return `${event.machineId ? logMachineLabel(event) : '机厅'}　${operationSourceRowLabel(event.operationSource)}`
}

function logEntryMeta(event) {
  return {
    time: logEntryTimeText(event.occurredAt, currentTime.value),
    machine: event.machineId ? logMachineLabel(event) : '',
    source: operationSourceLabel(event.operationSource)
  }
}

// The player's own registrations (those of 与我有关) carry the blue outline in a log row's tiles,
// as on the queue page.
const selfLogRegistrationIds = computed(() => knownSelfRegistrationIds())

function isSelfLogSubject(subject) {
  const ids = selfLogRegistrationIds.value
  return ids.length > 0 && subject.registrationIds.some((registrationId) => ids.includes(registrationId))
}

function eventIsMarkedSelf(event) {
  const registrationIds = knownSelfRegistrationIds()
  return registrationIds.length > 0 && event.registrationIds.some((registrationId) => (
    registrationIds.includes(registrationId)
  ))
}

function createRequestId() {
  if (typeof window.crypto?.randomUUID === 'function') return window.crypto.randomUUID()
  const bytes = new Uint8Array(16)
  window.crypto.getRandomValues(bytes)
  bytes[6] = (bytes[6] & 0x0f) | 0x40
  bytes[8] = (bytes[8] & 0x3f) | 0x80
  const value = [...bytes].map((byte) => byte.toString(16).padStart(2, '0')).join('')
  return `${value.slice(0, 8)}-${value.slice(8, 12)}-${value.slice(12, 16)}-${value.slice(16, 20)}-${value.slice(20)}`
}

function normalizeOnlineMachine(source) {
  const id = String(source?.id || '').toUpperCase()
  const name = formatMiddleDots(String(source?.name || `机台 ${id}`))
  const configuration = normalizeMachineConfiguration(source, { id, name })
  const registrationCount = toNonNegativeInteger(
    source?.registration_count ?? source?.registrationCount
  ) ?? 0
  const operational = source?.operational !== false
  const available = source?.available === true && operational && registrationCount < 20
  return {
    id,
    stableId: normalizeInternalId(source?.stable_id ?? source?.stableId) ||
      machines.value.find((machine) => machine.id === id)?.stableId ||
      defaultMachineStableId(id),
    groupId: normalizeInternalId(source?.group_id ?? source?.groupId) ||
      machines.value.find((machine) => machine.id === id)?.groupId ||
      DEFAULT_MACHINE_GROUP_ID,
    name,
    configuration,
    capacity: configuration.capacity,
    operational,
    registrationCount,
    estimatedWaitMinutes: toNonNegativeInteger(
      source?.estimated_wait_minutes ?? source?.estimatedWaitMinutes
    ),
    available,
    unavailableReason: source?.unavailable_reason ?? source?.unavailableReason ??
      (!operational ? '机台已停止使用' : registrationCount >= 20 ? '登记已满' : null),
    pairedMachineId: normalizePairedMachineId(
      source?.paired_machine_id ?? source?.pairedMachineId
    )
  }
}

function normalizeOnlineGroups(data, remoteMachines) {
  const source = data?.machine_groups ?? data?.machineGroups
  const groups = []
  const seenIds = new Set()
  if (Array.isArray(source)) {
    source.forEach((group) => {
      const id = normalizeInternalId(group?.id)
      const name = String(group?.name || '').trim()
      if (id && name && !seenIds.has(id)) {
        groups.push({ id, name: name.slice(0, 12) })
        seenIds.add(id)
      }
    })
  }
  if (!groups.length) {
    return configuredMachineGroups.value.map(({ id, name }) => ({ id, name }))
  }
  const usedIds = new Set(remoteMachines.map((machine) => machine.groupId))
  return groups.filter((group) => usedIds.has(group.id))
}

function normalizeOnlineProfile(source) {
  if (!source || typeof source !== 'object') return null
  const qqNumber = normalizeQqNumber(source.qq_number ?? source.qqNumber)
  const nickname = String(source.nickname || '').trim()
  const defaultPreference = String(
    source.default_preference ?? source.defaultPreference ?? ''
  ).toUpperCase()
  if (!qqNumber || !nickname || !['SOLO', 'OPEN_TO_JOIN', 'ASK_EVERY_TIME'].includes(defaultPreference)) {
    return null
  }
  return {
    profileId: source.profile_id ?? source.profileId ?? null,
    publicPlayerId: source.public_player_id ?? source.publicPlayerId ?? null,
    nickname,
    qqNumber,
    gender: String(source.gender || 'UNDISCLOSED').toUpperCase(),
    defaultPreference,
    // Whether this profile's player has already been shown the explanation of the tick box.
    pairedQueueExplanationShown: source.paired_machine_queueing_introduced === true,
    // The same for the explanation of letting others pass.
    passingExplanationShown: source.passing_introduced === true,
    // The player's last answer to the passing tick box; the box starts from it.
    lastAllowsPassing: source.last_allows_passing === true,
    // The machine this profile joined last, by its letter, and when; the confirm page selects it
    // again, as the terminal does.
    lastJoinedMachineId: source.last_joined_machine_id || null,
    lastJoinedAt: Number(source.last_joined_at) || null,
    setupComplete: Number(source.setup_version ?? source.setupVersion ?? 0) >= 1
  }
}

async function readJsonResponse(response) {
  const data = await response.json().catch(() => null)
  if (!response.ok) {
    const error = new Error(data?.error || `服务端暂时无法处理请求（HTTP ${response.status}），请稍后重试。`)
    error.code = data?.code || null
    error.status = response.status
    throw error
  }
  return data || {}
}

function firstAvailableOnlineMachineId() {
  return onlineJoinMachineOptions.value.find((machine) => machine.available)?.id ||
    onlineJoinMachineOptions.value[0]?.id || machines.value[0]?.id || 'A'
}

function resetOnlineJoin(audience = 'OTHER') {
  onlineJoinReadSerial += 1
  activeOnlineJoinProfileController?.abort()
  activeOnlineJoinProfileController = null
  if (onlineCommandTimer) window.clearTimeout(onlineCommandTimer)
  onlineCommandTimer = null
  onlineJoinStep.value = 'LOOKUP'
  onlineJoinAudience.value = audience
  onlineJoinQq.value = ''
  onlineJoinMachineId.value = firstAvailableOnlineMachineId()
  onlineJoinProfile.value = null
  onlineJoinMachines.value = []
  onlineJoinGroups.value = []
  onlineJoinExistingRegistration.value = null
  onlineJoinPreference.value = null
  onlineJoinPairedAnswer.value = null
  onlineJoinPassingAnswer.value = null
  onlineJoinClosingWarning.value = null
  onlineJoinClosingAcknowledgedMachineIds.value = []
  onlineJoinLoading.value = false
  onlineJoinError.value = ''
  onlineJoinCommandId.value = null
  onlineJoinQueueId.value = null
  onlineJoinMachineConfigurationRevision.value = null
  onlineJoinResultDetail.value = ''
  onlineJoinResultRegistrationId.value = null
  onlineJoinTerminalApplied.value = false
  onlineJoinConfirming.value = false
  onlineJoinPendingRequest = null
  onlineJoinPollFailures = 0
  onlineJoinMachineCaption.value = ''
}

function invalidateOnlineJoinConfirmation(message) {
  if (!['CONFIRM', 'EXISTING'].includes(onlineJoinStep.value)) return
  onlineJoinClosingWarning.value = null
  onlineJoinStep.value = onlineJoinAudience.value === 'SELF' ? 'SELF_ERROR' : 'LOOKUP'
  onlineJoinProfile.value = null
  onlineJoinMachines.value = []
  onlineJoinGroups.value = []
  onlineJoinExistingRegistration.value = null
  onlineJoinPreference.value = null
  onlineJoinCommandId.value = null
  onlineJoinQueueId.value = null
  onlineJoinMachineConfigurationRevision.value = null
  onlineJoinResultRegistrationId.value = null
  onlineJoinTerminalApplied.value = false
  onlineJoinError.value = message
}

async function openOnlineJoin() {
  if (!onlineRegistrationAvailable.value) return
  if (!playerAccountSessionReady.value) await refreshLoggedInPlayerSession()
  const desiredAudience = selfProfile.value?.qq_number ? 'SELF' : 'OTHER'
  const canResumeCurrentResult = onlineJoinAudience.value === desiredAudience &&
    ['PENDING', 'REJECTED', 'UNKNOWN'].includes(onlineJoinStep.value)
  if (canResumeCurrentResult) {
    onlineJoinVisible.value = true
    return
  }
  resetOnlineJoin(desiredAudience)
  onlineJoinVisible.value = true
  if (desiredAudience === 'SELF') {
    onlineJoinQq.value = selfProfile.value.qq_number
    onlineJoinStep.value = 'SELF_LOADING'
    queryOnlineProfile()
  }
}

function closeOnlineJoin() {
  onlineJoinClosingWarning.value = null
  onlineJoinVisible.value = false
}

function beginOtherOnlineJoin() {
  resetOnlineJoin('OTHER')
  onlineJoinVisible.value = true
}

function handleOnlineJoinQqInput(event) {
  onlineJoinQq.value = String(event.target.value || '').replace(/\D/g, '').slice(0, 12)
  onlineJoinError.value = ''
}

// Choosing a machine at which a new registration may not play before closing time asks first, as
// on the terminal.
function selectOnlineJoinMachine(machine) {
  if (!machine.available || onlineJoinLoading.value) return
  if (machine.id !== onlineJoinMachineId.value && onlineJoinNeedsClosingWarning(machine)) {
    onlineJoinClosingWarning.value = { machineId: machine.id, continuation: 'SELECT' }
    return
  }
  applyOnlineJoinMachine(machine)
}

// Continue the selection or submission that triggered the warning.
function confirmOnlineJoinClosingWarning() {
  const warning = onlineJoinClosingWarning.value
  if (!warning) return
  onlineJoinClosingWarning.value = null
  onlineJoinClosingAcknowledgedMachineIds.value = [
    ...onlineJoinClosingAcknowledgedMachineIds.value,
    warning.machineId
  ]
  if (warning.continuation === 'SUBMIT') {
    submitOnlineJoin()
    return
  }
  const machine = onlineJoinMachineOptions.value.find((candidate) => candidate.id === warning.machineId)
  if (machine?.available) {
    applyOnlineJoinMachine(machine)
    onlineJoinMachineCaption.value = '已改选'
  }
}

function applyOnlineJoinMachine(machine) {
  onlineJoinMachineId.value = machine.id
  onlineJoinPreference.value = machine.capacity === 1
    ? 'SOLO'
    : onlineJoinProfile.value?.defaultPreference === 'ASK_EVERY_TIME'
      ? null
      : onlineJoinProfile.value?.defaultPreference || null
  onlineJoinCommandId.value = null
  onlineJoinError.value = ''
}

function selectOnlineJoinPreference(preference) {
  onlineJoinPreference.value = preference
  if (preference !== 'SOLO') onlineJoinPassingAnswer.value = null
  onlineJoinCommandId.value = null
  onlineJoinError.value = ''
}

async function queryOnlineProfile() {
  const readSerial = ++onlineJoinReadSerial
  if (!onlineRegistrationAvailable.value) {
    onlineJoinError.value = `${onlineRegistrationSummary.value}，请等待页面刷新后重试。`
    return
  }
  const qqNumber = normalizeQqNumber(onlineJoinQq.value)
  if (!qqNumber) {
    onlineJoinError.value = onlineJoinQq.value.trim() ? 'QQ 号应为 5 至 12 位数字。' : '请输入 QQ 号。'
    return
  }
  onlineJoinLoading.value = true
  onlineJoinError.value = ''
  const controller = new AbortController()
  activeOnlineJoinProfileController = controller
  const timeout = window.setTimeout(() => controller.abort(), 15000)
  try {
    const request = playerVenueRequestFor(playerVenue.value)
    const response = await request(QUEUE_ONLINE_PROFILE_API_URL, {
      method: 'POST',
      cache: 'no-store',
      headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
      body: JSON.stringify({ qq: qqNumber }),
      signal: controller.signal
    })
    const data = await readJsonResponse(response)
    if (readSerial !== onlineJoinReadSerial) return
    const profile = normalizeOnlineProfile(data.profile)
    if (!profile) throw new Error('服务端返回的玩家资料不完整，请在现场终端检查资料。')
    onlineJoinProfile.value = profile
    onlineJoinQueueId.value = data.queue_id ?? data.queueId ?? queueId.value
    onlineJoinMachineConfigurationRevision.value = Math.max(
      1,
      toNonNegativeInteger(
        data.machine_configuration_revision ?? data.machineConfigurationRevision
      ) || machineConfigurationRevision.value
    )
    const remoteMachines = Array.isArray(data.machines)
      ? data.machines.map(normalizeOnlineMachine)
        .filter((machine) => SUPPORTED_MACHINE_IDS.includes(machine.id))
        .sort((first, second) => (
          SUPPORTED_MACHINE_IDS.indexOf(first.id) - SUPPORTED_MACHINE_IDS.indexOf(second.id)
        ))
      : []
    onlineJoinMachines.value = remoteMachines
    onlineJoinGroups.value = normalizeOnlineGroups(data, remoteMachines)
    onlineJoinExistingRegistration.value = data.existing_registration ??
      data.existingRegistration ?? null
    // The profile comes first, the machine after (join-flow-redesign-2026-12): the confirm page
    // selects one by the terminal's rule, and the preference follows it.
    preselectOnlineJoinMachine(profile)
    if (!selectedOnlineJoinMachine.value) {
      onlineJoinPreference.value = profile.defaultPreference === 'ASK_EVERY_TIME'
        ? null
        : profile.defaultPreference
    }
    onlineJoinStep.value = onlineJoinExistingRegistration.value ? 'EXISTING' : 'CONFIRM'
  } catch (error) {
    if (readSerial !== onlineJoinReadSerial) return
    if (onlineJoinAudience.value === 'SELF' && onlineJoinStep.value === 'SELF_LOADING') {
      onlineJoinStep.value = 'SELF_ERROR'
    }
    onlineJoinError.value = error?.message || '暂时无法查询玩家资料，请稍后重试。'
  } finally {
    window.clearTimeout(timeout)
    if (activeOnlineJoinProfileController === controller) activeOnlineJoinProfileController = null
    if (readSerial === onlineJoinReadSerial) onlineJoinLoading.value = false
  }
}

function retryOwnOnlineJoin() {
  if (!selfProfile.value?.qq_number) {
    beginOtherOnlineJoin()
    return
  }
  onlineJoinAudience.value = 'SELF'
  onlineJoinQq.value = selfProfile.value.qq_number
  onlineJoinError.value = ''
  onlineJoinStep.value = 'SELF_LOADING'
  queryOnlineProfile()
}

function backToOnlineLookup() {
  onlineJoinAudience.value = 'OTHER'
  onlineJoinStep.value = 'LOOKUP'
  onlineJoinProfile.value = null
  onlineJoinMachines.value = []
  onlineJoinGroups.value = []
  onlineJoinExistingRegistration.value = null
  onlineJoinPreference.value = null
  onlineJoinQueueId.value = null
  onlineJoinMachineConfigurationRevision.value = null
  onlineJoinCommandId.value = null
  onlineJoinResultRegistrationId.value = null
  onlineJoinTerminalApplied.value = false
  onlineJoinError.value = ''
}

function retryRejectedOnlineJoin() {
  if (onlineJoinAudience.value === 'SELF') {
    retryOwnOnlineJoin()
  } else {
    backToOnlineLookup()
  }
}

function playerGenderLabel(gender) {
  if (gender === 'MALE') return '男'
  if (gender === 'FEMALE') return '女'
  return '不愿透露'
}

function profilePreferenceText(preference) {
  if (preference === 'SOLO') return '单人游玩'
  if (preference === 'OPEN_TO_JOIN') return '允许他人加入'
  return '每次询问'
}

function existingOnlineRegistrationText() {
  const existing = onlineJoinExistingRegistration.value
  if (!existing) return ''
  const machineId = existing.machine_id ?? existing.machineId
  const position = existing.position
  const positionIndex = existing.position_index ?? existing.positionIndex
  // Named as the page names it, where the page shows the registration at the same machine and
  // in the same kind of position: previews of the other machine of a pair take a number as well,
  // so the page's number can be higher than the server's, which counts the machine's own
  // positions (as in the account dialog; website review W4).
  const registrationId = existing.registration_id ?? existing.registrationId
  const location = registrationId
    ? registrationLocations.value.find(({ registration }) => (
      registration.registrationId === registrationId
    ))
    : null
  if (
    location &&
    location.machine.id === machineId &&
    (location.kind === 'PLAYING') === (position === 'PLAYING')
  ) return location.label
  if (position === 'PLAYING') return `游玩位置 ${machineId}`
  return `位置 ${machineId}${positionIndex || ''}`
}

function markOnlinePlayerAsSelf(registration = null, allowReplacementPrompt = true) {
  if (selfProfile.value) return true
  const profile = onlineJoinProfile.value
  const targetQueueId = onlineJoinQueueId.value || queueId.value
  if (!profile || !targetQueueId) return false
  const registrationId = registration?.registration_id ?? registration?.registrationId ?? ''
  const machineId = registration?.machine_id ?? registration?.machineId ?? onlineJoinMachineId.value
  const playerIdentity = {
    queueId: targetQueueId,
    registrationId,
    registrationIds: [registrationId].filter(Boolean),
    displayId: profile.nickname,
    qqNumber: profile.qqNumber,
    markedAt: Date.now(),
    machineId
  }
  const continuesExistingMark = !markedSelf.value || isSameMarkedPlayer(
    markedSelf.value,
    playerIdentity
  )
  if (!continuesExistingMark) {
    if (allowReplacementPrompt) pendingSelfRegistration.value = playerIdentity
    return false
  }
  persistMarkedSelf({
    ...playerIdentity,
    registrationIds: [registrationId, ...knownSelfRegistrationIds()].filter(Boolean)
  })
  showMachineGroup(machines.value.find((machine) => machine.id === machineId))
  return true
}

function openExistingOnlineRegistration(registration = null) {
  const registrationId = registration?.registration_id ?? registration?.registrationId ?? ''
  const location = registrationId
    ? registrationLocations.value.find(({ registration: candidate }) => (
      candidate.registrationId === registrationId
    ))
    : null

  // Anonymous self lookups retain the existing local marker behavior. A lookup
  // made for someone else must never turn that person's registration into ours.
  if (onlineJoinAudience.value === 'SELF' && !selfProfile.value &&
    !markOnlinePlayerAsSelf(registration)) {
    closeOnlineJoin()
    return
  }

  closeOnlineJoin()
  if (!location) {
    loadQueue(true)
    returnToHome()
    return
  }
  showMachineGroup(location.machine)
  // The player's own registration is 我的排队; anybody else's opens over the queue.
  if (
    isMarkedRegistration(location.registration) &&
    markedSelfLocation.value?.registration.registrationId === location.registration.registrationId
  ) {
    replacePage('mine')
    syncOwnDetail()
    return
  }
  returnToHome()
  openRegistration(
    location.machine,
    location.registration,
    location.label,
    location.kind === 'PLAYING' ? null : location.estimate,
    location.kind !== 'PLAYING' && location.estimateUncertain,
    location.registrations,
    location.commonPlayPreview,
    location.kind === 'PLAYING'
  )
}

function openActiveSelfDetail() {
  const location = markedSelfLocation.value
  if (!location) return
  showMachineGroup(location.machine)
  openRegistration(
    location.machine,
    location.registration,
    location.label,
    location.kind === 'PLAYING' ? null : location.estimate,
    location.kind !== 'PLAYING' && location.estimateUncertain,
    location.registrations,
    location.commonPlayPreview,
    location.kind === 'PLAYING'
  )
}

function scheduleOnlineCommandPoll() {
  if (!onlineJoinCommandId.value) return
  if (onlineCommandTimer) window.clearTimeout(onlineCommandTimer)
  onlineCommandTimer = window.setTimeout(pollOnlineJoinCommand, ONLINE_COMMAND_POLL_INTERVAL)
}

function findAppliedOnlineRegistration(command) {
  const resultRegistrationId = command?.result_registration_id ?? command?.resultRegistrationId
  if (resultRegistrationId) {
    return registrationLocations.value.find(({ registration }) => (
      registration.registrationId === resultRegistrationId
    )) || null
  }

  const profileNickname = normalizePlayerNickname(onlineJoinProfile.value?.nickname)
  if (!profileNickname) return null
  const targetMachineId = command?.payload?.machine_id ?? command?.payload?.machineId ??
    onlineJoinMachineId.value
  const matches = registrationLocations.value.filter(({ registration, machine }) => (
    machine.id === targetMachineId &&
    registration.onlineRegistrationPendingCheckIn &&
    normalizePlayerNickname(registration.displayId) === profileNickname
  ))
  return matches.length === 1 ? matches[0] : null
}

async function pollOnlineJoinCommand() {
  const commandId = onlineJoinCommandId.value
  if (!commandId) return
  const request = playerVenueRequestFor(playerVenue.value)
  try {
    const response = await fetchWithTimeout(`${QUEUE_ONLINE_COMMAND_API_BASE}/${encodeURIComponent(commandId)}`, {
      cache: 'no-store',
      headers: { Accept: 'application/json' }
    }, undefined, request)
    const command = await readJsonResponse(response)
    if (commandId !== onlineJoinCommandId.value) return
    onlineJoinPollFailures = 0
    onlineJoinConfirming.value = false
    if (command.status === 'PENDING') {
      scheduleOnlineCommandPoll()
      return
    }
    if (command.status === 'APPLIED') {
      onlineJoinTerminalApplied.value = true
      const appliedLocation = findAppliedOnlineRegistration(command)
      const resultRegistrationId = command?.result_registration_id ?? command?.resultRegistrationId
      onlineJoinResultRegistrationId.value = resultRegistrationId || null
      onlineJoinResultDetail.value = command.result_detail || '线上登记已经加入等待顺序。'
      onlineJoinStep.value = 'SUCCESS'
      showMachineGroup(machines.value.find((machine) => machine.id === onlineJoinMachineId.value))
      markOnlinePlayerAsSelf(
        appliedLocation?.registration || { registrationId: resultRegistrationId || '' },
        false
      )
      onlineJoinCommandId.value = null
      loadQueue(true)
      return
    }
    onlineJoinTerminalApplied.value = false
    onlineJoinResultRegistrationId.value = null
    onlineJoinResultDetail.value = command.result_detail || '现场终端没有执行这次线上登记。'
    onlineJoinCommandId.value = null
    onlineJoinStep.value = 'REJECTED'
  } catch (error) {
    if (commandId !== onlineJoinCommandId.value) return
    if (!isConnectionLost(error)) {
      scheduleOnlineCommandPoll()
      return
    }
    // The reading got no answer: the dialog says the result is being confirmed, and the reading
    // is made again, a little later each time, at once when the browser is online again or the
    // page is shown again (website review W-L7).
    onlineJoinPollFailures += 1
    onlineJoinConfirming.value = true
    if (onlineCommandTimer) window.clearTimeout(onlineCommandTimer)
    onlineCommandTimer = null
    await waitForConnection(retryDelay(onlineJoinPollFailures))
    if (commandId === onlineJoinCommandId.value && !onlineCommandTimer) pollOnlineJoinCommand()
  }
}

async function submitOnlineJoin() {
  if (!onlineRegistrationAvailable.value) {
    onlineJoinError.value = `${onlineRegistrationSummary.value}，请等待页面刷新后重试。`
    return
  }
  const profile = onlineJoinProfile.value
  const machine = selectedOnlineJoinMachine.value
  if (!profile || !machine?.available) {
    onlineJoinError.value = '所选机台当前不能接收新的登记，请重新查询。'
    return
  }
  if (
    !onlineJoinQueueId.value ||
    !onlineJoinMachineConfigurationRevision.value
  ) {
    invalidateOnlineJoinConfirmation('登记确认信息已经失效，请重新查询玩家资料后再提交。')
    return
  }
  if (
    queueId.value !== onlineJoinQueueId.value ||
    machineConfigurationRevision.value !== onlineJoinMachineConfigurationRevision.value
  ) {
    invalidateOnlineJoinConfirmation('现场队列或机台配置已更新，请重新查询玩家资料后再提交。')
    return
  }
  const currentMachine = machines.value.find((candidate) => candidate.id === machine.id)
  if (!currentMachine || currentMachine.stableId !== machine.stableId) {
    invalidateOnlineJoinConfirmation('所选机台已经变化，请重新查询玩家资料后再提交。')
    return
  }
  const preference = machine.capacity === 1
    ? 'SOLO'
    : onlineJoinNeedsPreference.value
    ? onlineJoinPreference.value
    : machine.capacity === 1
      ? 'SOLO'
      : profile.defaultPreference
  if (!['SOLO', 'OPEN_TO_JOIN'].includes(preference)) {
    onlineJoinError.value = '请先选择本次游玩偏好。'
    return
  }
  // The machine chosen for the player when the dialog opened was never asked about.
  if (onlineJoinNeedsClosingWarning(machine)) {
    onlineJoinClosingWarning.value = { machineId: machine.id, continuation: 'SUBMIT' }
    return
  }
  const requestId = onlineJoinCommandId.value || createRequestId()
  onlineJoinCommandId.value = requestId
  const requestPayload = {
    request_id: requestId,
    qq: profile.qqNumber,
    machine_id: machine.id,
    preference,
    expected_queue_id: onlineJoinQueueId.value,
    expected_machine_configuration_revision: onlineJoinMachineConfigurationRevision.value,
    expected_machine_stable_id: machine.stableId
  }
  // The tick box belongs to this registration alone. It is sent only where it was offered.
  if (onlineJoinPairedMachine.value) {
    requestPayload.also_queues_at_paired_machine = onlineJoinPairedTick.value
  }
  // Sent, ticked or not, wherever the box was offered: the terminal then remembers the answer
  // for the profile. The box is offered only where the terminal knows the choice.
  if (preference === 'SOLO' && onlineJoinPassingAvailable.value) {
    requestPayload.allows_passing = onlineJoinPassing.value
  }
  await deliverOnlineJoin(requestId, requestPayload)
}

// Sends the online registration and follows it. A request that gets no answer is sent again
// unchanged, with the same request_id, so that the server returns the command it already holds
// instead of creating a second registration; meanwhile the dialog says the result is being
// confirmed, and when the server stays out of reach it says the result is unknown and offers
// 重新提交, which sends the same request once more (website review W-L7).
async function deliverOnlineJoin(requestId, requestPayload, resending = false) {
  onlineJoinTerminalApplied.value = false
  onlineJoinConfirming.value = resending
  onlineJoinLoading.value = true
  onlineJoinError.value = ''
  const request = playerVenueRequestFor(playerVenue.value)
  const following = () => onlineJoinCommandId.value === requestId
  const sendRequest = (payload) => {
    onlineJoinPendingRequest = { requestId, payload }
    return retryWhileConnectionLost(async () => readJsonResponse(await fetchWithTimeout(QUEUE_ONLINE_JOIN_API_URL, {
      method: 'POST',
      cache: 'no-store',
      headers: { Accept: 'application/json', 'Content-Type': 'application/json' },
      body: JSON.stringify(payload)
    }, undefined, request)), {
      isActive: following,
      onConnectionLost: () => {
        onlineJoinConfirming.value = true
        onlineJoinStep.value = 'PENDING'
      }
    })
  }
  try {
    let command
    try {
      command = await sendRequest(requestPayload)
    } catch (error) {
      if (
        error?.status !== 400 ||
        error?.message !== '请求包含不支持的线上登记字段'
      ) throw error
      const { expected_machine_stable_id: _ignored, ...legacyPayload } = requestPayload
      command = await sendRequest(legacyPayload)
    }
    if (!following()) return
    onlineJoinConfirming.value = false
    onlineJoinPollFailures = 0
    onlineJoinCommandId.value = command.command_id || requestId
    onlineJoinStep.value = 'PENDING'
    if (command.status === 'APPLIED' || command.status === 'REJECTED') {
      await pollOnlineJoinCommand()
    } else {
      scheduleOnlineCommandPoll()
    }
  } catch (error) {
    if (!following()) return
    onlineJoinConfirming.value = false
    if (isConnectionLost(error)) {
      // The registration may have been created.
      onlineJoinStep.value = 'UNKNOWN'
      return
    }
    // The server answered and refused the request: the confirmation is shown again.
    if (['PENDING', 'UNKNOWN'].includes(onlineJoinStep.value)) onlineJoinStep.value = 'CONFIRM'
    if (error?.code === 'QUEUE_CONTEXT_CHANGED') {
      invalidateOnlineJoinConfirmation(
        error?.message || '现场队列或机台配置已更新，请重新查询玩家资料后再提交。'
      )
    } else {
      onlineJoinError.value = error?.message || '线上登记暂时无法提交，请稍后重试。'
    }
  } finally {
    onlineJoinLoading.value = false
  }
}

// 重新提交 when the result is unknown: the same request, with the same request_id.
function resendOnlineJoin() {
  const pending = onlineJoinPendingRequest
  if (!pending || pending.requestId !== onlineJoinCommandId.value || onlineJoinLoading.value) return
  onlineJoinStep.value = 'PENDING'
  deliverOnlineJoin(pending.requestId, pending.payload, true)
}

// ================================================================ 1.2.0 pages
// The website drawn again after the terminal (docs/plans/web-redesign-2026-12.md, mockups
// docs/mockups/web-*-2026-12.html): the queue is the home page; the own registration and its
// operations, 加入排队, the player account, the operation log and 机厅与系统 are full pages
// (pageRoute.js); read-only details and last confirmations stay dialogs.
const PAGE_NAMES = ['home', 'mine', 'join', 'account', 'log', 'venue', 'install', 'scan']
const knownPage = computed(() => PAGE_NAMES.includes(pageRoute.name))
// Every page but the queue has the white background of the terminal's pages; 扫码 is the camera.
const pageIsWhite = computed(() => knownPage.value && !['home', 'scan'].includes(pageRoute.name))
const myCardElement = ref(null)
const myCardVisible = ref(true)
const joinUnavailableVisible = ref(false)
const alreadyQueuedVisible = ref(false)
// The machine whose details opened 加入排队; the confirm page selects it first.
const onlineJoinPresetMachineId = ref('')
// Why the confirm page selected its machine, as the terminal writes it under 机台.
const onlineJoinMachineCaption = ref('')
// A newer version of the website is waiting (the service worker, pwa.js).
const siteUpdateAvailable = siteUpdateWaiting
let myCardObserver = null

const accountInitial = computed(() => (
  Array.from(String(selfProfile.value?.nickname || '').trim())[0] || '玩'
))

// The terminal's top bar sentence: 2 台机台·当前共 15 份登记.
const topCountLine = computed(() => (
  `${machines.value.length} 台机台·当前共 ${totalRegistrationCount.value} 份登记`
))

const latestFeedback = computed(() => operationFeedback.value[0] || null)

function feedbackTone(item) {
  if (item.kind === 'success') return 'success'
  if (item.kind === 'pending') return 'blue'
  return 'warn'
}

function groupSummary(group) {
  const count = group.machines.reduce((sum, machine) => sum + machine.registrationCount, 0)
  return `机台 ${group.machines.map((machine) => machine.id).join('、')}·${count} 份登记`
}

// The configured name splits into the remark, shown in grey, and the machine: 左侧·机台 A.
function machineRemark(machine) {
  const index = machine.name.lastIndexOf('·')
  return index > 0 ? machine.name.slice(0, index) : ''
}

function machineShortName(machine) {
  const index = machine.name.lastIndexOf('·')
  return index > 0 ? machine.name.slice(index + 1) : machine.name
}

// The colour of a registration tile, as the terminal's registration blocks: green for an online
// registration not checked in, orange for 暂缓/轮空/暂时离开, deep yellow for a no-show record,
// blue lines for one that may move or let others pass.
function tileKind(registration, machine) {
  const tone = registrationTone(registration)
  if (tone === 'online') return 'online'
  if (tone === 'absence') return 'absence'
  if (tone === 'warning') return 'noshow'
  if (registrationIsAnnounced(registration, machine) || registrationPassingText(registration, machine)) return 'moves'
  return 'plain'
}

function machineNewWaitText(machine) {
  if (snapshotStale.value || !terminalOnline.value || !machine.operational || !machine.synced) return ''
  if (businessHoursClosingGrace.value || machine.newRegistrationWaitMinutes === null) return ''
  return newRegistrationWaitText(machine.newRegistrationWaitMinutes)
}

function machineCountLine(machine) {
  if (machine.synced && !machine.operational) {
    const waiting = machine.waitingPositions.filter((position) => position.registrations.length).length
    const head = machine.registrationCount > 0
      ? `${waiting} 个等待位置·${machine.registrationCount} 份登记`
      : '当前没有登记'
    return formatMiddleDots(`${head}·停止原因：${stopReasonLabel(machine.stopReason, machine.stopReasonDetail)}`)
  }
  return machineSummary(machine)
}

// What QueueMachineCard reads of the page; the wording stays here.
const machineCardText = {
  playingStatus: (machine) => queuePlayingStatus(machine, terminalOnline.value, currentTime.value),
  playingOvertime: (machine) => playingOvertime(machine),
  positionLabel: (machine, position, index) => positionLabel(machine, position, index),
  registrationLabel: (registration, machine) => registrationLabel(registration, machine),
  tileKind,
  isSelf: (registration) => isMarkedRegistration(registration),
  isNew: () => false,
  previewState: (preview) => pairedPreviewTileState(preview),
  countLine: machineCountLine,
  newWaitText: machineNewWaitText,
  roundButton: (machine) => machineRoundView(machine),
  closingGrace: () => businessHoursClosingGrace.value,
  closingSoon: () => businessHoursClosingSoon.value && !businessHoursClosingGrace.value
}

// 扫码 (docs/mockups/web-scan-2026-12.html): the big button of the home page, 扫码签到 on 我的排队
// and the row of 加入排队 open the same page; a code read there opens in this page
// (QueueScanPage.vue).
function openScan() {
  openPage('scan')
}

// The big button's words (maintainer 2026-12-15: “第一个就可以”, of 扫描终端上的二维码 and
// 扫描终端二维码), and the sentence under it.
const SCAN_MAIN_ACTION = '扫描终端上的二维码'
const SCAN_MAIN_LINE = '到店后用于加入排队或签到。'
// While the own online registration waits for its check-in (and 我的排队 offers 扫码签到), the
// big button says 扫码签到, and the sentence under it when the check-in is due.
const scanCheckInDue = computed(() => Boolean(myCard.value?.checkInDue))
const scanCheckInLine = computed(() => {
  const registration = markedSelfLocation.value?.registration
  const minutes = onlineCheckIn.value.minutes
  const startedAt = Number.isFinite(registration?.onlineCheckInStartedAt)
    ? registration.onlineCheckInStartedAt
    : registration?.createdAt
  const due = Number.isFinite(startedAt) && startedAt > 0 ? startedAt + minutes * 60 * 1000 : 0
  if (due <= currentTime.value) return `须在 ${minutes} 分钟内、轮到游玩之前扫描现场终端上的二维码完成签到。`
  const at = new Date(due)
  const clock = `${String(at.getHours()).padStart(2, '0')}:${String(at.getMinutes()).padStart(2, '0')}`
  return `须在 ${clock} 前、轮到游玩之前扫描现场终端上的二维码完成签到。`
})

// The row under 其他方式 on 加入排队, in the words of the player app's join choice (JoinSheets.kt):
// a player already at the venue joins by scanning, without checking in.
const SCAN_JOIN_ROW = {
  title: '扫描现场终端上的二维码',
  text: '扫描现场终端首页的二维码后，在手机上选择机台。提交成功后无需签到。'
}

function runMyCardAction() {
  if (myCard.value?.action === BIND_ACCOUNT) keptBindingGuideVisible.value = true
  else if (myCard.value?.action === KEPT_SIGN_IN_ACTION) openPage('account')
  else clearMarkedSelf()
}

function scanKeptBindingCode() {
  keptBindingGuideVisible.value = false
  openScan()
}

// ---------------------------------------------------------------- 我的排队
// Where the own registration is, in the card's words: 右侧·机台 B 的位置 B1.
function selfPlaceText(location) {
  return compactMiddleDots(location.label).replace('·固定组合', '')
}

// The wait of the own registration, as its details count it.
function selfWaitText(location) {
  if (location.kind === 'PLAYING') return ''
  const positionUpper = location.estimateUpper ?? null
  const estimate = registrationWaitEstimate(location.registration, location.estimate, location.estimateUncertain, positionUpper)
  return positionEstimateText(estimate.minutes, location.registrations, location.machine, estimate.uncertain)
}

// The colours of the card and the status block (web-frame-2026-12.html): blue as usual, green
// for an online registration not checked in, orange for 暂缓/轮空/暂时离开, deep yellow for a
// stopped machine, white when not in the queue or waiting for an update.
function selfTone(location) {
  if (!terminalOnline.value || !location) return 'gray'
  if (!location.machine.operational) return 'warn'
  const registration = location.registration
  if (registration.onlineRegistrationPendingCheckIn) return 'green'
  if (registration.temporarilyAway || registration.skipsOneTurn || registration.deferredOnce) return 'orange'
  return 'blue'
}

// The state of the own registration: its title, the wait where the title is not the wait,
// and the place. Only 游玩中, 暂时离开 and a stopped machine show no time, as on the terminal.
function selfSummary(location) {
  const registration = location.registration
  const tone = selfTone(location)
  const place = selfPlaceText(location)
  const machinePlace = `${location.machine.name} 的${place}`
  if (!terminalOnline.value) {
    return { tone, title: '队列状态待更新', wait: '', place: machinePlace, placeShort: place }
  }
  if (!location.machine.operational) {
    return { tone, title: `${location.machine.name} 已停止使用`, wait: '', place: place, placeShort: place }
  }
  const wait = selfWaitText(location)
  if (registration.temporarilyAway) {
    const skipped = registration.temporaryAwaySkippedTurns
    return {
      tone,
      title: '已设置“暂时离开”',
      wait: '',
      place: skipped > 0 ? `${machinePlace}（已轮空 ${skipped} 次）` : machinePlace,
      placeShort: place
    }
  }
  if (location.kind === 'PLAYING') {
    return { tone, title: '现在轮到你游玩', wait: '', place: machinePlace, placeShort: place }
  }
  const special = registration.onlineRegistrationPendingCheckIn
    ? '线上登记仍待现场签到'
    : registration.skipsOneTurn
      ? '将轮空一次'
      : registration.deferredOnce ? '将暂缓一次' : ''
  return special
    ? { tone, title: special, wait, place: machinePlace, placeShort: place }
    : { tone, title: wait, wait: '', place: machinePlace, placeShort: place }
}

const MARKED_SELF_ACTION = '取消标记'
const SCAN_CHECK_IN_ACTION = '扫码签到'
// A7: the kept profile ended; 登录 opens the sign-in with its QQ.
const KEPT_SIGN_IN_ACTION = '登录'
const MARKED_SELF_FOOT = '标记仅保存在此浏览器中。'
const MARKED_SELF_SESSION_FOOT = '标记仅在本次浏览期间保留。'
// How long the outcome of a registration that left the queue stays on the card of a signed-in
// player; afterwards the card is gone, as for a player who never joined.
const SELF_OUTCOME_SHOWN_MS = 30 * 60 * 1000

const myCard = computed(() => {
  if (!hasSnapshot.value) return null
  // A7: what this browser kept was bound elsewhere, or is gone.
  if (!selfProfile.value && keptProfileEnded.value) {
    const ended = keptEndedCard(keptProfileEnded.value)
    return {
      tone: 'gray',
      name: '',
      title: ended.title,
      lines: [],
      foot: ended.text,
      action: KEPT_SIGN_IN_ACTION,
      opens: false
    }
  }
  const location = markedSelfLocation.value
  const marked = !selfProfile.value && Boolean(markedSelf.value)
  const kept = profileKept.value
  const markedFoot = selfStorageAvailable.value ? MARKED_SELF_FOOT : MARKED_SELF_SESSION_FOOT
  if (location) {
    const summary = selfSummary(location)
    const registration = location.registration
    const lines = [summary.wait, summary.place].filter(Boolean)
    let footStrong = ''
    let checkInDue = false
    // A kept profile is told where its operations are (W2), in place of the mark's sentence.
    let foot = marked ? markedFoot : kept ? KEPT_CARD_FOOT : ''
    let action = marked ? MARKED_SELF_ACTION : kept ? BIND_ACCOUNT : ''
    if (!terminalOnline.value) {
      foot = markedSelfStatusDetail()
    } else if (!location.machine.operational) {
      foot = `停止原因：${stopReasonLabel(location.machine.stopReason, location.machine.stopReasonDetail)}。登记顺序仍然保留。`
    } else if (registration.onlineRegistrationPendingCheckIn) {
      // The big button above is 扫码签到 then, with the time it is due (scanCheckInLine): not said
      // a second time here. A kept profile binds first (A3), so its card says both.
      checkInDue = !kept
      footStrong = kept ? `须在 ${onlineCheckIn.value.minutes} 分钟内、轮到游玩之前完成签到。` : ''
      foot = kept ? onlineCheckInHow(onlineCheckIn.value, accountSessionActive.value, kept) : ''
      action = kept ? BIND_ACCOUNT : ''
    }
    return {
      tone: summary.tone,
      name: registration.displayId,
      title: summary.title,
      lines,
      place: summary.placeShort,
      footStrong,
      foot,
      action,
      checkInDue,
      opens: true
    }
  }
  // Not in the queue: a marked registration says what became of it; a signed-in player sees a
  // card only while something has just happened to the registration.
  if (markedSelfAmbiguous.value) {
    return {
      tone: 'gray',
      name: selfProfile.value ? selfProfile.value.nickname || '玩家账户' : markedSelf.value?.displayId || '',
      title: markedSelfStatusTitle(),
      lines: [],
      foot: markedSelfStatusDetail(),
      action: marked ? '取消标记' : '',
      opens: false
    }
  }
  if (selfProfile.value) {
    const event = markedSelfLastEvent.value
    const at = parseDate(event?.occurredAt)
    if (!event || !at || currentTime.value - at.getTime() > SELF_OUTCOME_SHOWN_MS) return null
    return {
      tone: 'gray',
      name: selfProfile.value.nickname || '',
      title: eventOutcomeTitle(event),
      lines: [],
      foot: event.detail,
      action: '',
      opens: false
    }
  }
  if (!markedSelf.value) return null
  return {
    tone: 'gray',
    name: markedSelf.value.displayId,
    title: markedSelfStatusTitle(),
    lines: [],
    foot: markedSelf.value.queueId !== queueId.value
      ? '使用相同昵称加入当前队列后，位置和预计时间会自动恢复更新。'
      : '使用相同昵称再次加入排队后，位置和预计时间会自动恢复更新。',
    action: '取消标记',
    opens: false
  }
})

// The card turns into the bar at the bottom once it has scrolled out of sight.
watch(myCardElement, (element) => {
  if (myCardObserver) myCardObserver.disconnect()
  myCardObserver = null
  myCardVisible.value = true
  if (!element || typeof IntersectionObserver === 'undefined') return
  myCardObserver = new IntersectionObserver(([entry]) => {
    myCardVisible.value = entry.isIntersecting || entry.boundingClientRect.top > 0
  })
  myCardObserver.observe(element)
})

function openOwnRegistrationDetail(location, preserveAction = false) {
  openRegistration(
    location.machine,
    location.registration,
    selfPlaceText(location),
    location.kind === 'PLAYING' ? null : location.estimate,
    location.kind !== 'PLAYING' && location.estimateUncertain,
    location.registrations,
    location.commonPlayPreview,
    location.kind === 'PLAYING',
    preserveAction
  )
}

// The page 我的排队 shows the own registration as selectedDetail, so that the operations of the
// details (requestDetailAction and the rest) work on it unchanged; 查看日志 turns it into the
// registration's log, as the details did.
function syncOwnDetail() {
  if (pageRoute.name !== 'mine') return
  const location = markedSelfLocation.value
  if (!location) return
  const detail = selectedDetail.value
  const same = detail?.registration?.registrationId === location.registration.registrationId
  if (pageRoute.segments[1] === 'log') {
    if (same && detail.kind === 'registrationLog') return
    openOwnRegistrationDetail(location)
    openRegistrationLog()
    return
  }
  if (same && detail.kind === 'registration') return
  openOwnRegistrationDetail(location, Boolean(pageRoute.segments[1]))
}

function openOwnRegistration() {
  const location = markedSelfLocation.value
  if (!location) return
  showMachineGroup(location.machine)
  if (pageRoute.name === 'mine') {
    replacePage('mine')
    syncOwnDetail()
    return
  }
  openPage('mine')
}

// Whether [registration] is the one 我的排队 shows.
function isOwnLocation(registration) {
  return Boolean(
    registration?.registrationId && isMarkedRegistration(registration) &&
    markedSelfLocation.value?.registration.registrationId === registration.registrationId
  )
}

// A tile of the own registration opens 我的排队; any other opens its details over the queue.
function openTile({ machine, registration, position = null, index = 0, playing = false }) {
  if (isOwnLocation(registration)) {
    openOwnRegistration()
    return
  }
  if (playing) {
    openRegistration(machine, registration, `游玩位置 ${machine.id}`, null, false, machine.playing, null, true)
    return
  }
  openRegistration(
    machine,
    registration,
    `位置 ${machine.id}${index + 1}`,
    position.estimatedWaitMinutes,
    position.estimatedWaitUncertain,
    position.registrations,
    position.commonPlayPreview
  )
}

// 标记为自己 in the details of a registration: the registration becomes 我的排队 at once.
function markAndOpenOwn(registration) {
  requestMarkAsSelf(registration)
  if (!pendingSelfRegistration.value) openOwnRegistration()
}

const ownDetail = computed(() => {
  const detail = selectedDetail.value
  if (pageRoute.name !== 'mine' || !detail) return null
  if (!['registration', 'registrationLog'].includes(detail.kind)) return null
  return isMarkedRegistration(detail.registration) ? detail : null
})

// A registration's menu (我的排队 or another player's details) reads its log for the log rows.
watch(() => (selectedDetail.value?.kind === 'registration' ? selectedDetail.value.registration?.registrationId : null), (id) => {
  if (id) loadMenuLogs(id)
}, { immediate: true })

// The details over the queue never show the own registration: its tile opens 我的排队.
const isOwnDetail = computed(() => {
  const detail = selectedDetail.value
  return Boolean(detail && ['registration', 'registrationLog'].includes(detail.kind) &&
    isMarkedRegistration(detail.registration))
})

const ownAccountRegistration = computed(() => (
  ownDetail.value && accountSessionActive.value
    ? accountQueueRegistrationFor(ownDetail.value.registration)
    : null
))

// What the top of a registration's menu says, as the terminal's RegistrationMenuMain (2026-12-22):
// the state in bold (待签到, 暂时离开, 将轮空一次, 将暂缓一次), or the time where there is none, with
// the turns missed; under it the time, who it plays with or its play preference; then the notes.
// 我的排队 adds the place, as the queue is not behind it there as it is behind a dialog.
function registrationMenuView(detail) {
  if (!detail || !['registration', 'registrationLog'].includes(detail.kind)) return null
  const { registration, machine } = detail
  const own = isMarkedRegistration(registration)
  const pending = registration.onlineRegistrationPendingCheckIn
  const absence = pending ? null : absenceLabel(registration, false)
  let stateLine = ''
  if (detail.isPlaying) {
    const status = queuePlayingStatus(machine, terminalOnline.value, currentTime.value)
    stateLine = !terminalOnline.value ? '队列状态待更新' : status === '刚刚开始' ? '本轮刚刚开始' : status || '正在游玩'
  } else if (!registration.temporarilyAway) {
    stateLine = positionEstimateText(detail.estimatedWaitMinutes, detail.locationRegistrations, machine, detail.estimateUncertain)
  }
  const head = pending ? { text: '待签到', tone: 'online' } : absence ? { text: absence, tone: 'absence' } : null
  const headline = [head || { text: stateLine, tone: '' }]
  if (registration.temporaryAwaySkippedTurns > 0 && !pending) {
    headline.push({ text: `已轮空 ${registration.temporaryAwaySkippedTurns} 次`, tone: 'absence' })
  }
  if (registration.noShowCount > 0) headline.push({ text: `未到场 ${registration.noShowCount} 次`, tone: 'noshow' })
  const notes = []
  const add = (parts, tone = '') => {
    if (!parts) return
    const note = typeof parts === 'string' ? { before: parts, highlighted: '', after: '' } : parts
    if (note.before || note.highlighted || note.after) notes.push({ ...note, tone })
  }
  if (pending) add(detailCheckInLimitParts(detail), 'online')
  if (registration.noShowCount > 0) add(NO_SHOW_CLEARS_NOTE)
  add(accountPairedQueueStatusParts(accountQueueRegistrationFor(registration)))
  add(detailArrangementSentence(detail))
  add(detailSoloPassParts(detail))
  if (!detail.isPlaying) {
    if (positionEstimateUncertain(detail.estimatedWaitMinutes, detail.locationRegistrations, machine, detail.estimateUncertain)) {
      add(uncertainEstimateNote('这份登记', detail.estimateUpper))
    }
    add(earlierThanAheadNote({ ...detail, kind: 'registration' }))
    add(registrationOnlineMissingNote(detail))
  }
  return {
    name: registration.displayId,
    qq: registration.qqNumber || '',
    // Without a QQ number to show, a temporary registration says so, as on the phone and the terminal.
    temporary: registration.registrationType === 'TEMPORARY',
    tone: pending ? 'online' : registration.noShowCount > 0 && !absence ? 'noshow' : '',
    headline,
    seconds: [
      head ? stateLine : '',
      registrationPartnerText({ ...detail, kind: 'registration' }) || preferenceLabel(registration),
      own ? formatMiddleDots(`${machine.name} 的${compactMiddleDots(detail.locationLabel).replace('·固定组合', '')}`) : ''
    ].filter(Boolean),
    notes
  }
}

const ownMenuView = computed(() => registrationMenuView(ownDetail.value))
const detailMenuView = computed(() => (selectedDetail.value?.kind === 'registration' ? registrationMenuView(selectedDetail.value) : null))

// The menu of a position, as the terminal's (PositionMenu): the time in bold, 固定组合 or who is
// expected to join, the notes, and its registrations in the machine's waiting order.
const positionMenuView = computed(() => {
  const detail = selectedDetail.value
  if (detail?.kind !== 'position') return null
  const { machine, registrations, isPlaying } = detail
  const overtime = isPlaying && playingOvertime(machine)
  const status = isPlaying ? queuePlayingStatus(machine, terminalOnline.value, currentTime.value) : ''
  const notes = []
  if (overtime) notes.push({ text: '本轮已超过 20 分钟，请确认游玩是否已结束。', tone: 'absence' })
  if (!isPlaying) {
    if (positionEstimateUncertain(detail.estimate, registrations, machine, detail.estimateUncertain)) {
      notes.push({ text: uncertainEstimateNote('这个位置', detail.estimateUpper), tone: '' })
    }
    notes.push({ text: earlierThanAheadNote(detail), tone: '' }, { text: positionOnlineMissingNote(detail), tone: '' })
  }
  const order = isPlaying ? [] : ownWaitingPositions(machine).flatMap((position) => position.registrations)
    .map((registration) => registration.registrationId)
  const alone = registrations.length === 1
  return {
    title: compactMiddleDots(detail.title).replace('·固定组合', ''),
    headline: !isPlaying
      ? positionEstimateText(detail.estimate, registrations, machine, detail.estimateUncertain)
      : !terminalOnline.value ? '队列状态待更新' : status === '刚刚开始' ? '本轮刚刚开始' : status || '正在游玩',
    tone: overtime ? 'absence' : '',
    second: !alone && registrations.every((registration) => registration.fixedPair)
      ? '固定组合'
      : detail.commonPlayPreview ? `预计与“${detail.commonPlayPreview.displayId}”共同游玩` : '',
    notes: notes.filter((note) => note.text),
    members: registrations.map((registration) => {
      const at = order.indexOf(registration.registrationId)
      const absence = absenceLabel(registration, false)
      const state = registration.onlineRegistrationPendingCheckIn
        ? { text: '待签到', tone: 'online' }
        : absence
          ? { text: absence, tone: 'absence' }
          : registration.noShowCount > 0
            ? { text: `未到场 ${registration.noShowCount} 次`, tone: 'noshow' }
            : alone ? { text: preferenceLabel(registration), tone: 'plain' } : null
      return { registration, order: at < 0 ? '' : `顺序 ${at + 1}`, state }
    })
  }
})

// The round buttons of 我的排队, in the order of the terminal's registration menu.
const ownOperations = computed(() => ownOperationsOf(ownAccountRegistration.value))

// The same buttons on the card of the home page, without names as in the phone app (maintainer
// 2026-11-29: “下方可以去掉文字”). Awaiting check-in the big button above is 扫码签到, and 退出排队 is
// on the registration's own page.
const homeOwnOperations = computed(() => {
  const location = markedSelfLocation.value
  if (!location || !accountSessionActive.value || !terminalOnline.value) return []
  const registration = accountQueueRegistrationFor(location.registration)
  return registration?.online_registration_pending_check_in ? [] : ownOperationsOf(registration)
})

// An operation chosen on the card: the registration's page opens and the operation on it, so that
// 返回 leads back the same way as from the page's own buttons.
const homeOperationPending = ref('')
function runHomeOperation(key) {
  homeOperationPending.value = key
  openOwnRegistration()
}
watch([ownAccountRegistration, homeOperationPending], async ([registration, key]) => {
  if (!registration || !key) return
  homeOperationPending.value = ''
  await nextTick()
  ownOperations.value.find((operation) => operation.key === key)?.run()
}, { flush: 'post' })

function ownOperationsOf(registration) {
  if (!registration) return []
  const reason = (mode) => Boolean(detailActionUnavailableReason(registration, mode))
  const operations = []
  // Awaiting check-in there is 扫码签到 beside 退出排队 instead (ownCheckInShown).
  if (!registration.online_registration_pending_check_in) {
    if (registration.machine_capacity > 1 || accountPairedMachineName(registration)) {
      operations.push({
        key: 'preference',
        icon: 'change-preference',
        label: '更改游玩偏好',
        off: reason('preference'),
        run: openOwnPreference
      })
    }
    if (registration.position !== 'PLAYING') {
      const others = detailOtherMachines(registration)
      operations.push({
        key: 'transfer',
        icon: 'transfer',
        label: transferEntryLabel(others),
        off: Boolean(detailTransferUnavailableReason(registration)),
        run: openOwnTransfer
      })
    }
    const cancel = registration.deferred_once
      ? ['cancel_defer', '取消暂缓一次']
      : registration.skips_one_turn
        ? ['cancel_skip_one_turn', '取消轮空一次']
        : registration.temporarily_away ? ['cancel_temporary_leave', '取消暂时离开'] : null
    if (cancel) {
      operations.push({
        key: cancel[0],
        icon: 'postpone',
        label: cancel[1],
        off: reason(cancel[0]),
        run: () => {
          cancelDetailPostponement(cancel[0])
          afterOwnSubmit()
        }
      })
    } else if (registration.position !== 'PLAYING') {
      operations.push({ key: 'postpone', icon: 'postpone', label: '延后游玩', off: reason('postpone'), run: openOwnPostpone })
    }
  }
  operations.push({
    key: 'leave',
    icon: 'leave-queue',
    label: '退出排队',
    danger: true,
    off: reason('leave'),
    run: () => requestDetailAction('leave')
  })
  return operations
}

// 扫码签到 and 退出排队 side by side, as the terminal's menu of an online registration awaiting
// check-in has them.
const ownCheckInShown = computed(() => ownAccountRegistration.value?.online_registration_pending_check_in === true)

// Why the buttons are grey, under them, as the terminal says it (现场终端暂时离线……); once only,
// where the operations of the band wait for the same.
const ownOperationsReason = computed(() => {
  const registration = ownAccountRegistration.value
  if (!registration || detailActionError.value) return ''
  if (ownBandActions.value?.gate?.kind === 'reason') return ''
  if (registration.machine_operational === false) return STOPPED_MACHINE_ACTION_NOTICE
  return detailActionUnavailableReason(registration, 'leave')
})

// The progress line while a command on the own registration runs.
const ownRunNotice = computed(() => {
  const run = queueCommandRun.value
  const registrationId = ownDetail.value?.registration.registrationId
  return run && registrationId && run.registrationId === registrationId ? detailActionNoticeText.value : ''
})

// --- 玩家操作现场队列 (1.4.0; playerQueueActions.js, mockups W1–W5) -------------------------------

// What the account's queue says of these operations, or null where none is offered: signed out,
// not queueing, switched off by the venue, or a server or terminal without the feature (plan 2.4).
const playerQueueAccess = computed(() => (
  accountSessionActive.value && queueRevision.value !== null
    ? readPlayerQueueAccess(playerAccountQueueState.value?.queue)
    : null
))

function playerQueueView(machine, registrations, isPlaying) {
  return positionActions({
    access: playerQueueAccess.value,
    machine,
    registrations,
    isPlaying,
    extras: registrationExtras.value,
    nowMillis: currentTime.value,
    terminalOnline: terminalOnline.value,
    busy: playerQueueActionRun.value !== null,
    closingGrace: businessHoursClosingGrace.value
  })
}

// The parts the position dialog adds over the registrations (W1, W2, W4).
const selectedPositionActions = computed(() => {
  const detail = selectedDetail.value
  return detail?.kind === 'position' ? playerQueueView(detail.machine, detail.registrations, detail.isPlaying) : null
})

// The band of 我的排队 (maintainer 2026-12-22: “网页端点击自己的登记，也应该有一定的终端远程控制功能”):
// 结束本轮, 撤回至等待顺序, and where 补入至游玩位置 and 推进至此位置 are done (ownActions).
const ownBandActions = computed(() => {
  const detail = ownDetail.value
  if (!detail?.machine || !ownAccountRegistration.value || ownCheckInShown.value) return null
  return ownActions({
    access: playerQueueAccess.value,
    machine: detail.machine,
    registration: detail.registration,
    isPlaying: detail.isPlaying,
    extras: registrationExtras.value,
    nowMillis: currentTime.value,
    terminalOnline: terminalOnline.value,
    busy: playerQueueActionRun.value !== null,
    closingGrace: businessHoursClosingGrace.value
  })
})

function startOwnEndRound() {
  const machine = ownDetail.value?.machine
  if (machine) startPlayerQueueAction('endRound', { machine, registrations: machine.playing, isPlaying: true, fromOwn: true })
}

function startOwnCorrection() {
  const detail = ownDetail.value
  if (detail) startPlayerQueueAction('withdraw', { machine: detail.machine, registrations: [detail.registration], isPlaying: true, fromOwn: true })
}

// The confirmation open now: the steps taken (the last is shown) and what the player saw when
// it was opened, which must still hold when it is sent (plan 4.1): the machine, the chosen
// registrations, the playing ones and those who would enter next.
const playerQueueAction = ref(null)

function registrationIdsOf(registrations) {
  return registrations.map((registration) => registration.registrationId)
}

function sameRegistrationIds(first, second) {
  return first.length === second.length && first.every((id, index) => id === second[index])
}

function startPlayerQueueAction(kind, { machine = null, registrations = null, isPlaying = null, fromOwn = false } = {}) {
  const detail = selectedDetail.value
  const targetMachine = machine || detail?.machine
  const targetRegistrations = registrations || detail?.registrations
  const canStartEmptyPosition = kind === 'enterPlaying'
  if (!targetMachine || (!targetRegistrations?.length && !canStartEmptyPosition) || playerQueueActionRun.value) return
  detailActionError.value = ''
  playerQueueAction.value = {
    steps: [{ kind }],
    fromOwn,
    machineId: targetMachine.id,
    isPlaying: Boolean(isPlaying ?? detail?.isPlaying),
    registrations: targetRegistrations,
    registrationIds: registrationIdsOf(targetRegistrations),
    playingIds: registrationIdsOf(targetMachine.playing),
    nextIds: registrationIdsOf(nextWaitingGroup(targetMachine, registrationExtras.value))
  }
}

function startPositionCorrection() {
  const action = selectedPositionActions.value?.correction?.action
  startPlayerQueueAction(action === 'ADVANCE_TO_WAITING_POSITION' ? 'advance' : 'withdraw')
}

// --- 1.4.1 (tmp/claude-work/fix-1.4.1-spec.md 二, 四) ------------------------------------------------

// The parts the details of another player's registration add (spec 二.2 and 四).
const selectedRegistrationActions = computed(() => {
  const detail = selectedDetail.value
  if (detail?.kind !== 'registration') return null
  return registrationActions({
    access: playerQueueAccess.value,
    machine: detail.machine,
    registration: detail.registration,
    isPlaying: detail.isPlaying,
    extras: registrationExtras.value,
    nowMillis: currentTime.value,
    terminalOnline: terminalOnline.value,
    busy: playerQueueActionRun.value !== null,
    closingGrace: businessHoursClosingGrace.value
  })
})

// The registration alone: the request names this one (registration_ids), and the confirmations
// speak of one (group false).
function startRegistrationAction(kind) {
  const detail = selectedDetail.value
  if (detail?.kind !== 'registration') return
  // 这名玩家未到场 reports a fixed pair together, as the terminal does (review 2026-12-16).
  const registrations = kind === 'noShow' ? noShowRegistrationsOf(detail.machine, detail.registration) : [detail.registration]
  startPlayerQueueAction(kind, { machine: detail.machine, registrations, isPlaying: detail.isPlaying })
}

function startRegistrationCorrection() {
  const action = selectedRegistrationActions.value?.correction?.action
  startRegistrationAction(action === MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND ? 'moveIntoPlaying' : 'withdraw')
}

// 结束本轮 of the position dialog, on the playing position and on 位置 A1 alike: the playing
// position's confirmation (spec 二.1).
function startPositionEndRound() {
  const machine = selectedDetail.value?.machine
  if (machine) startPlayerQueueAction('endRound', { machine, registrations: machine.playing, isPlaying: true })
}

// 结束本轮 in place of a machine's 新登记预计等待 (spec 二.3), or null.
function machineRoundView(machine) {
  const enter = enterPlayingButton({
    access: playerQueueAccess.value,
    machine,
    extras: registrationExtras.value,
    terminalOnline: terminalOnline.value,
    busy: playerQueueActionRun.value !== null
  })
  if (enter) return enter
  return machineRoundButton({
    access: playerQueueAccess.value,
    machine,
    nowMillis: currentTime.value,
    terminalOnline: terminalOnline.value,
    busy: playerQueueActionRun.value !== null,
    closingGrace: businessHoursClosingGrace.value
  })
}

// Usable, its confirmation; grey, why: 在现场扫码后可以操作, or the reason in a dialog.
function tapMachineRound(machine) {
  const button = machineRoundView(machine)
  if (!button) return
  if (button.enabled) {
    startPlayerQueueAction(button.action === ENTER_PLAYING_POSITION ? 'enterPlaying' : 'endRound', {
      machine,
      registrations: button.action === ENTER_PLAYING_POSITION ? [] : machine.playing,
      isPlaying: true
    })
    return
  }
  if (button.gate?.kind === 'scan') showOnSiteGate()
  else playerQueueGate.value = {
    kind: 'reason',
    title: button.title || '结束本轮',
    icon: button.icon || 'end-round',
    text: button.gate?.text || button.reason
  }
}

// 在现场扫码后可以操作 on a tap of a grey button (spec 二.4), or why 结束本轮 of a machine's heading
// is grey: { kind: 'scan' } or { kind: 'reason', title, icon, text }; over the page or in place of
// the details it came from, which 关闭 shows again.
const playerQueueGate = ref(null)

function showOnSiteGate() {
  playerQueueGate.value = { kind: 'scan' }
}

// The page the scan of 在现场扫码后可以操作 comes back to (spec 二.5): { kind: home | mine |
// position | registration, … }, kept by the scan page for the code's page across its reload.
const onSiteConfirmTarget = ref(null)
// Its result ({ ok, title, text }), in the details it came back to, where the gate was.
const onSiteConfirmNotice = ref(null)

function currentOnSiteConfirmTarget() {
  if (pageRoute.name === 'mine') return { kind: 'mine' }
  const detail = selectedDetail.value
  if (detail?.kind === 'position') {
    return { kind: 'position', machineId: detail.machine.id, isPlaying: detail.isPlaying, positionId: detail.positionId ?? null }
  }
  if (detail?.kind === 'registration' && detail.registration.registrationId) {
    return { kind: 'registration', registrationId: detail.registration.registrationId }
  }
  return { kind: 'home' }
}

// The details stay open behind the scan page: 返回 there comes back to them.
function startOnSiteConfirmScan() {
  onSiteConfirmTarget.value = currentOnSiteConfirmTarget()
  onSiteConfirmNotice.value = null
  playerQueueGate.value = null
  openPage('scan/confirm')
}

// Back from that scan, once the queue and the account's queue are read: the details it was
// opened from with the result where the gate was; elsewhere the result is the banner.
function showOnSiteConfirmation({ result, target }) {
  const outcome = onSiteConfirmationOutcome(result, playerQueueAccess.value)
  if (reopenOnSiteConfirmTarget(target)) {
    onSiteConfirmNotice.value = outcome
    return
  }
  addOperationFeedback(outcome.ok ? 'success' : 'error', outcome.title, outcome.text)
}

function reopenOnSiteConfirmTarget(target) {
  if (pageRoute.name !== 'home') return false
  if (target?.kind === 'position') {
    const machine = machines.value.find(({ id }) => id === target.machineId)
    if (!machine) return false
    if (target.isPlaying) {
      if (!machine.playing.length) return false
      openPosition(machine, null)
      return true
    }
    const position = machine.waitingPositions.find(({ positionId }) => positionId === target.positionId)
    if (!position) return false
    openPosition(machine, position)
    return true
  }
  if (target?.kind === 'registration') {
    const location = registrationLocations.value.find(({ registration }) => registration.registrationId === target.registrationId)
    if (!location || isOwnLocation(location.registration)) return false
    openRegistration(
      location.machine,
      location.registration,
      location.label,
      location.kind === 'PLAYING' ? null : location.estimate,
      location.kind !== 'PLAYING' && location.estimateUncertain,
      location.registrations,
      location.commonPlayPreview,
      location.kind === 'PLAYING'
    )
    return true
  }
  return false
}

// What the open confirmation shows, from the queue as the page holds it now; the registrations
// as they were seen when one of them has left meanwhile (the send then says the queue changed).
const playerQueueActionView = computed(() => {
  const action = playerQueueAction.value
  if (!action) return null
  const machine = machines.value.find(({ id }) => id === action.machineId)
  if (!machine) return null
  const all = [...machine.playing, ...machine.waitingPositions.flatMap((position) => position.registrations)]
  const current = action.registrationIds.map((id) => all.find((registration) => registration.registrationId === id)).filter(Boolean)
  const next = nextWaitingGroup(machine, registrationExtras.value)
  // A preview can span more than one displayed position.
  const nextIds = new Set(next.map((registration) => registration.registrationId))
  const nextIndex = machine.waitingPositions.findIndex(({ registrations }) => nextIds.size > 0 &&
    registrations.length === nextIds.size && registrations.every(({ registrationId }) => nextIds.has(registrationId)))
  return {
    step: action.steps[action.steps.length - 1],
    machine,
    registrations: current.length === action.registrationIds.length ? current : action.registrations,
    isPlaying: action.isPlaying,
    next,
    nextName: nextIndex >= 0 ? `位置 ${machine.id}${nextIndex + 1}` : '',
    pairedMachineName: machine.pairedMachineId ? machineNameById(machine.pairedMachineId) : '',
    // 移除本轮玩家的登记并开始下一轮 is not offered over the player's own registration (positionActions).
    removeCurrent: playerQueueView(machine, machine.playing, true)?.endRound?.removeCurrent !== false,
    unchanged: current.length === action.registrationIds.length &&
      sameRegistrationIds(registrationIdsOf(machine.playing), action.playingIds) &&
      sameRegistrationIds(registrationIdsOf(next), action.nextIds)
  }
})

const playerQueueAllowDefer = computed(() => (
  playerAccountQueueState.value?.queue?.queue_rules?.allow_defer_one_round !== false
))
const playerQueueBusy = computed(() => playerQueueActionRun.value !== null)

function goPlayerQueueAction(kind, extra = {}) {
  const action = playerQueueAction.value
  if (action) playerQueueAction.value = { ...action, steps: [...action.steps, { kind, ...extra }] }
}

// 取消 and 返回: one step back; from the first, back to the position (or 我的排队).
function backPlayerQueueAction() {
  const action = playerQueueAction.value
  if (!action) return
  playerQueueAction.value = action.steps.length > 1 ? { ...action, steps: action.steps.slice(0, -1) } : null
}

// Sent from the queue as the page holds it now, after checking that what the player confirmed
// still holds; the page goes back to the queue and the banner follows the terminal (W5).
function submitPlayerQueueAction({ action, resolution = null }) {
  const pinned = playerQueueAction.value
  const view = playerQueueActionView.value
  if (!pinned || playerQueueActionRun.value) return
  playerQueueAction.value = null
  if (!pinned.fromOwn) closeDetail()
  const gate = accessGate(playerQueueAccess.value, { terminalOnline: terminalOnline.value })
  if (!playerQueueAccess.value || gate) {
    addOperationFeedback('error', '操作未完成', gate?.text || QUEUE_CHANGED_TEXT, true)
    return
  }
  if (!view?.unchanged || queueRevision.value === null) {
    addOperationFeedback('error', '操作未完成', QUEUE_CHANGED_TEXT, true)
    return
  }
  sendPlayerQueueAction({
    accountApiUrl: PLAYER_ACCOUNT_API_URL,
    commandApiBase: QUEUE_ONLINE_COMMAND_API_BASE,
    csrfHeaders: detailAccountCsrfHeaders,
    request: playerVenueRequestFor(playerVenue.value),
    body: playerQueueActionBody({
      action,
      machine: view.machine,
      queueId: queueId.value,
      queueRevision: queueRevision.value,
      machineConfigurationRevision: machineConfigurationRevision.value,
      registrationIds: pinned.registrationIds,
      noShowResolution: resolution
    }),
    title: successTitle(action, { startsNext: pinned.nextIds.length > 0 })
  })
}

// While the terminal has not answered: a blue banner in place of the others, without 关闭.
const playerQueueRunBanner = computed(() => {
  const run = playerQueueActionRun.value
  return run ? { title: '等待现场终端处理', detail: run.confirming ? CONFIRMING_OPERATION_NOTICE : SUBMITTED_NOTICE } : null
})

// The terminal uploads its new queue a moment after it has done the command, so one reading at
// once often still gets the old queue: it is read again 1.5, 2.5 and 4 seconds later, each after
// the one before, as the player app does (VenueRepository.refreshAfterChange), besides the reading
// every 10 seconds. None of them is lost to a reading in flight (requestQueueReload).
const QUEUE_FOLLOW_UP_DELAYS_MS = [1500, 2500, 4000]
let queueFollowUpTimer = null

function refreshQueueAfterChange() {
  if (queueFollowUpTimer) window.clearTimeout(queueFollowUpTimer)
  queueFollowUpTimer = null
  requestQueueReload()
  const followUp = (index) => {
    if (index >= QUEUE_FOLLOW_UP_DELAYS_MS.length) {
      queueFollowUpTimer = null
      return
    }
    queueFollowUpTimer = window.setTimeout(() => {
      requestQueueReload()
      followUp(index + 1)
    }, QUEUE_FOLLOW_UP_DELAYS_MS[index])
  }
  followUp(0)
}

watch(playerQueueActionOutcome, (outcome) => {
  if (!outcome) return
  if (outcome.kind === 'success' || outcome.kind === 'pending') addOperationFeedback(outcome.kind, outcome.title, outcome.detail)
  else addOperationFeedback(outcome.kind, outcome.title, outcome.detail, true)
  if (outcome.loginRequired) handlePlayerAccountSession(null)
  else refreshLoggedInPlayerQueue()
  refreshQueueAfterChange()
})

// The way chosen on the 延后游玩 page and what it will do; confirmed on the page itself, as the
// terminal's dialog (2026-12-22).
const ownPostponePrompt = computed(() => {
  const registration = ownAccountRegistration.value
  const mode = detailActionMode.value
  if (!registration || !POSTPONE_CONFIRMATION_MODES.includes(mode)) return null
  const prompt = detailActionPrompt(registration, mode)
  return prompt ? { ...prompt, ...postponeDialog({ registration, partnerName: ownPartnerName.value, mode }) } : null
})

// The other registration of the own fixed pair, where the page knows its name.
const ownPartnerName = computed(() => fixedPartnerName(ownDetail.value?.registration) || '')

function chooseOwnPostpone(card) {
  if (card.reason) {
    detailActionError.value = card.reason
    return
  }
  openDetailAction(card.mode)
}

function confirmOwnPostpone() {
  const registration = ownAccountRegistration.value
  const prompt = ownPostponePrompt.value
  if (!registration || !prompt) {
    detailActionError.value = '请先选择延后方式。'
    return
  }
  submitDetailQueueAction(registration, prompt.operation, prompt.extra || {})
  afterOwnSubmit()
}

const ownPostponeCards = computed(() => {
  const registration = ownAccountRegistration.value
  if (!registration) return []
  return postponeChoiceCards(
    playerAccountQueueState.value?.queue?.queue_rules,
    (mode) => detailActionUnavailableReason(registration, mode)
  )
})

function openOwnPreference() {
  const registration = ownAccountRegistration.value
  if (!registration) return
  openDetailPreferenceAction(registration)
  if (detailActionMode.value === 'preference') openPage('mine/preference')
}

function openOwnTransfer() {
  const registration = ownAccountRegistration.value
  if (!registration) return
  requestDetailTransfer(registration)
  // One page with the machines as a radio list and 取消／确认, as the terminal (2026-12-22); with
  // one other machine it comes chosen.
  if (detailActionMode.value === 'transfer') openPage('mine/transfer')
}

function openOwnPostpone() {
  requestDetailAction('postpone')
  if (detailActionMode.value === 'postpone') openPage('mine/postpone')
}

function openOwnRename() {
  requestDetailAction('rename')
  if (detailActionMode.value === 'rename') openPage('mine/rename')
}

function openFriendPair() {
  const registration = ownAccountRegistration.value
  if (!registration) return
  const entry = detailFriendPairEntry(registration)
  if (entry.reason) {
    detailActionError.value = entry.reason
    return
  }
  requestDetailFriendPair(registration)
  if (detailActionMode.value === 'friend_pair') openPage('mine/friend')
}

// The chosen machine's confirmation, shown on the 转至其他机台 page itself.
const ownTransferPrompt = computed(() => {
  const registration = ownAccountRegistration.value
  if (!registration || detailActionMode.value !== 'transfer' || !detailActionTargetMachineId.value) return null
  const prompt = detailTransferPrompt(registration)
  if (!prompt) return null
  // What becomes of the partner is a row; the rest are notes, as on the terminal.
  return {
    rows: transferRows({ registration, partnerName: ownPartnerName.value }),
    notes: prompt.details.slice(registration.fixed_pair ? 2 : 1)
  }
})

function confirmOwnTransfer() {
  const registration = ownAccountRegistration.value
  if (!registration || !ownTransferPrompt.value) {
    detailActionError.value = '请先选择要转至的机台。'
    return
  }
  const reason = detailTransferTargetReason(registration)
  if (reason) {
    detailActionError.value = reason
    return
  }
  submitDetailTransfer(registration)
  afterOwnSubmit()
}

function chooseOwnTransferTarget(row) {
  if (row.reason) {
    detailActionError.value = row.reason
    return
  }
  detailActionError.value = ''
  chooseDetailTransferTarget(row)
}

function confirmOwnPreferenceChange() {
  const registration = ownAccountRegistration.value
  if (!registration || detailPreferenceChangeIsEmpty(registration)) return
  confirmDetailPreferenceChange(registration)
  afterOwnSubmit()
}

// Once a command has been sent the operation is done here: back to 我的排队, where the progress
// line and then the result banner tell how it went. A refused one stays, saying why.
function afterOwnSubmit() {
  if (!detailActionSubmitting.value) return
  detailActionMode.value = null
  detailActionTargetMachineId.value = ''
  if (pageRoute.name !== 'mine' || !pageRoute.segments[1]) return
  // 与朋友共同游玩 lies two pages above 我的排队 (更改游玩偏好 › 与朋友共同游玩).
  const steps = pageRoute.segments[1] === 'friend' ? 2 : 1
  if ((Number(window.history.state?.maimaiQDepth) || 0) >= steps) window.history.go(-steps)
  else replacePage('mine')
}

// ← 返回 of 我的排队 and its pages: back as the browser goes.
function ownPageBack() {
  const sub = pageRoute.segments[1] || ''
  leavePage(sub === 'friend' ? 'mine/preference' : sub ? 'mine' : '')
}

// The last confirmation of an operation, a dialog over its page as on the terminal.
const ownConfirmation = computed(() => {
  const registration = ownAccountRegistration.value
  const mode = detailActionMode.value
  if (!registration || !mode) return null
  if (mode === 'leave') {
    const prompt = detailActionPrompt(registration, mode)
    if (!prompt) return null
    return {
      ...leaveDialog({ registration, partnerName: ownPartnerName.value }),
      title: prompt.title,
      icon: 'leave-queue',
      danger: true,
      run: () => {
        submitDetailQueueAction(registration, prompt.operation, prompt.extra || {})
        afterOwnSubmit()
      }
    }
  }
  if (mode === 'release_pair') {
    return {
      ...releasePairDialog({ registration, partnerName: ownPartnerName.value, preference: detailActionPreference.value }),
      title: detailReleasePairPrompt(registration).title,
      icon: 'dissolve-pair',
      run: () => {
        submitDetailPreferenceChange(registration)
        afterOwnSubmit()
      }
    }
  }
  return null
})

function cancelOwnConfirmation() {
  const mode = detailActionMode.value
  detailActionError.value = ''
  if (POSTPONE_CONFIRMATION_MODES.includes(mode)) detailActionMode.value = 'postpone'
  else if (mode === 'release_pair') detailActionMode.value = 'preference'
  else if (mode === 'transfer' && pageRoute.segments[1] === 'transfer') detailActionTargetMachineId.value = ''
  else {
    detailActionMode.value = null
    detailActionTargetMachineId.value = ''
  }
}

// The mode each page of an operation belongs to; a page reached without it (the browser's
// forward button, a link) goes back to 我的排队.
const OWN_PAGE_MODES = {
  preference: ['preference', 'release_pair'],
  transfer: ['transfer'],
  postpone: ['postpone', ...POSTPONE_CONFIRMATION_MODES],
  rename: ['rename'],
  friend: ['friend_pair'],
  log: [null]
}

watch(() => pageRoute.path, (path, previousPath = '') => {
  if (path !== previousPath) playerVenuePickerOpen.value = false
  const [name, sub = ''] = pageRoute.segments
  const [previousName, previousSub = ''] = String(previousPath).split('/')
  onlineJoinVisible.value = name === 'join'
  if (name !== 'join') onlineJoinClosingWarning.value = null
  playerAccountDialogVisible.value = name === 'account'
  if (name === 'mine') {
    if (previousName === 'mine' && previousSub !== sub && !sub) {
      // Back from an operation: nothing of it stays open.
      detailActionMode.value = null
      detailActionTargetMachineId.value = ''
      detailActionError.value = ''
    }
    // Back from 与朋友共同游玩 to 更改游玩偏好, with the choices kept.
    if (sub === 'preference' && previousSub === 'friend' && detailActionMode.value === 'friend_pair') {
      detailActionMode.value = 'preference'
    }
    syncOwnDetail()
    // Reached without its entry (the browser's forward button): back to 我的排队, the entry
    // before it, rather than a second entry of 我的排队.
    if (sub && OWN_PAGE_MODES[sub] && !OWN_PAGE_MODES[sub].includes(detailActionMode.value) && sub !== 'log') {
      leavePage('mine')
    }
    return
  }
  // An address of no page shows the queue as the queue.
  if (!knownPage.value) {
    replacePage('')
    return
  }
  // Signed in on the account page from 加入排队: the join starts again with the own profile.
  if (name === 'join' && previousName === 'account' && selfProfile.value &&
    onlineJoinAudience.value === 'OTHER' && onlineJoinStep.value === 'LOOKUP') {
    openOnlineJoin()
  }
  if (previousName === 'mine' && isOwnDetail.value) closeDetail()
  if (name === 'log' && previousName !== 'log') loadCurrentLogs(true)
  if (name === 'venue' && previousName !== 'venue') {
    loadClientVersions()
    loadMobileDownload()
  }
})

watch(markedSelfLocation, () => {
  if (pageRoute.name === 'mine') syncOwnDetail()
})

// ---------------------------------------------------------------- 加入排队
function startJoin(machine = null) {
  if (!onlineRegistrationAvailable.value) {
    closeDetail()
    joinUnavailableVisible.value = true
    return
  }
  // A signed-in player (or a kept profile) already in the queue is told so first, as the terminal does.
  if (selfProfile.value && markedSelfLocation.value) {
    closeDetail()
    alreadyQueuedVisible.value = true
    return
  }
  onlineJoinPresetMachineId.value = machine?.id || ''
  closeDetail()
  openPage('join')
  openOnlineJoin()
}

const alreadyQueuedText = computed(() => {
  const location = markedSelfLocation.value
  if (!location) return ''
  return `你已经有一份有效登记，不能重复加入。“${location.registration.displayId}”当前在 ${location.machine.name} 的${selfPlaceText(location)}。`
})

function alreadyQueuedForOther() {
  alreadyQueuedVisible.value = false
  onlineJoinPresetMachineId.value = ''
  openPage('join')
  beginOtherOnlineJoin()
}

function alreadyQueuedOpenOwn() {
  alreadyQueuedVisible.value = false
  openOwnRegistration()
}

// Without a sign-in the first page is for both: signing in for oneself, or the QQ number of another player.
const joinPageTitle = computed(() => (
  onlineJoinAudience.value === 'OTHER' && (selfProfile.value || onlineJoinStep.value === 'CONFIRM')
    ? '为他人线上加入排队'
    : '线上加入排队'
))
// Waiting and the end have their own title in the middle (OutcomePage.vue).
const joinFormShown = computed(() => ['LOOKUP', 'CONFIRM'].includes(onlineJoinStep.value))

function leaveJoin() {
  closeOnlineJoin()
  leavePage('')
}

// The machine the confirm page selects: the one whose details opened 加入排队, else the one the
// profile joined last, else the shortest new wait; never one that cannot take a registration
// or may end after closing time (as the terminal's preselectJoinMachine).
function preselectOnlineJoinMachine(profile) {
  const options = onlineJoinMachineOptions.value
  const candidates = options.filter((machine) => machine.available && !onlineJoinLikelyAfterClosing(machine))
  const preset = options.find((machine) => (
    machine.id === onlineJoinPresetMachineId.value && machine.available
  )) || null
  const last = profile?.lastJoinedMachineId
    ? candidates.find((machine) => machine.id === profile.lastJoinedMachineId) || null
    : null
  const shortest = [...candidates].sort((first, second) => (
    (first.estimatedWaitMinutes ?? Number.MAX_SAFE_INTEGER) - (second.estimatedWaitMinutes ?? Number.MAX_SAFE_INTEGER)
  ))[0] || null
  const chosen = preset || last || shortest
  onlineJoinMachineId.value = chosen ? chosen.id : ''
  onlineJoinMachineCaption.value = !chosen
    ? ''
    : preset
      ? '已选择从机台详情进入的机台'
      : last
        ? '已选择上次加入排队的机台'
        : profile && !profile.lastJoinedMachineId
          ? '尚未加入排队，已选择新登记预计等待最短的机台'
          : '已选择新登记预计等待最短的机台'
  if (chosen) applyOnlineJoinMachine(chosen)
}

function chooseOnlineJoinMachine(machine) {
  if (machine.id === onlineJoinMachineId.value) return
  selectOnlineJoinMachine(machine)
  if (onlineJoinMachineId.value === machine.id) onlineJoinMachineCaption.value = '已改选'
}

// 上次加入 on the player card: the machine and the day, as the terminal's profile card.
const onlineJoinLastJoinedText = computed(() => {
  const profile = onlineJoinProfile.value
  if (!profile?.lastJoinedMachineId) return '尚未加入排队'
  const machine = onlineJoinMachineOptions.value.find((candidate) => candidate.id === profile.lastJoinedMachineId)
  const name = machine?.name || `机台 ${profile.lastJoinedMachineId}`
  const at = profile.lastJoinedAt ? new Date(profile.lastJoinedAt) : null
  if (!at || Number.isNaN(at.getTime())) return name
  const today = new Date(currentTime.value)
  const days = Math.round((
    new Date(today.getFullYear(), today.getMonth(), today.getDate()) -
    new Date(at.getFullYear(), at.getMonth(), at.getDate())
  ) / 86400000)
  const day = days <= 0 ? '今天' : days === 1 ? '昨天' : `${days} 天前`
  return `${name}（${day}）`
})

// Why 完成并加入排队 is grey, in the summary line above it.
const onlineJoinBlockedReason = computed(() => {
  if (onlineJoinStep.value !== 'CONFIRM') return ''
  if (!selectedOnlineJoinMachine.value?.available) return '请选择当前可以接收新登记的机台。'
  if (onlineJoinNeedsPreference.value && !['SOLO', 'OPEN_TO_JOIN'].includes(onlineJoinPreference.value)) {
    return '请先选择本次游玩偏好。'
  }
  return ''
})

// Where the new registration stands, on 线上登记已完成.
const onlineJoinResultPlace = computed(() => {
  const registrationId = onlineJoinResultRegistrationId.value
  if (!registrationId) return ''
  const location = registrationLocations.value.find(({ registration }) => registration.registrationId === registrationId)
  return location ? `${location.machine.name} 的${selfPlaceText(location)}` : ''
})

function finishOnlineJoin() {
  const registrationId = onlineJoinResultRegistrationId.value
  if (onlineJoinAudience.value === 'SELF' && registrationId) {
    openExistingOnlineRegistration({ registration_id: registrationId })
    return
  }
  closeOnlineJoin()
  returnToHome()
}

// ---------------------------------------------------------------- 更多
// 今日闭店 in 机厅与系统: the closing time of the business hours in force, as 22:00.
const venueClosesAtText = computed(() => {
  if (!businessHours.value.enabled) return ''
  const closesAt = parseDate(businessHours.value.closesAt)
  if (!closesAt) return ''
  return `${String(closesAt.getHours()).padStart(2, '0')}:${String(closesAt.getMinutes()).padStart(2, '0')}`
})

// 最后上报 of the terminal: when the queue on this page was taken.
const terminalLastReportText = computed(() => {
  const at = parseDate(capturedAt.value)
  if (!at) return ''
  return `${String(at.getHours()).padStart(2, '0')}:${String(at.getMinutes()).padStart(2, '0')}`
})

const logPageText = {
  rowMeta: (event) => logRowMeta(event),
  isSelf: (event) => eventIsMarkedSelf(event),
  isSelfSubject: (subject) => isSelfLogSubject(subject)
}

// The opened entry goes with the page it was opened on.
watch(() => `${pageRoute.name}/${pageRoute.segments.join('/')}`, () => {
  openedLogEntry.value = null
})

onBeforeUnmount(() => {
  if (myCardObserver) myCardObserver.disconnect()
})

function closeAccountPage() {
  closePlayerAccount()
  leavePage('')
}

// 确认在现场终端操作 (终端操作前扫码认证): the token of ?operation_confirmation=, while its page is
// shown. Leaving the page drops the parameter, so that a reload shows the queue.
const operationConfirmationToken = ref('')

function leaveOperationConfirmation() {
  operationConfirmationToken.value = ''
  const url = new URL(window.location.href)
  url.searchParams.delete('operation_confirmation')
  url.searchParams.delete('venue')
  window.history.replaceState(window.history.state, '', `${url.pathname}${url.search}${url.hash}`)
}

// Signed in from its page: back to it, which reads the confirmation again.
watch(playerAccount, (account) => {
  if (account && operationConfirmationToken.value && pageRoute.name === 'account') closeAccountPage()
})

// Escape closes what lies on top: a dialog. Pages are left with 返回 or the browser.
function handleKeydown(event) {
  if (event.key !== 'Escape') return
  if (openedLogEntry.value) closeLogEntry()
  else if (playerQueueGate.value) playerQueueGate.value = null
  else if (alreadyQueuedVisible.value) alreadyQueuedVisible.value = false
  else if (keptBindingGuideVisible.value) keptBindingGuideVisible.value = false
  else if (joinUnavailableVisible.value) joinUnavailableVisible.value = false
  else if (onlineJoinClosingWarning.value) onlineJoinClosingWarning.value = null
  else if (pendingSelfRegistration.value) pendingSelfRegistration.value = null
  else if (playerQueueAction.value) backPlayerQueueAction()
  else if (pageRoute.name === 'mine' && ownConfirmation.value) cancelOwnConfirmation()
  else if (pageRoute.name === 'home' && selectedDetail.value) {
    if (selectedDetail.value.kind === 'registrationLog') closeRegistrationLog()
    else closeDetail()
  }
}

onMounted(() => {
  const query = new URLSearchParams(window.location.search)
  if (['mobile_registration', 'on_site', 'player_profile_creation', 'account_binding',
    'operation_confirmation'].some((key) => query.has(key))) {
    pendingQrLink = parseTerminalLink(window.location.href)
    if (!pendingQrLink) {
      qrVenueError.value = qrVenueUnavailableError()
      return
    }
  }
  discoverPlayerVenueDirectory()
})

async function startVenuePage() {
  if (pendingQrLink) {
    openConfirmedQrLink(pendingQrLink)
    pendingQrLink = null
    if (mobileRegistrationToken.value || onSiteCode.value || mobileProfileCreationToken.value) return
  }
  const serial = queueLoadSerial
  // Back from the on-site code of a player already queueing (contract 五.2), or from the scan of
  // 在现场扫码后可以操作 (spec 二.5): shown once the queue and the account's queue are read.
  const onSiteConfirmed = takeOnSiteConfirmed()
  if (!selfProfile.value) restoreMarkedSelf()
  await loadQueue()
  if (serial !== queueLoadSerial) return
  if (!playerAccountSessionReady.value) await refreshLoggedInPlayerSession()
  if (serial !== queueLoadSerial) return
  // A switch inside 机厅与系统 keeps the same route and timers, but changes the terminal.
  if (pageRoute.name === 'venue') loadClientVersions()
  if (refreshTimer) return
  // A page opened directly (a bookmark, a reload) starts as its entry would.
  playerAccountDialogVisible.value = pageRoute.name === 'account'
  if (!knownPage.value) {
    replacePage('')
  } else if (pageRoute.name === 'join') {
    if (onlineRegistrationAvailable.value) openOnlineJoin()
    else replacePage('')
  } else if (pageRoute.name === 'venue') {
    loadMobileDownload()
  } else if (pageRoute.name === 'mine' && pageRoute.segments[1] && pageRoute.segments[1] !== 'log') {
    replacePage('mine')
  }
  syncOwnDetail()
  if (onSiteConfirmed) showOnSiteConfirmation(onSiteConfirmed)
  refreshTimer = window.setInterval(() => loadQueue(true), REFRESH_INTERVAL)
  clockTimer = window.setInterval(() => { currentTime.value = Date.now() }, 30000)
  document.addEventListener('visibilitychange', refreshOnReturn)
  window.addEventListener('pageshow', refreshOnReturn)
  window.addEventListener('keydown', handleKeydown)
}

onBeforeUnmount(() => {
  activeDirectoryController?.abort()
  activeVersionController?.abort()
  activeOnlineJoinProfileController?.abort()
  abortActiveLogRequests()
  abortActiveAccountRequests()
  if (refreshTimer) window.clearInterval(refreshTimer)
  if (clockTimer) window.clearInterval(clockTimer)
  queueLoadSerial += 1
  if (activeQueueController) activeQueueController.abort()
  activeQueueController = null
  document.removeEventListener('visibilitychange', refreshOnReturn)
  window.removeEventListener('pageshow', refreshOnReturn)
  if (onlineCommandTimer) window.clearTimeout(onlineCommandTimer)
  clearOperationFeedback()
  if (queueFollowUpTimer) window.clearTimeout(queueFollowUpTimer)
  window.removeEventListener('keydown', handleKeydown)
})
</script>

<template>
  <div v-if="!venueReady" class="q-app q-white">
    <div class="q-shell">
      <div v-if="qrVenueConfirmation" class="q-dim" @click.self="cancelQrVenueFlow" @keydown.esc="cancelQrVenueFlow">
        <section ref="qrDialog" class="q-dialog" role="alertdialog" aria-modal="true" aria-labelledby="qr-venue-title"
          @keydown.stop="handleQrDialogKeydown">
          <h2 id="qr-venue-title" class="q-dialog-title">切换到这个机厅？</h2>
          <div class="q-rows is-framed">
            <div class="q-r"><span>机厅名称</span><b>{{ qrVenueConfirmation.name || '未命名机厅' }}</b></div>
            <div class="q-r"><span>机厅 ID</span><b>{{ qrVenueConfirmation.code }}</b></div>
          </div>
          <div class="q-confirm-row">
            <button class="q-secondary" type="button" ref="qrCancelButton" @click="cancelQrVenueFlow">取消</button>
            <button ref="qrConfirmButton" class="q-primary" type="button" @click="selectPlayerVenue(qrVenueConfirmation)">确认并切换机厅</button>
          </div>
        </section>
      </div>
      <section v-else-if="qrVenueError" class="q-state" role="alert">
        <h2>{{ qrVenueError.title }}</h2>
        <p>{{ qrVenueError.detail }}</p>
        <button class="q-primary" type="button" @click="cancelQrVenueFlow">返回排队状态</button>
      </section>
      <header v-else-if="playerVenueSelectionRequired" class="q-top">
        <h1 class="q-venue-heading">
          <PlayerVenuePicker :directory="playerVenueDirectory" :current="null" :open="playerVenuePickerOpen"
            @toggle="playerVenuePickerOpen = !playerVenuePickerOpen" @select="selectPlayerVenue" />
        </h1>
      </header>
      <section v-else class="q-state" aria-live="polite">
        <h2 v-if="playerVenueDirectoryState === 'UNKNOWN'">正在读取机厅列表</h2>
        <template v-else>
          <template v-if="playerVenueUnavailable">
            <h2>当前没有可用的机厅</h2>
          </template>
          <template v-else>
            <h2>暂时无法读取机厅列表</h2>
            <p>请稍后重试。</p>
          </template>
          <button class="q-secondary" type="button" @click="discoverPlayerVenueDirectory">重试</button>
          <button v-if="pendingQrLink" class="q-secondary" type="button" @click="cancelQrVenueFlow">返回排队状态</button>
        </template>
      </section>
    </div>
  </div>
  <MobileRegistrationFlow v-else-if="mobileRegistrationToken || onSiteCode" :token="mobileRegistrationToken"
    :on-site-code="onSiteCode" :on-site-machine="onSiteMachine"
    :request="playerVenueRequestFor(playerVenue)" />
  <MobileProfileCreationFlow v-else-if="mobileProfileCreationToken" :token="mobileProfileCreationToken"
    :request="playerVenueRequestFor(playerVenue)" />
  <div v-else class="q-app" :class="{ 'q-white': pageIsWhite }">
    <div class="q-shell">

      <!-- 下拉刷新 on the queue and the log (the player app's 排队状态 and 操作日志 tabs). -->
      <QueuePullRefresh v-if="pullRefreshOffered" :refresh="pullRefresh" />
      <div v-if="playerVenueDirectoryNotice" class="q-notice t-warn" role="status">
        <div><b>机厅列表暂时无法读取</b><span>{{ playerVenueDirectoryNotice }}</span></div>
        <button class="q-act" type="button" @click="discoverPlayerVenueDirectory">重新读取</button>
      </div>
      <!-- ============================================================ 确认在现场终端操作 -->
      <OperationConfirmationPage v-if="operationConfirmationToken && (pageRoute.name === 'home' || !knownPage)"
        :token="operationConfirmationToken" :account-api-url="PLAYER_ACCOUNT_API_URL" :signed-in="accountSessionActive"
        :csrf-headers="detailAccountCsrfHeaders" :request="playerVenueRequestFor(playerVenue)"
        @login="openPage('account')" @leave="leaveOperationConfirmation" />

      <!-- ============================================================ 首页 -->
      <template v-else-if="pageRoute.name === 'home' || !knownPage">
        <!-- 首页的操作入口 (docs/mockups/web-home-actions-2026-12.html, maintainer 2026-12-15, 己):
             信息 i (机厅与系统) and the account at the top right, one big 扫码 button that turns
             扫码签到 while the own online registration waits for its check-in, and under it 加入排队
             (the online registration's green) and 操作日志 in fixed places. ⋮ is gone. -->
        <header class="q-top">
          <div class="q-top-row">
            <h1 v-if="playerVenueDirectory?.venues?.length" class="q-venue-heading">
              <PlayerVenuePicker :directory="playerVenueDirectory" :current="playerVenueDisplay" :open="playerVenuePickerOpen"
                :disabled="Boolean(queueCommandRun || playerQueueActionRun)" @toggle="playerVenuePickerOpen = !playerVenuePickerOpen"
                @select="selectPlayerVenue" />
            </h1>
            <h1 v-else>{{ venueHeading?.name || '排队登记' }}</h1>
            <div class="q-top-actions">
              <button class="q-info-btn" type="button" aria-label="机厅与系统" @click="openPage('venue')">
                <svg viewBox="0 0 24 24" width="22" height="22" aria-hidden="true">
                  <circle cx="12" cy="12" r="9" /><path d="M12 11v5.5" /><circle class="q-info-dot" cx="12" cy="7.8" r=".6" />
                </svg>
              </button>
              <button v-if="selfProfile" class="q-account-btn" type="button" aria-label="打开玩家账户"
                @click="openPage('account')">
                <span class="q-avatar" :style="{ width: '36px', height: '36px', fontSize: '16px' }">
                  <img v-if="selfProfile.avatar_url" :src="selfProfile.avatar_url" alt="" />
                  <template v-else>{{ accountInitial }}</template>
                </span>
              </button>
              <button v-else class="q-login-btn" type="button" @click="openPage('account')">登录</button>
            </div>
          </div>
          <p class="q-top-count"><DotText :text="topCountLine" /></p>
          <div class="q-main-act">
            <button class="q-main-btn" type="button" @click="openScan">
              <!-- 扫码签到 carries the check-in icon, as on 我的排队 (an iconed operation shows its icon on
                   every button for it; maintainer 2026-12-15: “改成签到的logo吧”). -->
              <OperationIcon :name="scanCheckInDue ? 'check-in' : 'scan'" :size="22" />{{ scanCheckInDue ? SCAN_CHECK_IN_ACTION : SCAN_MAIN_ACTION }}
            </button>
            <p>{{ scanCheckInDue ? scanCheckInLine : SCAN_MAIN_LINE }}</p>
          </div>
          <div class="q-sub-acts">
            <button class="q-join-btn" :class="{ 'is-off': !onlineRegistrationAvailable }" type="button" @click="startJoin()">
              <OperationIcon name="join-queue" :size="17" />加入排队
            </button>
            <button class="q-log-btn" type="button" @click="openPage('log')">
              <OperationIcon name="log" :size="17" />操作日志
            </button>
          </div>
        </header>

        <div v-if="siteUpdateAvailable" class="q-notice t-blue">
          <div><b>网页端已更新</b><span>重新载入后使用新版本。</span></div>
          <button class="q-act" type="button" @click="applySiteUpdate">重新载入</button>
        </div>
        <div v-if="hasSnapshot && testData" class="q-notice t-warn">
          <div><b>{{ TEST_NOTICE_TITLE }}</b><span>{{ TEST_NOTICE_TEXT }}</span></div>
        </div>
        <!-- Under the title in red words and a grey sentence, as the management app's 现场终端离线
             (2026-12-22: no tinted status cards). -->
        <div v-if="hasSnapshot && (snapshotStale || loadError)" class="q-stale" role="status">
          <b>{{ loadError ? '连接已中断' : '队列数据已过期' }}</b>
          <span>{{ staleNoticeText(capturedTimeText, snapshotStale, loadError) }}</span>
        </div>
        <div v-if="hasSnapshot && (outsideBusinessHours || registrationOpen === false)" class="q-notice"
          :class="outsideBusinessHours && !(registrationOpen && !businessHoursClosingGrace) ? 't-warn' : 't-gray'">
          <div>
            <b>{{ outsideBusinessHours ? '不在营业时间' : '未使用登记排队' }}</b>
            <span v-if="outsideBusinessHours">{{ businessHoursClosingGrace
              ? '今日营业时间已结束，不再接收新登记。'
              : registrationOpen
                ? '登记排队已在营业时间外手动开启。'
                : '登记排队已关闭，可在现场终端或管理端开启。' }}</span>
            <span v-else>请按照现场顺序排队。</span>
          </div>
        </div>
        <div v-if="playerQueueRunBanner" class="q-result t-blue" role="status">
          <div><b>{{ playerQueueRunBanner.title }}</b><p><DotText :text="playerQueueRunBanner.detail" /></p></div>
        </div>
        <div v-else-if="latestFeedback" class="q-result" :class="`t-${feedbackTone(latestFeedback)}`" aria-live="polite">
          <div>
            <b><DotText :text="latestFeedback.title" /></b>
            <p><DotText :text="latestFeedback.detail" /></p>
            <button v-if="latestFeedback.retry" class="q-act" type="button" @click="retrySafeRefresh">刷新最新状态</button>
          </div>
          <button class="q-close" type="button" aria-label="关闭操作结果" @click="dismissOperationFeedback(latestFeedback.id)">
            <X :size="16" aria-hidden="true" />
          </button>
        </div>

        <!-- 我的排队 as the phone app's MyQueueCard: what it is, the state in colour, the place, and the
             round buttons under a line. -->
        <div v-if="myCard" ref="myCardElement" class="q-my" :class="`t-${myCard.tone}`">
          <component :is="myCard.opens ? 'button' : 'div'" class="q-my-main" :type="myCard.opens ? 'button' : null"
            @click="myCard.opens ? openOwnRegistration() : null">
            <span class="q-my-text">
              <span class="q-my-label">我的排队</span>
              <span v-if="myCard.name" class="q-my-name">{{ myCard.name }}</span>
              <b class="q-my-state"><DotText :text="myCard.title" /></b>
              <span v-for="line in myCard.lines" :key="line" class="q-my-line"><DotText :text="line" /></span>
            </span>
            <ChevronRight v-if="myCard.opens" class="q-chev" :size="18" aria-hidden="true" />
          </component>
          <div v-if="myCard.foot || myCard.action" class="q-my-foot">
            <span><strong v-if="myCard.footStrong">{{ myCard.footStrong }}</strong>{{ myCard.foot }}</span>
            <button v-if="myCard.action" class="q-act" type="button" @click="runMyCardAction">{{ myCard.action }}</button>
          </div>
          <div v-if="homeOwnOperations.length" class="q-my-ops">
            <button v-for="op in homeOwnOperations" :key="op.key" type="button" :class="{ 'is-danger': op.danger, 'is-off': op.off }"
              :aria-label="op.label" :title="op.label" :aria-disabled="op.off ? 'true' : null" :disabled="detailActionSubmitting"
              @click="runHomeOperation(op.key)"><span class="q-my-op-circle"><OperationIcon :name="op.icon" :size="22" /></span></button>
          </div>
        </div>

        <section v-if="!hasSnapshot" class="q-state" aria-live="polite">
          <h2>{{ loading ? '正在读取现场队列' : loadError ? '无法连接服务端' : '现场终端尚未接入' }}</h2>
          <p>{{ loading ? '正在等待终端返回最新登记状态。'
            : loadError ? '当前没有网络连接，或服务端暂时无法访问。恢复后会自动刷新。'
              : '现场终端与服务端同步后，这里会显示各机台的实时队列。' }}</p>
          <button v-if="loadError && !loading" class="q-secondary" type="button" @click="discoverPlayerVenueDirectory">重试</button>
        </section>
        <template v-else>
          <nav v-if="configuredMachineGroups.length > 1" class="q-groups" aria-label="机台分组">
            <button v-for="group in configuredMachineGroups" :key="group.id" type="button"
              :class="{ 'is-on': activeMachineGroup?.id === group.id }" :aria-pressed="activeMachineGroup?.id === group.id"
              @click="selectMachineGroup(group.id)">
              <b>{{ group.name }}</b>
              <span><DotText :text="groupSummary(group)" /></span>
            </button>
          </nav>
          <div class="q-machines" :aria-busy="loading">
            <QueueMachineCard v-for="machine in visibleMachines" :key="machine.stableId" :machine="machine" :text="machineCardText"
              @machine="openMachineDetails" @position="openPosition" @registration="openTile" @preview="openPairedPreview"
              @round="tapMachineRound" />
          </div>
        </template>

        <button v-if="myCard && myCard.opens && !myCardVisible" class="q-float" :class="`t-${myCard.tone}`" type="button"
          @click="openOwnRegistration()">
          <span><span class="q-my-label">我的排队</span><b><DotText :text="myCard.place ? `${myCard.name}·${myCard.place}` : myCard.name" /></b></span>
          <span class="q-float-right"><b><DotText :text="myCard.title" /></b><ChevronRight :size="18" aria-hidden="true" /></span>
        </button>
      </template>

      <!-- ============================================================ 自己的登记 -->
      <template v-else-if="pageRoute.name === 'mine'">
        <div class="q-nav">
          <button class="q-back" type="button" @click="ownPageBack">
            <ArrowLeft :size="18" aria-hidden="true" />返回
          </button>
        </div>
        <div v-if="playerQueueRunBanner" class="q-result t-blue" role="status">
          <div><b>{{ playerQueueRunBanner.title }}</b><p><DotText :text="playerQueueRunBanner.detail" /></p></div>
        </div>
        <div v-else-if="latestFeedback" class="q-result" :class="`t-${feedbackTone(latestFeedback)}`" aria-live="polite">
          <div>
            <b><DotText :text="latestFeedback.title" /></b>
            <p><DotText :text="latestFeedback.detail" /></p>
            <button v-if="latestFeedback.retry" class="q-act" type="button" @click="retrySafeRefresh">刷新最新状态</button>
          </div>
          <button class="q-close" type="button" aria-label="关闭操作结果" @click="dismissOperationFeedback(latestFeedback.id)">
            <X :size="16" aria-hidden="true" />
          </button>
        </div>

        <!-- Opened directly (a notification, a bookmark): the queue and the account are read
          first, rather than saying there is no own registration (review 2026-12-05). -->
        <section v-if="!hasSnapshot || !playerAccountSessionReady" class="q-state" aria-live="polite">
          <h2>{{ !hasSnapshot && loadError ? '无法连接服务端' : '正在读取现场队列' }}</h2>
          <p>{{ !hasSnapshot && loadError ? '当前没有网络连接，或服务端暂时无法访问。恢复后会自动刷新。' : '正在等待终端返回最新登记状态。' }}</p>
        </section>
        <section v-else-if="!ownDetail" class="q-state">
          <h2>你没有正在排队的登记</h2>
          <p><DotText :text="markedSelfStatusDetail() || '登记可能已经结束或被移除。'" /></p>
          <button class="q-secondary" type="button" @click="returnToHome">返回队列</button>
        </section>

        <!-- 自己的登记 -->
        <div v-else-if="!pageRoute.segments[1]" class="q-page">
          <!-- As the terminal's registration menu (2026-12-22): what the registration is, its log rows,
               the round buttons, the grey band with what is done at the venue, and 取消. -->
          <p v-if="testData" class="q-hint" style="margin: 0 0 8px">{{ TEST_NOTICE_LINE }}</p>
          <RegistrationMenuTop :view="ownMenuView" :avatar-url="selfProfile?.avatar_url || ''" :gender="selfProfile?.gender || ''"
            :renamable="Boolean(ownAccountRegistration && detailRenameOffered(ownDetail))" :profile-opens="accountSessionActive"
            :last="!accountSessionActive || !ownAccountRegistration" @rename="openOwnRename" @profile="openPage('account')">
            <MenuLogBox v-if="ownDetail.registration.registrationId" :rows="ownMenuLogRows" :now="currentTime" @open="openPage('mine/log')" />
          </RegistrationMenuTop>

          <template v-if="accountSessionActive && ownAccountRegistration">
            <div v-if="ownCheckInShown" class="q-menu-buttons">
              <button class="q-primary is-online" type="button" @click="openScan"><OperationIcon name="check-in" :size="18" />{{ SCAN_CHECK_IN_ACTION }}</button>
              <button v-for="op in ownOperations" :key="op.key" class="q-secondary is-danger" :class="{ 'is-off': op.off }" type="button"
                :disabled="detailActionSubmitting" @click="op.run()"><OperationIcon :name="op.icon" :size="18" />{{ op.label }}</button>
            </div>
            <OperationCircleRow v-else :actions="ownOperations" :disabled="detailActionSubmitting" />
            <p v-if="ownOperationsReason" class="q-ops-reason"><DotText :text="ownOperationsReason" /></p>
            <p v-if="detailActionError && !detailActionMode" class="q-ops-reason" role="alert"><DotText :text="detailActionError" /></p>
            <p v-if="ownRunNotice" class="q-ops-reason" role="status"><DotText :text="ownRunNotice" /></p>
            <PlayerQueuePositionActions v-if="ownBandActions" kind="own" :actions="ownBandActions" :machine="ownDetail.machine"
              :registrations="[ownDetail.registration]" @scan="startOnSiteConfirmScan" @gated="showOnSiteGate"
              @end-round="startOwnEndRound" @correction="startOwnCorrection" />
            <div class="q-menu-cancel"><button class="q-text-btn" type="button" @click="ownPageBack">取消</button></div>
          </template>
          <div v-else-if="profileKept" class="q-card">
            <p>{{ KEPT_CARD_FOOT }}</p>
            <button class="q-secondary" type="button" @click="keptBindingGuideVisible = true">{{ BIND_ACCOUNT }}</button>
          </div>
          <template v-else-if="!accountSessionActive">
            <div class="q-card">
              <p>登录玩家账户后，可以在这里更改游玩偏好、转至其他机台、延后游玩或退出排队。</p>
              <button class="q-secondary" type="button" @click="openPage('account')">登录玩家账户</button>
            </div>
            <div class="q-page-foot">
              <button class="q-text-btn" type="button" @click="clearMarkedSelf(); returnToHome()">取消标记为自己</button>
              <p class="q-hint">标记使用的昵称、QQ 号和登记信息仅保存在此浏览器中。</p>
            </div>
          </template>
        </div>

        <!-- 日志 -->
        <div v-else-if="pageRoute.segments[1] === 'log'" class="q-page">
          <h1 class="q-page-title"><span class="q-title-icon"><OperationIcon name="log" :size="22" /></span>{{ registrationLogTitle(ownDetail.registration.displayId) }}</h1>
          <p v-if="registrationLogsLoading && !registrationLogs.length" class="q-hint">正在读取日志</p>
          <div v-else-if="registrationLogsError && !registrationLogs.length" class="q-card">
            <p>暂时无法读取日志，请稍后重试。</p>
            <button class="q-secondary" type="button" @click="loadRegistrationLogs(true)">重新读取</button>
          </div>
          <p v-else-if="!registrationLogs.length" class="q-hint">这份登记还没有日志</p>
          <div v-else class="lv-list">
            <QueueLogList :logs="registrationLogs" :now-millis="currentTime" :meta="logRowMeta" :is-self="isSelfLogSubject" :day-heading-when-single="false"
              @open="(event) => openLogEntry(event, queueId)" />
          </div>
          <p v-if="registrationLogsError && registrationLogs.length" class="q-hint is-warn" role="alert">暂时无法读取日志，请稍后重试。</p>
          <button v-if="registrationLogsCursor && (!registrationLogsError || registrationLogs.length)" class="q-secondary" style="margin-top: 14px" type="button"
            :disabled="registrationLogsLoading" @click="loadRegistrationLogs(false)">
            {{ registrationLogsLoading ? '正在读取' : '查看更早的日志' }}
          </button>
        </div>

        <!-- 更改游玩偏好 -->
        <div v-else-if="pageRoute.segments[1] === 'preference' && ownAccountRegistration" class="q-page">
          <h1 class="q-page-title"><span class="q-title-icon"><OperationIcon name="change-preference" :size="22" /></span>{{ preferenceChooserText(ownAccountRegistration).title }}</h1>
          <p class="q-intro">{{ preferenceChooserText(ownAccountRegistration).intro }}</p>
          <p v-if="preferenceChooserText(ownAccountRegistration).fixedPairNote" class="q-intro">{{ preferenceChooserText(ownAccountRegistration).fixedPairNote }}</p>
          <p v-if="ownAccountRegistration.machine_capacity > 1" class="q-label">本次游玩偏好</p>
          <PreferenceOptions v-if="ownAccountRegistration.machine_capacity > 1" v-model="detailActionPreference"
            v-model:passing="detailActionPassing" :passing-available="detailPassingOffered(ownAccountRegistration)"
            :disabled="detailActionSubmitting"
            :passing-explanation-shown="playerAccount?.profile?.passing_introduced === true"
            :passing-explanation-key="playerAccount?.profile?.profile_id || ''" />
          <p v-else class="q-hint">{{ preferenceChooserText(ownAccountRegistration).singleMachineNote }}</p>
          <p v-if="accountPairedMachineName(ownAccountRegistration)" class="q-label">机台</p>
          <PairedQueueTickBox v-if="accountPairedMachineName(ownAccountRegistration)" style="margin-top: 0"
            v-model="detailActionPairedQueue" :disabled="detailActionSubmitting"
            :paired-machine-name="accountPairedMachineName(ownAccountRegistration)"
            :fixed-pair="ownAccountRegistration.fixed_pair === true"
            :takes-effect-after-a-round="!ownAccountRegistration.also_queues_at_paired_machine && ownAccountRegistration.position !== 'PLAYING'"
            :explanation-shown="playerAccount?.profile?.paired_machine_queueing_introduced === true"
            :explanation-key="playerAccount?.profile?.profile_id || ''" />
          <!-- A member of a fixed pair has its pair here, marked, with the pair's passing choice inside
               the row, as on the terminal; a tap keeps the pair after a preference was chosen above. -->
          <template v-if="ownAccountRegistration.fixed_pair && ownPartnerName">
            <p class="q-group-label">{{ FRIEND_PAIR_SECTION_LABEL }}</p>
            <div class="q-list">
              <button class="q-li q-choice" :class="{ 'is-on': !detailActionPreference }" type="button"
                :aria-pressed="detailActionPreference ? 'false' : 'true'" :disabled="detailActionSubmitting" @click="detailActionPreference = ''">
                <span class="q-row-icon"><OperationIcon name="form-pair" :size="20" /></span>
                <span class="q-li-main"><b>与朋友共同游玩</b><span>当前与“{{ ownPartnerName }}”组成固定组合。</span></span>
              </button>
              <SoloPassTickBox v-if="detailPairPassingOffered(ownAccountRegistration) && !detailActionPreference"
                v-model="detailActionPairPassing" class="is-nested" fixed-pair :disabled="detailActionSubmitting"
                :explanation-shown="playerAccount?.profile?.passing_introduced === true"
                :explanation-key="playerAccount?.profile?.profile_id || ''" />
            </div>
          </template>
          <template v-if="detailFriendPairOffered(ownAccountRegistration)">
            <p class="q-group-label">{{ FRIEND_PAIR_SECTION_LABEL }}</p>
            <div class="q-list">
              <button class="q-li q-choice" :class="{ 'is-off': detailFriendPairEntry(ownAccountRegistration).reason }" type="button"
                :disabled="detailActionSubmitting" @click="openFriendPair">
                <span class="q-row-icon"><OperationIcon name="form-pair" :size="20" /></span>
                <span class="q-li-main">
                  <b>{{ detailFriendPairEntry(ownAccountRegistration).title }}</b>
                  <span>{{ detailFriendPairEntry(ownAccountRegistration).description }}</span>
                </span>
                <ChevronRight v-if="!detailFriendPairEntry(ownAccountRegistration).reason" class="q-chev is-middle" :size="16" aria-hidden="true" />
              </button>
            </div>
          </template>
          <p v-if="detailActionError" class="q-hint is-warn" role="alert"><DotText :text="detailActionError" /></p>
          <!-- 取消 and 确认 side by side, as the terminal's dialogs (2026-12-22). -->
          <div class="q-confirm-row">
            <button class="q-secondary" type="button" @click="leavePage('mine')">取消</button>
            <button class="q-primary" :class="{ 'is-off': detailPreferenceChangeIsEmpty(ownAccountRegistration) }" type="button"
              :disabled="detailActionSubmitting" @click="confirmOwnPreferenceChange">
              <OperationIcon name="change-preference" :size="18" />确认
            </button>
          </div>
        </div>

        <!-- 选择要转至的机台 -->
        <div v-else-if="pageRoute.segments[1] === 'transfer' && ownAccountRegistration" class="q-page">
          <!-- As the terminal's 转至其他机台 (2026-12-22): the machines as a radio list, what the
               transfer does, and 取消／确认 on one page. -->
          <h1 class="q-page-title"><span class="q-title-icon"><OperationIcon name="transfer" :size="22" /></span>转至其他机台？</h1>
          <p class="q-intro">“{{ ownAccountRegistration.display_id }}”当前在 <DotText :text="ownAccountRegistration.machine_name" />。转至其他机台后会排在队尾，原来的位置不会保留。</p>
          <span class="q-label">机台</span>
          <div class="q-list" role="radiogroup" aria-label="机台">
            <button v-for="row in detailTransferRows(ownAccountRegistration)" :key="row.id" class="q-li q-choice"
              :class="{ 'is-on': detailActionTargetMachineId === row.id, 'is-off': row.reason }" type="button" role="radio"
              :aria-checked="detailActionTargetMachineId === row.id ? 'true' : 'false'" :aria-disabled="row.reason ? 'true' : 'false'"
              :disabled="detailActionSubmitting" @click="chooseOwnTransferTarget(row)">
              <span class="q-radio" :class="{ 'is-on': detailActionTargetMachineId === row.id }"></span>
              <span class="q-li-main"><b><span><DotText :text="row.name" /></span></b><span><DotText :text="transferRowSentence(row)" /></span></span>
            </button>
          </div>
          <p v-if="ownAccountRegistration.fixed_pair && playerAccountQueueState.queue.machines.some((machine) => machine.id !== ownAccountRegistration.machine_id && machine.available && machine.capacity === 1)" class="q-hint">{{ TRANSFER_FIXED_PAIR_NOTE }}</p>
          <template v-if="ownTransferPrompt">
            <template v-if="ownTransferPrompt.rows.length">
              <span class="q-label">{{ CHANGES_TITLE }}</span>
              <OperationResultList :rows="ownTransferPrompt.rows" />
            </template>
            <p v-for="line in ownTransferPrompt.notes" :key="line" class="q-note-line"><DotText :text="line" /></p>
          </template>
          <p v-if="detailActionError" class="q-hint is-warn" role="alert"><DotText :text="detailActionError" /></p>
          <div class="q-confirm-row">
            <button class="q-secondary" type="button" @click="leavePage('mine')">取消</button>
            <button class="q-primary" :class="{ 'is-off': !ownTransferPrompt || detailTransferTargetReason(ownAccountRegistration) }" type="button"
              :disabled="detailActionSubmitting" @click="confirmOwnTransfer"><OperationIcon name="transfer" :size="18" />确认</button>
          </div>
        </div>

        <!-- 延后游玩 -->
        <div v-else-if="pageRoute.segments[1] === 'postpone' && ownAccountRegistration" class="q-page">
          <!-- As the terminal's 延后游玩 (2026-12-22): the three ways as one radio list, each with the
               case it is for (or why it is grey); the chosen way's outcome under it, and 取消／确认. -->
          <h1 class="q-page-title"><span class="q-title-icon"><OperationIcon name="postpone" :size="22" /></span>{{ postponeChooserHeading(ownAccountRegistration).title }}</h1>
          <p class="q-intro">暂不能游玩时，请选择延后方式。</p>
          <p v-if="ownAccountRegistration.fixed_pair" class="q-intro">这组登记是固定组合，两份登记会一起处理。</p>
          <span class="q-label">延后方式</span>
          <div class="q-list" role="radiogroup" aria-label="延后方式">
            <button v-for="card in ownPostponeCards" :key="card.mode" class="q-li q-choice" type="button" role="radio"
              :class="{ 'is-on': detailActionMode === card.mode, 'is-off': card.reason }"
              :aria-checked="detailActionMode === card.mode ? 'true' : 'false'" :aria-disabled="card.reason ? 'true' : 'false'"
              :disabled="detailActionSubmitting" @click="chooseOwnPostpone(card)">
              <span class="q-radio" :class="{ 'is-on': detailActionMode === card.mode }"></span>
              <span class="q-li-main"><b>{{ card.title }}</b><span>{{ card.reason || card.facts[0]?.[1] }}</span></span>
            </button>
          </div>
          <template v-if="ownPostponePrompt">
            <span class="q-label">{{ CHANGES_TITLE }}</span>
            <OperationResultList :rows="ownPostponePrompt.rows" />
            <p v-if="ownPostponePrompt.note" class="q-note-line">{{ ownPostponePrompt.note }}</p>
          </template>
          <p v-if="detailActionError" class="q-hint is-warn" role="alert"><DotText :text="detailActionError" /></p>
          <div class="q-confirm-row">
            <button class="q-secondary" type="button" @click="leavePage('mine')">取消</button>
            <button class="q-primary" :class="{ 'is-off': !ownPostponePrompt }" type="button" :disabled="detailActionSubmitting"
              @click="confirmOwnPostpone"><OperationIcon name="postpone" :size="18" />确认</button>
          </div>
        </div>

        <!-- 修改登记昵称 -->
        <div v-else-if="pageRoute.segments[1] === 'rename' && ownAccountRegistration" class="q-page">
          <RegistrationRenameForm :registration="ownAccountRegistration" :page-registrations="queuePageRegistrations"
            :disabled="detailActionSubmitting" @cancel="leavePage('mine')"
            @save="(displayId) => { submitDetailRename(ownAccountRegistration, displayId); afterOwnSubmit() }" />
          <p v-if="detailActionError" class="q-hint is-warn" role="alert"><DotText :text="detailActionError" /></p>
        </div>

        <!-- 与朋友共同游玩 -->
        <div v-else-if="pageRoute.segments[1] === 'friend' && ownAccountRegistration" class="q-page">
          <FriendPairFlow :registration="ownAccountRegistration" :positions="ownWaitingPositions(ownDetail.machine)"
            :rows="friendPairCandidateRows(ownAccountRegistration, queuePageRegistrations)"
            :disabled="detailActionSubmitting" :error="detailActionError"
            :passing-offered="detailNewPairPassingOffered(ownAccountRegistration)"
            :passing-explanation-shown="playerAccount?.profile?.passing_introduced === true"
            :passing-explanation-key="playerAccount?.profile?.profile_id || ''"
            @back="leavePage('mine/preference')"
            @confirm="(choice) => { submitDetailFriendPair(ownAccountRegistration, choice); afterOwnSubmit() }" />
        </div>

        <section v-else class="q-state">
          <h2>这项操作当前不可用</h2>
          <p>{{ accountSessionActive ? '请返回自己的登记后重试。' : '登录玩家账户后，才能操作这份登记。' }}</p>
          <button class="q-secondary" type="button" @click="replacePage('mine')">返回自己的登记</button>
        </section>
      </template>

      <!-- ============================================================ 加入排队（线上） -->
      <template v-else-if="pageRoute.name === 'join'">
        <div class="q-nav">
          <button class="q-back" type="button" @click="leaveJoin">
            <ArrowLeft :size="18" aria-hidden="true" />返回
          </button>
        </div>
        <div class="q-page">
          <h1 v-if="joinFormShown" class="q-page-title"><span class="q-title-icon"><OperationIcon name="join-queue" :size="22" /></span>{{ joinPageTitle }}</h1>
          <p v-if="testData" class="q-hint">{{ TEST_NOTICE_LINE }}</p>

          <OutcomePage v-if="onlineJoinStep === 'SELF_LOADING'" mark="WAITING" title="正在读取玩家资料" />

          <OutcomePage v-else-if="onlineJoinStep === 'SELF_ERROR'" mark="WARNING" title="暂时无法确认你的玩家资料" :text="onlineJoinError">
            <template #actions>
              <button class="q-primary" type="button" :disabled="onlineJoinLoading" @click="retryOwnOnlineJoin">重新读取玩家资料</button>
              <button class="q-secondary" type="button" @click="beginOtherOnlineJoin"><OperationIcon name="join-queue" :size="18" />为他人线上加入排队</button>
            </template>
          </OutcomePage>

          <form v-else-if="onlineJoinStep === 'LOOKUP'" @submit.prevent="queryOnlineProfile">
            <div v-if="!selfProfile" class="q-card">
              <h4>登录玩家账户</h4>
              <p>登录后使用你的玩家资料加入，到现场扫码即可签到。</p>
              <button class="q-secondary" type="button" @click="openPage('account')">登录玩家账户</button>
            </div>
            <div class="q-reminder"><b v-if="!selfProfile">为他人线上加入排队</b>{{ onlineCheckInForOtherText(onlineCheckIn) }}</div>
            <label class="q-label" for="q-online-qq">QQ 号</label>
            <input id="q-online-qq" class="q-input" :value="onlineJoinQq" inputmode="numeric" autocomplete="off" maxlength="12"
              placeholder="输入玩家资料绑定的 QQ 号" @input="handleOnlineJoinQqInput" />
            <p class="q-hint"><MoreIconText text="没有找到资料时，请先在现场终端依次点按右上角的 ⋮ 和“玩家资料库”，创建玩家资料并填写 QQ 号。" /></p>
            <p v-if="onlineJoinError" class="q-hint is-warn" role="alert"><MoreIconText :text="onlineJoinError" /></p>
            <template v-if="!selfProfile">
              <p class="q-group-label">其他方式</p>
              <div class="q-list">
                <button type="button" class="q-li" @click="openScan">
                  <span class="q-li-main"><b><OperationIcon name="scan" :size="18" />{{ SCAN_JOIN_ROW.title }}</b><span>{{ SCAN_JOIN_ROW.text }}</span></span>
                  <ChevronRight class="q-chev" :size="16" aria-hidden="true" />
                </button>
              </div>
            </template>
            <div class="q-fixed"><div>
              <button class="q-primary" type="submit" :disabled="onlineJoinLoading">{{ onlineJoinLoading ? '正在查询' : '查询玩家资料' }}</button>
            </div></div>
          </form>

          <template v-else-if="onlineJoinStep === 'CONFIRM'">
            <div class="q-card" style="padding-bottom: 4px">
              <div class="q-li" style="padding: 0 0 8px; min-height: 0">
                <span class="q-avatar" :style="{ width: '44px', height: '44px', fontSize: '18px' }">{{ Array.from(onlineJoinProfile.nickname)[0] }}</span>
                <span class="q-li-main">
                  <b>{{ onlineJoinProfile.nickname }}<GenderMark :gender="onlineJoinProfile.gender" /></b>
                  <span v-if="onlineJoinProfile.publicPlayerId">玩家编号 {{ onlineJoinProfile.publicPlayerId }}</span>
                </span>
              </div>
              <div class="q-rows">
                <div v-if="onlineJoinAudience === 'OTHER'" class="q-r"><span>QQ 号</span><b>{{ onlineJoinProfile.qqNumber }}</b></div>
                <div class="q-r"><span>默认游玩偏好</span><b>{{ profilePreferenceText(onlineJoinProfile.defaultPreference) }}</b></div>
                <div class="q-r" style="border-bottom: 0"><span>上次加入排队</span><b><DotText :text="onlineJoinLastJoinedText" /></b></div>
              </div>
            </div>
            <p v-if="onlineJoinAudience === 'SELF'" style="text-align: right; margin: 2px 2px 0">
              <button class="q-link has-icon" type="button" @click="beginOtherOnlineJoin"><OperationIcon name="join-queue" :size="15" />为他人线上加入排队</button>
            </p>

            <p class="q-label">机台<span v-if="onlineJoinMachineCaption" class="q-label-note">{{ onlineJoinMachineCaption }}</span></p>
            <div class="q-list" role="radiogroup" aria-label="机台">
              <button v-for="machine in onlineJoinMachineOptions" :key="machine.stableId || machine.id" class="q-li q-choice"
                :class="{ 'is-on': onlineJoinMachineId === machine.id, 'is-off': !machine.available }" type="button" role="radio"
                :aria-checked="onlineJoinMachineId === machine.id ? 'true' : 'false'"
                :disabled="onlineJoinLoading" @click="machine.available ? chooseOnlineJoinMachine(machine) : (onlineJoinError = onlineJoinMachineRow(machine).description)">
                <span class="q-radio" :class="{ 'is-on': onlineJoinMachineId === machine.id }"></span>
                <span class="q-li-main"><b><span><DotText :text="machine.name" /></span></b><span><DotText :text="onlineJoinMachineRow(machine).description" /></span></span>
                <span v-if="machine.available && onlineJoinMachineRow(machine).wait" class="q-li-right">
                  <span>{{ NEW_REGISTRATION_WAIT_LABEL }}</span>
                  <b :class="{ 'is-soon': onlineJoinMachineRow(machine).wait === '很快可以游玩' }">{{ onlineJoinMachineRow(machine).wait }}</b>
                </span>
                <span v-else-if="onlineJoinMachineRow(machine).badge" class="q-li-right"><span>{{ onlineJoinMachineRow(machine).badge }}</span></span>
              </button>
            </div>
            <PairedQueueTickBox v-if="onlineJoinPairedMachine" v-model="onlineJoinPairedTick"
              :disabled="onlineJoinLoading" :paired-machine-name="onlineJoinPairedMachine.name"
              :explanation-shown="onlineJoinProfile?.pairedQueueExplanationShown === true"
              :explanation-key="onlineJoinProfile?.profileId || ''" />

            <p class="q-label">本次游玩偏好<span v-if="onlineJoinNeedsPreference && !onlineJoinSinglePlayerMachine" class="q-label-note">这份资料设为每次询问</span></p>
            <div v-if="onlineJoinSinglePlayerMachine" class="q-note">
              <p>单人游玩</p>
              <p><DotText :text="selectedOnlineJoinMachine.name" /> 仅能容纳一人游玩。玩家资料中的默认游玩偏好不会改变。</p>
            </div>
            <template v-else-if="onlineJoinNeedsPreference">
              <PreferenceOptions :model-value="onlineJoinPreference" @update:model-value="selectOnlineJoinPreference"
                v-model:passing="onlineJoinPassing" :passing-available="onlineJoinPassingAvailable" recommended
                :disabled="onlineJoinLoading"
                :passing-explanation-shown="onlineJoinProfile?.passingExplanationShown === true"
                :passing-explanation-key="onlineJoinProfile?.profileId || ''" />
            </template>
            <template v-else>
              <div class="q-note">
                <p>{{ profilePreferenceText(onlineJoinProfile.defaultPreference) }}</p>
                <p>{{ onlineJoinAudience === 'OTHER' ? OTHER_PREFERENCE_NOTE : profileKept ? KEPT_PREFERENCE_NOTE : '这是玩家资料中的默认游玩偏好；加入排队以后，可以在“我的排队”中更改游玩偏好。' }}</p>
              </div>
              <SoloPassTickBox v-if="onlineJoinSoloByDefault && onlineJoinPassingAvailable" v-model="onlineJoinPassing" class="is-plain"
                :disabled="onlineJoinLoading"
                :explanation-shown="onlineJoinProfile?.passingExplanationShown === true"
                :explanation-key="onlineJoinProfile?.profileId || ''" />
            </template>

            <p class="q-label">签到</p>
            <div class="q-status t-green">
              <b class="q-status-title">{{ onlineCheckInNoticeTitle(onlineCheckIn) }}</b>
              <span>创建后，这份登记会显示为“<DotText text="线上登记·待签到" />”。{{ onlineCheckInExpiryText(onlineCheckIn) }}<strong>{{ onlineCheckInTurnNotice(onlineCheckIn) }}</strong>{{ onlineJoinAudience === 'SELF' ? onlineCheckInHow(onlineCheckIn, true, profileKept) : '' }}</span>
              <span v-if="!onlineJoinProfile.setupComplete"><br>这份玩家资料尚未补全排队通知设置和 QQ 显示范围。线上登记可以先创建，到场后须先在现场终端补全资料，才能签到。</span>
            </div>
            <p class="q-hint">已签到的线上登记在游玩一轮之前不能延后。第一次轮到时未到场，只能移除登记，不能暂缓一次或移至队尾。</p>
            <template v-if="onlineJoinAudience === 'SELF'">
              <p class="q-group-label">其他方式</p>
              <div class="q-list">
                <button type="button" class="q-li" @click="openScan">
                  <span class="q-li-main"><b><OperationIcon name="scan" :size="18" />{{ SCAN_JOIN_ROW.title }}</b><span>{{ SCAN_JOIN_ROW.text }}</span></span>
                  <ChevronRight class="q-chev" :size="16" aria-hidden="true" />
                </button>
              </div>
            </template>
            <div v-if="onlineJoinAudience === 'OTHER'" class="q-status t-warn" style="margin-top: 16px">
              <b class="q-status-title">请确认已取得这名玩家的同意</b>
              <span>请把机台和签到规则告知这名玩家。{{ onlineCheckInHowForOther(onlineCheckIn) }}</span>
            </div>
            <div class="q-fixed"><div>
              <p v-if="onlineJoinError || onlineJoinBlockedReason" class="q-sum is-warn"><MoreIconText :text="onlineJoinError || onlineJoinBlockedReason" /></p>
              <p v-else-if="selectedOnlineJoinMachine" class="q-sum">“{{ onlineJoinProfile.nickname }}”将加入 <b><DotText :text="selectedOnlineJoinMachine.name" /></b>，新登记预计等待 <b>{{ onlineJoinWaitSummary || '暂时无法估算' }}</b>。</p>
              <button class="q-primary" :class="{ 'is-off': !onlineJoinCanSubmit }" type="button"
                :disabled="onlineJoinLoading" @click="onlineJoinCanSubmit ? submitOnlineJoin() : (onlineJoinError = onlineJoinBlockedReason)">
                <OperationIcon v-if="!onlineJoinLoading" name="join-queue" :size="18" />{{ onlineJoinLoading ? '正在提交' : '完成并加入排队' }}
              </button>
            </div></div>
          </template>

          <OutcomePage v-else-if="onlineJoinStep === 'EXISTING'" title="已在排队" :text="`${onlineJoinAudience === 'SELF' ? '你' : '这名玩家'}已经有一份有效登记，不能重复加入。`">
            <p class="q-outcome-note">“{{ onlineJoinProfile?.nickname || onlineJoinExistingRegistration.display_id }}”当前在 <DotText :text="machineNameById(onlineJoinExistingRegistration.machine_id ?? onlineJoinExistingRegistration.machineId)" /> 的{{ existingOnlineRegistrationText() }}。<template v-if="onlineJoinExistingRegistration.online_registration_pending_check_in">{{ onlineCheckInExistingText(onlineCheckIn) }}<strong>{{ onlineCheckInTurnNotice(onlineCheckIn, onlineJoinExistingRegistration.temporary_away_skipped_turns || 0) }}</strong></template></p>
            <template #actions>
              <button class="q-primary" type="button" @click="openExistingOnlineRegistration(onlineJoinExistingRegistration)">
                {{ onlineJoinAudience === 'OTHER' ? '查看这份登记' : '查看我的排队' }}
              </button>
              <button v-if="onlineJoinAudience === 'SELF'" class="q-secondary" type="button" @click="beginOtherOnlineJoin"><OperationIcon name="join-queue" :size="18" />为他人线上加入排队</button>
            </template>
          </OutcomePage>

          <OutcomePage v-else-if="onlineJoinStep === 'PENDING'" mark="WAITING"
            :title="onlineJoinTerminalApplied ? '现场终端已创建登记' : onlineJoinConfirming ? CONFIRMING_RESULT_TITLE : '正在等待现场终端确认'"
            :text="onlineJoinTerminalApplied ? '正在更新排队位置，请保持页面打开。' : onlineJoinConfirming ? CONFIRMING_REGISTRATION_DETAIL : '请保持页面打开。'" />

          <OutcomePage v-else-if="onlineJoinStep === 'UNKNOWN'" mark="WARNING" title="暂时无法确认登记是否已经提交" text="重新提交不会创建重复的登记。">
            <template #actions><button class="q-primary" type="button" :disabled="onlineJoinLoading" @click="resendOnlineJoin">重新提交</button></template>
          </OutcomePage>

          <OutcomePage v-else-if="onlineJoinStep === 'REJECTED'" mark="FAILED" title="这次线上登记没有执行" :text="onlineJoinResultDetail">
            <template #actions><button class="q-primary" type="button" @click="retryRejectedOnlineJoin">{{ onlineJoinAudience === 'SELF' ? '重新读取玩家资料' : '重新查询' }}</button></template>
          </OutcomePage>

          <OutcomePage v-else :mark="onlineJoinPostApplyEvent ? '' : 'DONE'" :title="onlineJoinPostApplyEvent ? (onlineJoinPostApplyEvent.eventId ? eventOutcomeTitle(onlineJoinPostApplyEvent) : onlineJoinPostApplyEvent.title) : '已加入排队'"
            :text="onlineJoinPostApplyEvent ? onlineJoinPostApplyEvent.detail : onlineJoinResultPlace || '已加入等待顺序。'">
            <div v-if="!onlineJoinPostApplyEvent" class="q-status t-green">
              <b class="q-status-title">线上登记仍待现场签到</b>
              <span><strong>须在 {{ onlineCheckIn.minutes }} 分钟内、轮到游玩之前完成签到。</strong>{{ onlineJoinAudience === 'SELF' ? onlineCheckInHow(onlineCheckIn, true, profileKept) : onlineCheckInHowForOther(onlineCheckIn) }}</span>
            </div>
            <template #actions><button class="q-primary" type="button" @click="finishOnlineJoin">{{ onlineJoinAudience === 'SELF' ? '查看我的排队' : '返回队列' }}</button></template>
          </OutcomePage>
        </div>
      </template>

      <!-- ============================================================ 其他页面 -->
      <PlayerAccountDialog v-else-if="pageRoute.name === 'account'"
        :binding-token="playerAccountBindingToken"
        :section="pageRoute.segments[1] || ''"
        :capabilities="capabilities"
        :testing="testData"
        :marked-self-name="markedSelf?.displayId || ''"
        :login-qq="keptProfileEnded?.bound ? keptProfileEnded.qq : ''"
        :request="playerVenueRequestFor(playerVenue)"
        @close="closeAccountPage"
        @bound="handlePlayerAccountBound"
        @session="handlePlayerAccountSession"
        @queue-state="handlePlayerAccountQueueState"
        @kept="handleKeptProfile"
      >
        <!-- A kept profile's browser is notified through the memory's own subscriptions. -->
        <template #push="{ kept }">
          <PushSwitch v-if="kept" key="kept" :api-url="PROFILE_MEMORY_API_URL" :key-url="PLAYER_ACCOUNT_API_URL"
            :csrf-cookie="PROFILE_MEMORY_CSRF_COOKIE" :request="playerVenueRequestFor(playerVenue)" />
          <PushSwitch v-else key="account" :api-url="PLAYER_ACCOUNT_API_URL"
            :request="playerVenueRequestFor(playerVenue)" />
        </template>
      </PlayerAccountDialog>
      <QueueLogPage v-else-if="pageRoute.name === 'log'"
        :logs="filteredLogs" :loading="logsLoading" :loading-more="logsLoadingMore" :error="logsError"
        :has-more="Boolean(currentLogsNextCursor)" :machine-filters="logMachineFilters" :group-filters="logGroupFilters"
        :source-filters="logSourceDefinitions" :machine-filter="logFilter" :group-filter="logGroupFilter"
        :source-filter="logSourceFilter" :all-logs-count="currentLogs.length"
        :now-millis="currentTime" :text="logPageText" @open="(event) => openLogEntry(event, currentLogsQueueId)"
        @back="leavePage('')" @machine-filter="(value) => (logFilter = value)" @group-filter="(value) => (logGroupFilter = value)"
        @source-filter="(value) => (logSourceFilter = value)"
        @reload="loadCurrentLogs(true)" @more="loadCurrentLogs(false)" />
      <QueueVenuePage v-else-if="pageRoute.name === 'venue'"
        :venue="venueHeading" :venue-details="playerVenueDetails" :venue-directory="playerVenueDirectory" :current-venue="playerVenueDisplay"
        :venue-picker-open="playerVenuePickerOpen" :disabled="Boolean(queueCommandRun || playerQueueActionRun)"
        :terminal-status="terminalStatusLabel" :last-report="terminalLastReportText" :machine-count="machines.length"
        :closes-at="venueClosesAtText"
        :caption="clientVersionCaption" :rows="clientVersionRows" :loading="clientVersionsLoading" :error="clientVersionsError"
        :has-versions="Boolean(clientVersions)" :mobile-download-url="mobileDownloadUrl"
        :install-offered="installOffered" :from-home-screen="openedFromHomeScreen"
        @back="leavePage('')" @reload-page="reloadPage" @reload="loadClientVersions" @install="openPage('install')"
        @toggle-venue="playerVenuePickerOpen = !playerVenuePickerOpen" @select-venue="selectPlayerVenue" />
      <QueueInstallPage v-else-if="pageRoute.name === 'install'" @back="leavePage('')" />
      <QueueScanPage v-else-if="pageRoute.name === 'scan'" :confirm-target="pageRoute.segments[1] === 'confirm' ? onSiteConfirmTarget : null"
        @back="leavePage('')" />
    </div>

    <!-- ============================================================ 弹窗 -->
    <!-- Read-only details over the queue, as the terminal's dialogs. -->
    <div v-if="selectedDetail && pageRoute.name === 'home' && !isOwnDetail && !playerQueueAction && !playerQueueGate" class="q-dim" @click.self="closeDetail">
      <section class="q-dialog" role="dialog" aria-modal="true" :aria-label="selectedDetail.title">
        <!-- 另一机台的预览 -->
        <template v-if="selectedDetail.kind === 'pairedPreview' && selectedPairedPreview">
          <div class="q-reg-top is-left"><h2><DotText :text="selectedDetail.title" /></h2><p class="q-sub"><DotText :text="selectedPairedPreview.intro" /></p></div>
          <div v-if="selectedPairedPreview.homePosition && selectedPairedPreview.destinationPosition" class="q-pv">
            <div class="q-pv-box"><span>{{ PAIRED_QUEUE_PREVIEW_HOME_LABEL }}</span><b><DotText :text="selectedPairedPreview.homePosition" /></b>
              <small v-for="line in selectedPairedPreview.homeLines" :key="line">{{ line }}</small></div>
            <div class="q-pv-box is-on"><span>{{ PAIRED_QUEUE_PREVIEW_DESTINATION_LABEL }}</span><b><DotText :text="selectedPairedPreview.destinationPosition" /></b>
              <small v-for="line in selectedPairedPreview.destinationLines" :key="line">{{ line }}</small></div>
          </div>
          <p class="q-group-label">{{ PAIRED_QUEUE_PREVIEW_MOVE_SECTION }}</p>
          <p class="q-pv-move"><DotText :text="selectedPairedPreview.moveSentence" /></p>
          <template v-if="selectedPairedPreview.progress !== null">
            <div class="q-pv-bar" role="progressbar" aria-valuemin="0" aria-valuemax="100"
              :aria-valuenow="Math.round(selectedPairedPreview.progress * 100)"><i :style="{ width: `${selectedPairedPreview.progress * 100}%` }"></i></div>
            <div class="q-pv-ends"><span><DotText :text="selectedPairedPreview.startLabel" /></span><span v-if="selectedPairedPreview.endLabel"><DotText :text="selectedPairedPreview.endLabel" /></span></div>
          </template>
          <p class="q-hint"><DotText :text="selectedPairedPreview.footnote" /></p>
          <button v-if="selectedPairedPreview.location" class="q-secondary is-gap" style="margin-top: 12px" type="button"
            @click="openPairedPreviewRegistration">{{ PAIRED_QUEUE_PREVIEW_OPEN_REGISTRATION }}</button>
        </template>

        <!-- 他人的登记的日志 -->
        <template v-else-if="selectedDetail.kind === 'registrationLog'">
          <h2 class="q-dialog-title"><OperationIcon name="log" :size="22" /><DotText :text="selectedDetail.title" /></h2>
          <p v-if="registrationLogsLoading && !registrationLogs.length">正在读取日志</p>
          <p v-else-if="registrationLogsError && !registrationLogs.length">暂时无法读取日志，请稍后重试。</p>
          <p v-else-if="!registrationLogs.length">这份登记还没有日志</p>
          <div v-else class="lv-list">
            <QueueLogList :logs="registrationLogs" :now-millis="currentTime" :meta="logRowMeta" :is-self="isSelfLogSubject" :day-heading-when-single="false"
              @open="(event) => openLogEntry(event, queueId)" />
          </div>
          <p v-if="registrationLogsError && registrationLogs.length" class="q-hint is-warn" role="alert">暂时无法读取日志，请稍后重试。</p>
          <button v-if="registrationLogsCursor && (!registrationLogsError || registrationLogs.length)" class="q-secondary is-gap" type="button"
            :disabled="registrationLogsLoading" @click="loadRegistrationLogs(false)">{{ registrationLogsLoading ? '正在读取' : '查看更早的日志' }}</button>
          <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="closeRegistrationLog">返回</button></div>
        </template>

        <!-- 机台 -->
        <template v-else-if="selectedDetail.kind === 'machine'">
          <div class="q-reg-top is-left is-lined">
            <h2><DotText :text="machineRemark(selectedDetail.machine) ? `${machineRemark(selectedDetail.machine)}·${machineShortName(selectedDetail.machine)}` : machineShortName(selectedDetail.machine)" /></h2>
            <!-- As the terminal's 机台详情: the state in one sentence, amber when stopped (no tinted tags). -->
            <p class="q-machine-state" :class="{ 'is-stopped': !selectedDetail.machine.operational }">{{ selectedDetail.machine.operational
              ? '当前正常使用。'
              : `已停止使用：${stopReasonLabel(selectedDetail.machine.stopReason, selectedDetail.machine.stopReasonDetail)}。` }}</p>
          </div>
          <!-- The facts in the terminal's order (MachineDetailsDialog), after the wait it shows on its home page. -->
          <div class="q-rows is-framed">
            <div v-if="selectedDetail.machine.operational && machineCardText.newWaitText(selectedDetail.machine)" class="q-r"><span>新登记预计等待</span><b>{{ machineCardText.newWaitText(selectedDetail.machine) }}</b></div>
            <div class="q-r"><span>机台编号</span><b>{{ selectedDetail.machine.id }}</b></div>
            <div class="q-r"><span>机台备注</span><b>{{ selectedDetail.machine.configuration.remark || '未填写' }}</b></div>
            <div v-if="configuredMachineGroups.length > 1" class="q-r"><span>所属分组</span><b>{{ machineGroupName(selectedDetail.machine) }}</b></div>
            <div class="q-r"><span>游戏类型</span><b>{{ machineGameTypeLabel(selectedDetail.machine.configuration) }}</b></div>
            <div v-if="machineServerLabel(selectedDetail.machine.configuration)" class="q-r"><span>游戏服务器</span><b>{{ machineServerLabel(selectedDetail.machine.configuration) }}</b></div>
            <div v-if="selectedDetail.machine.configuration.gameVersionVisible && selectedDetail.machine.configuration.gameVersion" class="q-r"><span>游戏版本</span><b>{{ selectedDetail.machine.configuration.gameVersion }}</b></div>
            <div class="q-r"><span>游玩容量</span><b>{{ selectedDetail.machine.configuration.capacity }} 人</b></div>
            <div class="q-r"><span>计划游玩时间</span><b>{{ machineRoundTimeText(selectedDetail.machine.configuration) }}</b></div>
          </div>
          <button v-if="selectedDetail.machine.operational" class="q-primary" style="margin-top: 14px" :class="{ 'is-off': !onlineRegistrationAvailable }"
            type="button" @click="startJoin(selectedDetail.machine)">
            <OperationIcon name="join-queue" :size="18" />加入排队
          </button>
        </template>

        <!-- 位置 -->
        <template v-else-if="selectedDetail.kind === 'position'">
          <PlayerQueuePositionActions :actions="selectedPositionActions" :machine="selectedDetail.machine" :registrations="selectedDetail.registrations"
            :notice="onSiteConfirmNotice" @scan="startOnSiteConfirmScan" @gated="showOnSiteGate"
            @end-round="startPositionEndRound" @remove="startPlayerQueueAction('remove')"
            @correction="startPositionCorrection" @no-show="startPlayerQueueAction('noShow')">
            <div class="q-menu-top is-last">
              <div class="q-menu-head"><div class="q-menu-who"><h2>{{ positionMenuView.title }}</h2></div></div>
              <p class="q-menu-headline"><span :class="positionMenuView.tone ? `is-${positionMenuView.tone}` : null">{{ positionMenuView.headline }}</span></p>
              <p v-if="positionMenuView.second" class="q-menu-second">{{ positionMenuView.second }}</p>
              <p v-for="note in positionMenuView.notes" :key="note.text" class="q-menu-note" :class="note.tone ? `is-${note.tone}` : null"><DotText :text="note.text" /></p>
              <div class="q-list q-members">
                <button v-for="member in positionMenuView.members" :key="member.registration.registrationId || member.registration.displayId"
                  class="q-member" :class="member.state && ['online', 'noshow'].includes(member.state.tone) ? `is-${member.state.tone}` : null"
                  type="button" @click="openRegistrationFromPosition(member.registration)">
                  <span v-if="member.order" class="q-member-order">{{ member.order }}</span>
                  <span class="q-member-name">{{ member.registration.displayId }}</span>
                  <span v-if="member.state" class="q-member-state" :class="`is-${member.state.tone}`">{{ member.state.text }}</span>
                  <ChevronRight class="q-chev" :size="16" aria-hidden="true" />
                </button>
              </div>
            </div>
          </PlayerQueuePositionActions>
        </template>

        <!-- 他人的登记 -->
        <template v-else-if="selectedDetail.kind === 'registration'">
          <PlayerQueuePositionActions kind="registration" :actions="selectedRegistrationActions" :machine="selectedDetail.machine"
            :registrations="[selectedDetail.registration]" :notice="onSiteConfirmNotice"
            @scan="startOnSiteConfirmScan" @gated="showOnSiteGate" @remove="startRegistrationAction('remove')"
            @correction="startRegistrationCorrection" @no-show="startRegistrationAction('noShow')">
            <RegistrationMenuTop :view="detailMenuView" last>
              <MenuLogBox v-if="selectedDetail.registration.registrationId" :rows="detailMenuLogRows" :now="currentTime" @open="openRegistrationLog" />
            </RegistrationMenuTop>
          </PlayerQueuePositionActions>
          <p v-if="testData" class="q-hint" style="text-align: center">{{ TEST_NOTICE_LINE }}</p>
          <template v-if="!selfProfile && selectedDetail.registration.registrationId">
            <button class="q-secondary" style="margin-top: 12px" type="button" @click="markAndOpenOwn(selectedDetail.registration)">标记为自己</button>
            <p class="q-hint" style="text-align: center">标记使用的昵称、QQ 号和登记信息仅保存在此浏览器中。</p>
          </template>
        </template>
        <div v-if="selectedDetail.kind !== 'registrationLog'" class="q-dialog-close">
          <button class="q-text-btn" type="button" @click="closeDetail">{{ ['position', 'registration'].includes(selectedDetail.kind) ? '取消' : '关闭' }}</button>
        </div>
      </section>
    </div>

    <!-- The confirmations of 玩家操作现场队列 (W3), over the position (or 我的排队) they came from. -->
    <div v-if="playerQueueAction && playerQueueActionView && pageRoute.name === (playerQueueAction.fromOwn ? 'mine' : 'home')"
      class="q-dim" @click.self="playerQueueAction = null">
      <PlayerQueueActionDialog :step="playerQueueActionView.step" :machine="playerQueueActionView.machine"
        :registrations="playerQueueActionView.registrations" :playing="playerQueueActionView.isPlaying"
        :operator-name="playerQueueAccess?.operatorName || ''" :next="playerQueueActionView.next" :next-name="playerQueueActionView.nextName"
        :closing-grace="businessHoursClosingGrace" :extras="registrationExtras" :allow-defer="playerQueueAllowDefer"
        :paired-machine-name="playerQueueActionView.pairedMachineName" :remove-current="playerQueueActionView.removeCurrent" :busy="playerQueueBusy"
        :now-millis="currentTime" @go="goPlayerQueueAction" @back="backPlayerQueueAction" @send="submitPlayerQueueAction" />
    </div>

    <!-- 在现场扫码后可以操作 on a tap of a grey button (1.4.1, spec 二.4), or why 结束本轮 of a
         machine's heading is grey; in place of the details it came from. -->
    <div v-if="playerQueueGate && ['home', 'mine'].includes(pageRoute.name)" class="q-dim" @click.self="playerQueueGate = null">
      <section class="q-dialog" role="alertdialog" aria-modal="true"
        :aria-label="playerQueueGate.kind === 'scan' ? ON_SITE_CONFIRMATION_TITLE : playerQueueGate.title">
        <template v-if="playerQueueGate.kind === 'scan'">
          <h2 class="q-dialog-title">{{ ON_SITE_CONFIRMATION_TITLE }}</h2>
          <p>{{ ON_SITE_CONFIRMATION_TEXT }}</p>
          <div class="q-confirm-row">
            <button class="q-secondary" type="button" @click="playerQueueGate = null">取消</button>
            <button class="q-primary" type="button" @click="startOnSiteConfirmScan"><OperationIcon name="scan" :size="18" />扫码</button>
          </div>
        </template>
        <template v-else>
          <h2 class="q-dialog-title"><OperationIcon :name="playerQueueGate.icon" :size="22" />{{ playerQueueGate.title }}</h2>
          <p><DotText :text="playerQueueGate.text" /></p>
          <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="playerQueueGate = null">关闭</button></div>
        </template>
      </section>
    </div>

    <!-- One entry of 操作日志 or of 查看日志 (mockup W2); over the registration's log where it was opened there. -->
    <QueueLogEntryDialog v-if="openedLogEntry" :key="openedLogEntry.event.eventId || openedLogEntry.event.cursor"
      :event="openedLogEntry.event" :meta="logEntryMeta(openedLogEntry.event)" :load="loadOpenedLogEntry"
      @close="closeLogEntry" />

    <!-- Last confirmations of the own registration's operations. -->
    <div v-if="pageRoute.name === 'mine' && ownAccountRegistration && ownConfirmation" class="q-dim" @click.self="cancelOwnConfirmation">
      <section class="q-dialog" role="alertdialog" aria-modal="true" :aria-label="ownConfirmation.title">
        <div class="q-dialog-top" :class="{ 'is-plain': !ownConfirmation.rows.length && !ownConfirmation.note }">
          <h2 class="q-dialog-title"><OperationIcon :name="ownConfirmation.icon" :size="22" /><DotText :text="ownConfirmation.title" /></h2>
          <p><DotText :text="ownConfirmation.lead" /></p>
        </div>
        <template v-if="ownConfirmation.rows.length">
          <span class="q-label">{{ CHANGES_TITLE }}</span>
          <OperationResultList :rows="ownConfirmation.rows" />
        </template>
        <p v-if="ownConfirmation.note" class="q-note-line"><DotText :text="ownConfirmation.note" /></p>
        <p v-if="detailActionError" class="q-note-line is-warn" role="alert"><DotText :text="detailActionError" /></p>
        <!-- 取消 and 确认 side by side, 确认 with the operation's icon, as the terminal's dialogs (2026-12-22). -->
        <div class="q-confirm-row">
          <button class="q-secondary" type="button" @click="cancelOwnConfirmation">取消</button>
          <button :class="ownConfirmation.danger ? 'q-danger' : 'q-primary'" type="button" :disabled="detailActionSubmitting" @click="ownConfirmation.run()">
            <OperationIcon :name="ownConfirmation.icon" :size="18" />确认
          </button>
        </div>
      </section>
    </div>

    <!-- 可能无法在闭店前游玩 -->
    <div v-if="pageRoute.name === 'join' && onlineJoinClosingWarning" class="q-dim" @click.self="onlineJoinClosingWarning = null">
      <section class="q-dialog" role="alertdialog" aria-modal="true" :aria-label="CLOSING_WARNING_TITLE">
        <h2 class="q-dialog-title">{{ CLOSING_WARNING_TITLE }}</h2>
        <p><DotText :text="onlineJoinClosingWarningText" /></p>
        <div class="q-confirm-row">
          <button class="q-secondary" type="button" @click="onlineJoinClosingWarning = null">取消</button>
          <button class="q-primary" type="button" @click="confirmOnlineJoinClosingWarning"><OperationIcon v-if="onlineJoinWarningSubmitting" name="join-queue" :size="18" />{{ onlineJoinWarningSubmitting ? CLOSING_WARNING_CONFIRM : onlineJoinWarningMachine ? `选择 机台 ${onlineJoinWarningMachine.id}` : '选择机台' }}</button>
        </div>
      </section>
    </div>

    <!-- 暂不能线上加入排队 -->
    <div v-if="joinUnavailableVisible" class="q-dim" @click.self="joinUnavailableVisible = false">
      <section class="q-dialog" role="alertdialog" aria-modal="true" aria-label="暂不能线上加入排队">
        <h2 class="q-dialog-title">暂不能线上加入排队</h2>
        <p>{{ onlineRegistrationSummary }}。</p>
        <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="joinUnavailableVisible = false">关闭</button></div>
      </section>
    </div>

    <!-- 已在排队 -->
    <div v-if="alreadyQueuedVisible" class="q-dim" @click.self="alreadyQueuedVisible = false">
      <section class="q-dialog" role="alertdialog" aria-modal="true" aria-label="已在排队">
        <h2 class="q-dialog-title">已在排队</h2>
        <p><DotText :text="alreadyQueuedText" /></p>
        <button class="q-primary" type="button" @click="alreadyQueuedOpenOwn">查看我的排队</button>
        <button class="q-secondary is-gap" type="button" @click="alreadyQueuedForOther"><OperationIcon name="join-queue" :size="18" />为他人线上加入排队</button>
        <div class="q-dialog-close"><button class="q-text-btn" type="button" @click="alreadyQueuedVisible = false">取消</button></div>
      </section>
    </div>

    <!-- 绑定玩家账户, for the profile this browser keeps (A5) -->
    <KeptBindingGuide v-if="keptBindingGuideVisible && keptProfile" :nickname="keptProfile.profile.nickname"
      @scan="scanKeptBindingCode" @close="keptBindingGuideVisible = false" />

    <!-- 更换“我的排队”标记 -->
    <div v-if="pendingSelfRegistration" class="q-dim" @click.self="pendingSelfRegistration = null">
      <section class="q-dialog" role="alertdialog" aria-modal="true" aria-label="更换“我的排队”标记？">
        <h2 class="q-dialog-title">更换“我的排队”标记？</h2>
        <p>当前标记的是“{{ markedSelf?.displayId }}”的登记。确认后，将改为标记“{{ pendingSelfRegistration.displayId }}”的登记。</p>
        <div class="q-confirm-row">
          <button class="q-secondary" type="button" @click="pendingSelfRegistration = null">取消</button>
          <button class="q-primary" type="button" @click="confirmReplaceMarkedSelf(); openOwnRegistration()">确认</button>
        </div>
      </section>
    </div>
  </div>
</template>
