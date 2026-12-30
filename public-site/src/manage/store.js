// The state of the web management console: the session, the venue's data, the page shown over
// the tabs, the sheet, and every operation with its result banner (blue while the terminal is
// waited for, green when it has done it, red when it has not). A port of ManagementState.kt and
// the chain of commands of ManagementQueueFlows.kt, with the same timings and sentences, so that
// the two clients behave alike.
import { reactive, watch } from 'vue'
import * as api from './api.js'
import { chooseManagementVenue } from './venueSelection.js'
import { ManageApiError, ManageNetworkError } from './api.js'
import { allRegistrations, parseOverview, queueActionDetail } from './model.js'

/** Title of the blue banner while the terminal has not answered. */
export const WAITING_TITLE = '正在等待现场终端确认'
/** Title of the red banner when the terminal refused. */
export const REJECTED_TITLE = '现场终端未执行'
/** After 30 seconds without an answer; the console keeps following and shows the result later. */
export const STILL_WAITING = '操作仍在等待现场终端处理，处理后会显示结果。'
/** Ends the detail of the green banner. */
export const DONE_SUFFIX = '现场终端已执行'
/** A request that never reached the terminal: not sent, or refused by the server. */
export const NOT_DONE_TITLE = '未能完成'
/** Said in place of the small text of a box while the terminal has not answered its last change. */
export const QUEUE_WAITING_REASON = `${WAITING_TITLE}。`
/** 更改游玩偏好 with several changes, titled as the player app titles it. */
export const PREFERENCE_CHANGED = '游玩偏好已更改。'
/** Said when the terminal carried out a command but its queue did not reach the server in time. */
export const CHAIN_NOT_SYNCED = '现场终端尚未同步更改后的队列，请稍后刷新查看。'
export const SEND_FAILED = '请求没有送达服务端，请稍后再试。'
export const QUEUE_CHANGED_REASON = '确认期间现场队列或登记已经变化，请重新查询后再操作。'
const TERMINAL_DID_NOT_EXECUTE = '现场终端没有执行这次操作。'
const RESULT_UNKNOWN_CHECK = '请在网络恢复后刷新查看登记的最新状态。'
/** The server's refusal of a terminal action decided on an older queue than it holds. */
const SERVER_QUEUE_CHANGED = '现场队列或机台配置已经更新，请刷新后重试。'

/** How long the console follows a command the terminal has not answered (the server expires it at 10 minutes). */
const FOLLOW_LIMIT_MILLIS = 11 * 60000
/** How long it waits for the terminal's upload after the terminal carried an operation out. */
const UPLOAD_WAIT_MILLIS = 15000
/** The same for a terminal that names the commands its uploads hold. */
const NAMED_UPLOAD_WAIT_MILLIS = 30000
/** How many times, a second apart, the server's queue is read for the terminal's upload in a chain. */
const CHAIN_SYNC_ATTEMPTS = 20
/** How long a tick box keeps its value after the terminal has done it while the overview lags behind. */
const REQUESTED_TICK_HOLD_MILLIS = 120000
/** The queue kept for 没有网络时 (plan 二): the queue only, never profiles or QQ numbers. */
const OFFLINE_QUEUE_KEY = 'maimai-q-manage-queue'

export const state = reactive({
  /** checking → signedOut | signedIn. */
  session: 'checking',
  instance: null,
  venues: [],
  venueId: null,
  legacy: false,
  directoryError: '',
  unsynced: false,
  directoryBusy: false,
  /** The sentence the sign-in page shows once (登录已过期，请重新登录。). */
  sessionMessage: '',
  remember: false,
  overview: null,
  /** The overview's JSON as received, for the offline copy. */
  loading: false,
  banner: null,
  tab: 0,
  pages: [],
  /** {kind, …} of the sheet shown, or null. */
  sheet: null,
  pending: [],
  /** The last request could not reach the server: the queue shown is the last one read. */
  serverUnreachable: false,
  /** The browser says it has no network (navigator.onLine). */
  offline: typeof navigator !== 'undefined' && navigator.onLine === false,
  /** Set when the queue shown is the copy kept on this device: when it was read. */
  offlineCopySavedAt: null,
  /** registrationId → {value, operation, succeededAtMillis}: tick boxes set by a tap. */
  requestedTicks: {},
  now: Date.now(),
  /** A new version is ready (pwa.js); 重新载入 shows it. */
  updateReady: false,
  /**
   * 查看测试数据 (1.4.0): the test sync the page looks at, named in every request; null for the
   * venue's own data, which the page always opens on.
   */
  testSessionId: null
})

/** Whether operations can be sent now: signed in, with the network, and the live queue shown. */
export function canOperate() {
  return state.session === 'signedIn' && !state.offline && !state.offlineCopySavedAt
}

setInterval(() => { state.now = Date.now() }, 1000)

export function joinDetail(...parts) {
  return parts.filter((part) => part && String(part).trim()).join('·')
}

/** [text] trimmed, with a full stop unless it ends in one (the player app's sentence). */
export function sentence(text) {
  const trimmed = String(text || '').trim()
  if (!trimmed) return ''
  return /[。？！]$/.test(trimmed) ? trimmed : `${trimmed}。`
}

/**
 * The reason a request failed, in the app's words: the server's own sentence, the terminal's
 * sentences for network failures, or [fallback].
 */
export function failureText(error, fallback) {
  if (isTestEnded(error)) return TEST_ENDED_DETAIL
  if (error instanceof ManageApiError) return error.message?.trim() || fallback
  if (error instanceof ManageNetworkError) return error.message
  return fallback
}

// --- pages, the sheet and the browser's 返回 ---------------------------------------------------
//
// The pages over the tabs and the sheet are layers. While any is open the history holds one
// entry more, so that the browser's (or the phone's) 返回 closes the top layer as the app's back
// gesture does; closing the last layer takes that entry away again.

let overlayEntry = false
let ignoreNextPop = false

function layerCount() {
  return state.pages.length + (state.sheet ? 1 : 0)
}

watch(() => layerCount() > 0, (open) => {
  if (open && !overlayEntry) {
    history.pushState({ manageOverlay: true }, '')
    overlayEntry = true
  } else if (!open && overlayEntry) {
    overlayEntry = false
    ignoreNextPop = true
    history.back()
  }
}, { flush: 'post' })

if (typeof window !== 'undefined') {
  window.addEventListener('popstate', () => {
    if (ignoreNextPop) {
      ignoreNextPop = false
      // A venue switch removes its page layer with history.back(). If another page was opened
      // before that traversal fired, keep the new layer represented in history. Otherwise the
      // next 返回 would leave the management console on a page with no matching history entry.
      if (layerCount() > 0) {
        if (history.state?.manageOverlay) overlayEntry = true
        else {
          history.pushState({ manageOverlay: true }, '')
          overlayEntry = true
        }
      } else {
        overlayEntry = false
      }
      return
    }
    overlayEntry = false
    if (state.sheet) state.sheet = null
    else if (state.pages.length) state.pages = state.pages.slice(0, -1)
    if (layerCount() > 0) {
      history.pushState({ manageOverlay: true }, '')
      overlayEntry = true
    }
  })
}

export function open(page) {
  state.sheet = null
  state.pages = [...state.pages, page]
}

export function back() {
  state.pages = state.pages.slice(0, -1)
}

export function closePages() {
  state.pages = []
}

export function openSheet(sheet) {
  // Without a network every operation is unavailable (plan 二); the queue is only shown.
  if (!canOperate()) return
  state.sheet = sheet
}

export function closeSheet() {
  state.sheet = null
}

export function selectTab(index) {
  state.tab = index
  state.pages = []
  state.sheet = null
}

export function isPending(key) {
  return state.pending.some((operation) => operation.keys.includes(key))
}

// --- banners -----------------------------------------------------------------------------------

let bannerCount = 0

export function fail(detail, title = REJECTED_TITLE) {
  return showBanner('FAILURE', title, detail)
}

/** Shows a banner; returns its id. */
export function showBanner(kind, title, detail) {
  bannerCount += 1
  state.banner = { kind, title, detail, id: `${Date.now()}-${bannerCount}` }
  return state.banner.id
}

export function closeBanner() {
  state.banner = null
}

// --- the session -------------------------------------------------------------------------------

// A request that finds the session ended returns to 登录: with the server's sentence where the
// session expired (MANAGEMENT_SESSION_EXPIRED), silently where there is none (no cookie, or
// another tab signed out).
api.onUnauthorized((message, code) => {
  if (state.session !== 'signedIn') return
  endSession(code === SESSION_EXPIRED_CODE ? message : '')
})

const SESSION_EXPIRED_CODE = 'MANAGEMENT_SESSION_EXPIRED'

/**
 * Counts the sessions and the switches between the venue's data and a test (查看测试数据), so
 * that an operation followed in an ended one stops and says nothing, and an answer that comes
 * back for the other data is not shown.
 */
let sessionGeneration = 0

/** Which session and data the page shows now (sessionGeneration), for what is read outside state. */
export function dataGeneration() {
  return sessionGeneration
}

let dataSwitchListeners = []

/**
 * Calls [listener] whenever the page leaves the data it showed (查看测试数据, 返回正式数据, the
 * session ending), so that what a part keeps outside state (玩家操作现场队列's settings and an
 * unsaved change of them) goes with it, as the overview and the pages do.
 */
export function onDataSwitched(listener) {
  dataSwitchListeners.push(listener)
  return () => { dataSwitchListeners = dataSwitchListeners.filter((item) => item !== listener) }
}

function dropKeptData() {
  dataSwitchListeners.forEach((listener) => listener())
}

/**
 * A venue or test-data switch discards every page and sheet. Close the browser history entry at
 * the same time, instead of leaving the post-state watcher to do it after the old page has been
 * rendered once more. The popstate handler ignores the matching history.back() event.
 */
function closeOverlayForDataSwitch() {
  if (!overlayEntry) return
  overlayEntry = false
  ignoreNextPop = true
  if (typeof window !== 'undefined') history.back()
}

function endSession(message = '') {
  directoryRead += 1
  sessionGeneration += 1
  dropKeptData()
  state.testSessionId = null
  api.setTestSession(null)
  api.setCsrfToken('')
  clearOfflineCopy()
  try {
    sessionStorage.removeItem(CHOICE_KEY)
    localStorage.removeItem(CHOICE_KEY)
  } catch { /* storage disabled */ }
  state.venues = []
  state.instance = null
  state.venueId = null
  state.legacy = false
  state.directoryError = ''
  state.directoryBusy = false
  state.unsynced = false
  api.setVenue(null)
  state.session = 'signedOut'
  state.sessionMessage = message
  state.offlineCopySavedAt = null
  state.serverUnreachable = false
  state.overview = null
  state.pages = []
  state.sheet = null
  state.pending = []
  state.banner = null
  state.requestedTicks = {}
  state.tab = 0
}

/** Reads the session after the page opens; the offline copy shows meanwhile where there is one. */
export async function checkSession() {
  try {
    const session = await api.readSession()
    api.setCsrfToken(session.csrf_token)
    state.remember = session.remember === true
    state.session = 'signedIn'
    state.sessionMessage = ''
    // The server answered: the offline copy has done its part, and the queue is read now.
    state.offlineCopySavedAt = null
    state.serverUnreachable = false
    state.overview = null
    await loadDirectory()
  } catch (error) {
    if (error instanceof ManageNetworkError) {
      // No network: the page opens with the queue last read, if this device keeps one.
      const copy = readOfflineCopy()
      if (copy) {
        state.overview = copy.overview
        state.offlineCopySavedAt = copy.savedAt
        state.session = 'signedIn'
        state.serverUnreachable = true
        return
      }
      state.session = 'signedOut'
      state.sessionMessage = error.message
      return
    }
    if (error instanceof ManageApiError && error.status === 401) {
      // No session: everything of the last one goes (the queue, the copy kept on this device).
      // An expired one (MANAGEMENT_SESSION_EXPIRED) says so on 登录; no cookie, or another tab
      // signed out (MANAGEMENT_LOGIN_REQUIRED), is the plain signed-out state.
      endSession(error.code === SESSION_EXPIRED_CODE ? error.message : '')
      return
    }
    if (state.offlineCopySavedAt) {
      // Another refusal while the copy is shown: the copy stays, and the next reading tries again.
      state.serverUnreachable = true
      return
    }
    state.session = 'signedOut'
    state.sessionMessage = failureText(error, SEND_FAILED)
  }
}

export async function signIn(token, remember) {
  const session = await api.signIn(token, remember)
  api.setCsrfToken(session.csrf_token)
  state.remember = session.remember === true
  state.session = 'signedIn'
  state.sessionMessage = ''
  state.tab = 0
  await loadDirectory()
}

/**
 * 退出登录: the server ends the session at once, then this device forgets the queue it kept.
 * Returns whether it signed out. A session already ended on the server (401) counts as signed
 * out; a page token another tab replaced (403 CSRF_TOKEN_INVALID) is read again and the request
 * sent once more; any other failure keeps the session and says so.
 */
export async function signOut() {
  try {
    try {
      await api.signOut()
    } catch (error) {
      if (!(error instanceof ManageApiError && error.status === 403 && error.code === 'CSRF_TOKEN_INVALID')) throw error
      const session = await api.readSession()
      api.setCsrfToken(session.csrf_token)
      await api.signOut()
    }
  } catch (error) {
    if (!(error instanceof ManageApiError && error.status === 401)) {
      fail(failureText(error, SEND_FAILED), '暂时无法退出登录')
      return false
    }
  }
  endSession('')
  return true
}

// --- 查看测试数据 (1.4.0) ---------------------------------------------------------------------------

/** The line over every tab and page while the page looks at a test sync. */
export const TEST_VIEW_LINE = '正在查看测试数据，操作不会保留。'
export const TEST_VIEW_LEAVE = '返回正式数据'
/** The test the page looked at has ended: why a request was refused, and what the page did. */
export const TEST_ENDED_DETAIL = '测试同步已经结束，这次操作没有执行，已返回正式数据。'

/** The server refused a request of a test that has ended. */
export function isTestEnded(error) {
  return error instanceof ManageApiError && error.code === api.TEST_SESSION_ENDED
}

/** 查看测试数据: everything shown from now on is the test's [sessionId]. */
export function viewTest(sessionId) {
  if (!sessionId || state.testSessionId === sessionId) return
  switchData(sessionId)
}

/**
 * 返回正式数据, or the test looked at has [ended]: the venue's data again, with a banner saying
 * so where nothing else is said (a refused operation says it in its own).
 */
export function leaveTest({ ended = false } = {}) {
  if (!state.testSessionId) return
  switchData(null)
  if (ended && (!state.banner || state.banner.kind === 'RUNNING')) showBanner('SUCCESS', '测试同步已结束', '已返回正式数据。')
}

const CHOICE_KEY = 'maimai-q-management-venue'
let directoryRead = 0
let firstChoice = true

function savedChoice() {
  try {
    return JSON.parse(sessionStorage.getItem(CHOICE_KEY) || localStorage.getItem(CHOICE_KEY) || 'null')
  } catch { return null }
}

function rememberChoice(id, unavailable) {
  const saved = JSON.stringify({ instance: state.instance.instance_id, id, unavailable })
  try {
    sessionStorage.setItem(CHOICE_KEY, saved)
    if (id) localStorage.setItem(CHOICE_KEY, saved)
  } catch { /* private tab */ }
}

export function selectVenue(id) {
  if (state.testSessionId || !canOperate() || state.serverUnreachable || state.pending.some((op) => !op.commandId)) {
    fail('请等待当前操作提交完成，或返回正式数据后再切换机厅。')
    return
  }
  if (!state.venues.some((v) => v.id === id && v.status === 'ACTIVE')) return
  if (id === state.venueId) return back()
  directoryRead += 1
  useVenue(id)
  refresh()
}

function useVenue(id, unavailable = false) {
  state.venueId = id
  api.setVenue(id)
  rememberChoice(id, unavailable)
  state.banner = null
  state.directoryError = ''
  state.unsynced = false
  state.loading = false
  state.directoryBusy = false
  switchData(null, false)
}

export async function loadDirectory({ initial = true } = {}) {
  if (state.testSessionId || state.session !== 'signedIn') return
  const serial = ++directoryRead
  const live = () => serial === directoryRead && state.session === 'signedIn' && !state.testSessionId
  state.directoryBusy = true
  try {
    const { venues, instance } = await api.directory()
    if (!live()) return
    const saved = savedChoice()
    const link = firstChoice ? new URL(location.href) : null
    const testNotice = link?.searchParams.has('test_notice')
    const explicit = link?.searchParams.get('venue_id')
    const choose = link?.searchParams.has('choose_venue')
    if (explicit || choose) {
      link.searchParams.delete('choose_venue')
      link.searchParams.delete('venue_id')
      link.searchParams.delete('test_notice')
      history.replaceState(history.state, '', link)
    }
    firstChoice = false
    const savedHere = !choose && saved?.instance === instance.instance_id
    const instanceChanged = state.instance && state.instance.instance_id !== instance.instance_id
    const desired = explicit || state.venueId || (savedHere && saved.id)
    const { id, unavailable } = chooseManagementVenue(venues, desired,
      instanceChanged || (!desired && savedHere && saved.unavailable))
    state.instance = instance
    state.venues = venues
    state.directoryError = ''
    state.serverUnreachable = false
    if (initial || instanceChanged || state.venueId !== id) {
      useVenue(id, unavailable)
      if (id) await refresh()
      if (testNotice) showBanner('SUCCESS', '通知来自测试同步', '当前显示正式数据，请在排队状态中选择查看测试数据。')
    }
    if (live() && unavailable) state.directoryError = '原机厅已停用或无法访问，请重新选择机厅。'
  } catch (error) {
    if (!live()) return
    if (initial && !state.instance && error.status === 404 && !new URL(location.href).searchParams.has('venue_id')) {
      try {
        const raw = await api.fetchOverviewRaw()
        if (live() && raw?.queue?.queue_id && raw.venue && raw.terminal) {
          state.legacy = true
          setOverview(raw)
          return
        }
      } catch { /* keep the directory error */ }
    }
    if (!live()) return
    state.directoryError = failureText(error, '暂时无法读取机厅列表。')
    state.serverUnreachable = error instanceof ManageNetworkError
    if (state.venueId) fail(state.directoryError)
  } finally {
    if (live()) state.directoryBusy = false
  }
}

function switchData(sessionId, reload = true) {
  sessionGeneration += 1
  dropKeptData()
  closeOverlayForDataSwitch()
  state.testSessionId = sessionId
  state.unsynced = false
  state.loading = false
  api.setTestSession(sessionId)
  // Nothing of the other side stays: its pages and sheet, its queue, its operations followed.
  state.overview = null
  state.pages = []
  state.sheet = null
  state.pending = []
  state.requestedTicks = {}
  if (state.banner?.kind === 'RUNNING') state.banner = null
  if (reload) refresh()
}

api.onTestEnded((sessionId) => {
  if (state.testSessionId === sessionId) leaveTest({ ended: true })
})

// --- the offline copy --------------------------------------------------------------------------

/** The overview's JSON without profiles and QQ numbers (plan 二: only the queue is kept). */
function queueOnly(raw) {
  const strip = (registrations) => (Array.isArray(registrations)
    ? registrations.map((registration) => {
      const { qq_number: _qq, ...rest } = registration || {}
      return rest
    })
    : registrations)
  const queue = raw?.queue ? {
    ...raw.queue,
    machines: Array.isArray(raw.queue.machines) ? raw.queue.machines.map((machine) => ({
      ...machine,
      playing: strip(machine.playing),
      waiting_positions: Array.isArray(machine.waiting_positions)
        ? machine.waiting_positions.map((position) => ({ ...position, registrations: strip(position?.registrations) }))
        : machine.waiting_positions
    })) : raw.queue.machines
  } : null
  return {
    venue: raw?.venue ? { id: raw.venue.id, name: raw.venue.name } : null,
    terminal: raw?.terminal || null,
    queue,
    capabilities: raw?.capabilities || null,
    terminal_status: raw?.terminal_status ? {
      online: raw.terminal_status.online,
      last_contact_at: raw.terminal_status.last_contact_at,
      last_successful_sync_at: raw.terminal_status.last_successful_sync_at
    } : null
  }
}

function saveOfflineCopy(raw) {
  try {
    localStorage.setItem(OFFLINE_QUEUE_KEY, JSON.stringify({ savedAt: Date.now(), instance: state.instance?.instance_id, overview: queueOnly(raw) }))
  } catch {
    // Private mode or a full storage: the page simply has no offline copy.
  }
}

function readOfflineCopy() {
  try {
    const stored = JSON.parse(localStorage.getItem(OFFLINE_QUEUE_KEY) || 'null')
    if (!stored?.overview?.queue) return null
    const choice = savedChoice()
    const explicit = new URL(location.href).searchParams.get('venue_id')
    if (new URL(location.href).searchParams.has('choose_venue') || (explicit && explicit !== stored.overview.venue?.id)) return null
    if (stored.instance && (choice?.id !== stored.overview.venue?.id || choice?.instance !== stored.instance)) return null
    return { savedAt: stored.savedAt, overview: parseOverview(stored.overview) }
  } catch {
    return null
  }
}

function clearOfflineCopy() {
  try {
    localStorage.removeItem(OFFLINE_QUEUE_KEY)
  } catch {
    // Nothing kept.
  }
}

if (typeof window !== 'undefined') {
  window.addEventListener('offline', () => {
    state.offline = true
  })
  // 恢复连接后自动刷新 (plan 二).
  window.addEventListener('online', () => {
    state.offline = false
    if (state.session === 'signedIn') {
      if (state.offlineCopySavedAt) checkSession()
      else refresh()
    } else if (state.session === 'signedOut') {
      checkSession()
    }
  })
}

// --- reading -----------------------------------------------------------------------------------

function setOverview(raw) {
  state.overview = parseOverview(raw)
  state.offlineCopySavedAt = null
  state.serverUnreachable = false
  forgetShownTicks(state.overview)
  // A test's queue is never kept as the venue's for 没有网络时.
  if (!state.testSessionId) saveOfflineCopy(raw)
}

/** The overview read and shown; null when the page switched data meanwhile (not shown). */
async function readOverview() {
  const generation = sessionGeneration
  const raw = await api.fetchOverviewRaw()
  if (generation !== sessionGeneration) return null
  if (state.venueId && raw.venue?.id !== state.venueId) throw new ManageApiError(409, '机厅信息不一致。', 'VENUE_MISMATCH')
  if (raw.venue?.status === 'DISABLED') {
    await loadDirectory({ initial: false })
    return null
  }
  state.unsynced = false
  setOverview(raw)
  return state.overview
}

let refreshListeners = []

/**
 * Calls [listener] after every refresh (the commands page reads again with it), with
 * { pulled }: whether the page was pulled down for it (下拉可立即刷新) rather than read by the clock.
 */
export function onRefresh(listener) {
  refreshListeners.push(listener)
  return () => { refreshListeners = refreshListeners.filter((item) => item !== listener) }
}

export async function refresh({ pulled = false } = {}) {
  if (state.session !== 'signedIn') return
  if (state.offlineCopySavedAt) {
    // The page opened without a network: the session itself is read first.
    if (!state.offline) await checkSession()
    return
  }
  if (!state.venueId && !state.legacy) {
    if (!state.directoryBusy) await loadDirectory({ initial: !state.instance })
    return
  }
  const generation = sessionGeneration
  state.loading = true
  try {
    await readOverview()
  } catch (error) {
    if (generation !== sessionGeneration) return
    if (error.code === 'TERMINAL_NOT_READY') {
      state.overview = null
      state.serverUnreachable = false
      state.unsynced = true
      return
    }
    if (['VENUE_DISABLED', 'VENUE_NOT_FOUND', 'VENUE_MISMATCH', 'VENUE_ID_REQUIRED'].includes(error.code)) {
      state.legacy = false
      await loadDirectory({ initial: false })
      return
    }
    if (error instanceof ManageNetworkError) {
      // The header says 暂时无法连接服务端。 already; no banner on every automatic refresh.
      state.serverUnreachable = true
    } else if (isTestEnded(error)) {
      // The page goes back to the venue's data, and says so (leaveTest).
    } else if (!(error instanceof ManageApiError && error.status === 401) && !state.pending.length && !state.banner) {
      fail(failureText(error, '暂时无法连接服务端。'), NOT_DONE_TITLE)
    }
  } finally {
    if (generation === sessionGeneration) state.loading = false
  }
  if (generation !== sessionGeneration) return
  refreshListeners.forEach((listener) => listener({ pulled }))
}

setInterval(() => {
  if (state.session === 'signedIn' && !state.loading && document.visibilityState !== 'hidden') {
    if (state.instance && state.venueId && !state.testSessionId && !state.directoryBusy) loadDirectory({initial:false})
    refresh()
  }
}, 30000)

if (typeof document !== 'undefined') {
  // A phone that wakes the page reads at once instead of showing a queue minutes old.
  document.addEventListener('visibilitychange', () => {
    if (document.visibilityState === 'visible' && state.session === 'signedIn' && !state.loading) refresh()
  })
}

// --- following an operation --------------------------------------------------------------------

function isWaiting(result) {
  return ['PENDING', 'PROCESSING', 'IN_PROGRESS'].includes(String(result.status).toUpperCase())
}

function isDone(result) {
  return String(result.status).toUpperCase() === 'APPLIED'
}

function isRefused(result) {
  return ['REJECTED', 'FAILED'].includes(String(result.status).toUpperCase())
}

const delay = (millis) => new Promise((resolve) => setTimeout(resolve, millis))

/**
 * Whether [overview] holds the queue as the terminal left it after the command [commandId]
 * (managementOverviewShows): named by the terminal where it names them, else received in a later
 * second than the command was completed.
 */
export function overviewShows(overview, commandId, completedAtMillis) {
  const handled = overview.handledCommandIds
  if (handled && commandId) return handled.has(commandId.trim().toLowerCase())
  return overview.receivedAtMillis > completedAtMillis
}

/** A 401: the session ended, and nothing more is followed (onUnauthorized returns to 登录). */
function sessionEnded(error) {
  return error instanceof ManageApiError && error.status === 401
}

async function awaitTerminalUpload(result, commandId, live) {
  const completedAt = result.completedAtMillis
  if (completedAt === null || completedAt === undefined) return
  const startedAt = Date.now()
  let limit = UPLOAD_WAIT_MILLIS
  for (;;) {
    if (!live()) return
    let read = null
    try {
      read = await readOverview()
    } catch (error) {
      if (sessionEnded(error)) return
      read = null
    }
    if (read) {
      if (overviewShows(read, commandId, completedAt)) return
      if (read.handledCommandIds) limit = NAMED_UPLOAD_WAIT_MILLIS
    }
    if (Date.now() - startedAt >= limit) return
    await delay(1000)
  }
}

/** The chain stopped part of the way: the red banner's [title] and [detail]. */
export class ChainStopped extends Error {
  constructor(title, detail) {
    super(detail)
    this.title = title
    this.detail = detail
  }
}

/**
 * Sends an operation and follows it until the terminal answers, with the banners. [label]
 * {operation, subject, success}; [keys] the registrations and machines whose tiles spin
 * meanwhile; [onDone] runs when the terminal has done it; [send] returns the command result.
 * Returns the pending operation (requested ticks keep it). [options.reasonOnlyWhenRefused]: the
 * red banner gives the terminal's reason alone (回溯排队状态, mockup R6).
 */
export function track(label, keys, onDone, send, { reasonOnlyWhenRefused = false } = {}) {
  if (!canOperate()) {
    fail(joinDetail(label.operation, label.subject, '暂时无法连接服务端。'), NOT_DONE_TITLE)
    return null
  }
  const operation = { commandId: null, label, keys: [...(keys || [])], sentAtMillis: Date.now(), id: Math.random() }
  state.pending = [...state.pending, operation]
  let bannerId = showBanner('RUNNING', WAITING_TITLE, joinDetail(label.operation, label.subject))
  const removePending = () => {
    state.pending = state.pending.filter((item) => item.id !== operation.id)
  }
  // The session it was sent in: once that ended (退出登录, a 401), nothing more is read or said.
  const session = sessionGeneration
  const live = () => session === sessionGeneration && state.session === 'signedIn'
  ;(async () => {
    let initial
    try {
      initial = await send()
    } catch (error) {
      if (!live()) {
        removePending()
        return
      }
      if (error instanceof ChainStopped) fail(error.detail, error.title)
      else {
        if (error instanceof ManageNetworkError) state.serverUnreachable = true
        fail(joinDetail(label.operation, label.subject, failureText(error, SEND_FAILED)), NOT_DONE_TITLE)
      }
      removePending()
      // Refused by the server (the queue moved on, say): show the queue it means. A test that
      // ended switches to the venue's data, which reads it already.
      if (!(error instanceof ManageNetworkError) && !isTestEnded(error)) refresh()
      return
    }
    if (!live()) {
      removePending()
      return
    }
    state.serverUnreachable = false
    operation.commandId = initial.commandId
    let result = initial
    try {
      let polls = 0
      let ended = false
      const giveUpAt = Date.now() + FOLLOW_LIMIT_MILLIS
      while (isWaiting(result) && initial.commandId && Date.now() < giveUpAt && live()) {
        // Only in place of this operation's own banner: one another action put up meanwhile (a
        // refused 撤销, say) stays (功能审查后的调整).
        if (polls === 30 && (!state.banner || state.banner.id === bannerId)) {
          bannerId = showBanner('RUNNING', STILL_WAITING, joinDetail(label.operation, label.subject))
        }
        await delay(polls < 30 ? 1000 : 5000)
        if (!live()) break
        polls += 1
        try {
          result = await api.fetchCommand(initial.commandId)
        } catch (error) {
          if (sessionEnded(error)) {
            ended = true
            break
          }
          // Another failed read says nothing about the command: it is with the server.
        }
      }
      if (ended || !live()) return
      if (isDone(result)) await awaitTerminalUpload(result, result.commandId || initial.commandId, live)
      if (!live()) return
      if (isRefused(result)) {
        const reason = result.detail || TERMINAL_DID_NOT_EXECUTE
        fail(reasonOnlyWhenRefused ? reason : joinDetail(label.operation, label.subject, reason))
      } else if (isWaiting(result)) {
        showBanner('RUNNING', STILL_WAITING, joinDetail(label.operation, label.subject))
      } else if (String(result.status).toUpperCase() === 'CANCELLED') {
        // Withdrawn from 等待执行的操作 meanwhile, here or on another device (功能审查后的调整):
        // the waiting banner says so, unless another banner has taken its place.
        if (!state.banner || state.banner.id === bannerId) showBanner('SUCCESS', `已撤销${label.operation}`, label.subject)
      } else {
        showBanner('SUCCESS', label.success.replace(/。$/, ''), joinDetail(label.subject, DONE_SUFFIX))
        onDone?.(result)
      }
    } finally {
      removePending()
      if (live()) refresh()
    }
  })()
  return operation
}

/** An operation that does not wait for the terminal (修改密码): green at once. */
export function direct(label, send, { onDone = null, onFinished = null } = {}) {
  if (!canOperate()) {
    fail(joinDetail(label.operation, label.subject, '暂时无法连接服务端。'), NOT_DONE_TITLE)
    onFinished?.()
    return
  }
  const generation = sessionGeneration
  showBanner('RUNNING', '正在提交', joinDetail(label.operation, label.subject))
  ;(async () => {
    try {
      const detail = await send()
      if (generation !== sessionGeneration) return
      showBanner('SUCCESS', label.success.replace(/。$/, ''), detail || label.subject)
      onDone?.(detail)
      refresh()
    } catch (error) {
      if (generation !== sessionGeneration) return
      fail(failureText(error, SEND_FAILED), NOT_DONE_TITLE)
    } finally {
      if (generation === sessionGeneration) onFinished?.()
    }
  })()
}

/**
 * The green banner's title for a terminal action (managementQueueActionSuccess): the title the
 * terminal's own banner gives the same operation, naming machines by their full name. Creating a
 * registration and the timers keep their sentences.
 */
/** The reason 清空全部登记 sends with REMOVE_REGISTRATIONS; the server names the command after it. */
export const MANAGEMENT_CLEAR_MACHINE_REASON = '管理端清空本机全部登记'

export function queueActionSuccess(request) {
  switch (request.action) {
    case 'ADD_TEMPORARY_REGISTRATION':
    case 'ADD_PROFILE_REGISTRATION': return '已加入排队'
    case 'TRANSFER_REGISTRATIONS':
      if (request.targetMachine) {
        return `${(request.registrationIds || []).length > 1 ? '多份登记已转至 ' : '登记已转至 '}${request.targetMachine.name}。`
      }
      return '登记已转至其他机台'
    case 'FINISH_ROUND': return '本轮已结束，下一轮已开始'
    case 'END_ROUND_ONLY': return '本轮已结束'
    case 'REMOVE_CURRENT_ROUND_AND_START_NEXT': return '本轮登记已移除'
    case 'ENTER_PLAYING_POSITION': return '登记已进入游玩位置'
    // Named as the machine menu's buttons (copy consistency 2026-12-21).
    case 'RESTART_PLAYING_TIMER': return '游玩计时已重新开始'
    case 'RESTART_PENDING_CHECK_IN_TIMERS': return '待签到计时已重新开始'
    case 'RESTART_MACHINE_TIMERS': return '全部计时已重新开始'
    case 'RETURN_PLAYING_TO_WAITING_FRONT': return '登记已撤回至等待顺序'
    case 'MOVE_WAITING_REGISTRATION_INTO_CURRENT_ROUND': return '登记已补入至游玩位置'
    case 'ADVANCE_TO_WAITING_POSITION': return '游玩轮次已补记'
    case 'DEFER_ONE_ROUND': return '登记将暂缓一次'
    case 'CANCEL_DEFER_ONE_ROUND': return '登记已取消暂缓一次'
    case 'SKIP_ONE_TURN': return '登记将轮空一次'
    case 'CANCEL_SKIP_ONE_TURN': return '登记已取消轮空一次'
    case 'TEMPORARILY_LEAVE': return '登记已设为暂时离开'
    case 'CANCEL_TEMPORARY_LEAVE': return '登记已取消暂时离开'
    case 'CHANGE_PREFERENCE':
    case 'SET_PAIRED_MACHINE_QUEUEING': return '游玩偏好已更改'
    case 'CREATE_FIXED_PAIR':
    case 'CREATE_FIXED_PAIR_WITH_REGISTRATION': return '固定组合已建立'
    case 'RELEASE_FIXED_PAIR': return '固定组合已解除'
    case 'MARK_NO_SHOW':
      switch (request.noShowResolution) {
        case 'DEFER_ONE_ROUND':
        case 'DEFER_GROUP_ONE_ROUND': return '未到场，登记将暂缓一次'
        case 'MOVE_TO_TAIL': return '未到场，登记已移至队尾'
        case 'REMOVE': return '未到场，登记已移除'
        default: return '已记录未到场'
      }
    case 'CHECK_IN': return '线上登记已签到'
    case 'REMOVE_REGISTRATIONS':
      return request.reason === MANAGEMENT_CLEAR_MACHINE_REASON ? `${request.machine.name} 的全部登记已移除` : '登记已移除'
    case 'MOVE_WAITING_POSITION':
    case 'REPLACE_WAITING_POSITIONS':
    case 'REPLACE_REGISTRATION_ORDER': return '等待顺序已调整'
    case 'BATCH_CREATE_TEMPORARY_REGISTRATIONS': return '临时登记已批量创建'
    default: return queueActionDetail(request.action, request.machine.id)
  }
}

/** A terminal queue action (ManagementState.queueAction); its success title is the action's own sentence. */
export function queueAction(request, operation, subject, onDone = null) {
  const current = state.overview
  if (!current) return null
  const keys = [...(request.registrationIds || []), request.machine.id]
  if (request.targetMachine) keys.push(request.targetMachine.id)
  return track({ operation, subject, success: queueActionSuccess(request) }, keys, onDone,
    () => api.terminalQueueAction(current, request))
}

// --- chains of commands ------------------------------------------------------------------------

/** The machine and the registration [registrationId] in [overview], wherever it is now. */
export function findRegistration(overview, registrationId) {
  for (const machine of overview?.machines || []) {
    const registration = [...machine.playing, ...machine.waiting].find((item) => item.registrationId === registrationId)
    if (registration) return { machine, registration }
  }
  return null
}

/** Whether [registrationId] is in [overview] with [check] true. */
export function registrationShows(overview, registrationId, check) {
  const found = findRegistration(overview, registrationId)
  return Boolean(found && check(found.registration))
}

/**
 * Reads the server's queue, a second apart, until it holds one newer than [revisionBefore] that
 * [shows] the change (awaitManagementQueue). Null when it has not come after [attempts] readings.
 */
export async function awaitQueue(revisionBefore, shows, attempts = CHAIN_SYNC_ATTEMPTS) {
  for (let attempt = 0; attempt < attempts; attempt += 1) {
    if (attempt > 0) await delay(1000)
    if (state.session !== 'signedIn') return null
    let queue = null
    try {
      // Only read to check, as the app's chain: the queue shown changes with the next refresh.
      queue = await fetchQueue()
    } catch (error) {
      if (sessionEnded(error)) return null
      queue = null
    }
    if (queue && queue.queueRevision > revisionBefore && shows(queue)) return queue
  }
  return null
}

/**
 * One command of a chain: {change, success, shows(before, now) | null, send(queue)} — [change]
 * names what it changes for the banner when the chain stops; [success] the green banner's title
 * when the command comes first; [shows] whether the server's queue shows it carried out; [send]
 * sends it decided on the queue as the server holds it.
 */
export function terminalStep(request, change, shows) {
  return {
    change,
    success: queueActionSuccess(request),
    shows,
    send: (queue) => {
      const machine = queue.machines.find((item) => item.id === request.machine.id)
      if (!machine) throw new ManageApiError(409, QUEUE_CHANGED_REASON)
      return api.terminalQueueAction(queue, { ...request, machine })
    }
  }
}

/** SET_ALLOWS_PASSING through queue-commands (managementPassingStep). Null without a registration. */
export function passingStep(registrations, enabled) {
  const registration = registrations[0]
  if (!registration) return null
  const ids = registrations.map((item) => item.registrationId)
  const who = registration.fixedPair ? '这组固定组合' : '这份登记'
  const fromNextRound = registration.position === 'PLAYING' ? '，本轮游玩结束后生效' : ''
  return {
    change: enabled ? `允许后方的登记越过${who}` : `不再允许后方的登记越过${who}`,
    success: enabled ? `已允许后方的登记越过${who}与前方的登记共同游玩${fromNextRound}。` : `${who}不再允许后方的登记越过${fromNextRound}。`,
    shows: (_before, now) => ids.every((id) => findRegistration(now, id)?.registration.allowsPassing === enabled),
    send: (queue) => {
      const found = findRegistration(queue, registration.registrationId)
      if (!found) throw new ManageApiError(409, QUEUE_CHANGED_REASON)
      return api.queueAction({
        operation: 'SET_ALLOWS_PASSING',
        queueId: queue.queueId,
        registration: found.registration,
        machine: found.machine,
        machineConfigurationRevision: queue.machineConfigurationRevision,
        allowsPassing: enabled
      })
    }
  }
}

async function sendChainStep(step, queue, retriesNewerQueue, checkTarget) {
  let current = queue
  for (let attempt = 0; attempt < 3; attempt += 1) {
    try {
      checkTarget()
      return await step.send(current)
    } catch (error) {
      if (!retriesNewerQueue || !(error instanceof ManageApiError) || error.status !== 409 || error.message !== SERVER_QUEUE_CHANGED) throw error
    }
    await delay(1000)
    let newer = null
    try {
      newer = parseOverview(await api.fetchOverviewRaw())
    } catch {
      newer = null
    }
    if (newer && newer.queueRevision > current.queueRevision) current = newer
  }
  checkTarget()
  return step.send(current)
}

/** The server's queue as it holds it now, read to decide or check a step; not shown. */
async function fetchQueue() {
  return parseOverview(await api.fetchOverviewRaw())
}

async function runChain(steps, decidedOn) {
  const generation = sessionGeneration
  const checkTarget = () => {
    if (generation !== sessionGeneration) throw new ManageApiError(409, '机厅已切换。', 'CONTEXT_CHANGED')
  }
  if (steps.length === 1) {
    const queue = decidedOn || await fetchQueue()
    checkTarget()
    return steps[0].send(queue)
  }
  const applied = []
  const changes = (from) => steps.slice(from).map((step) => step.change).join('；')
  const unsent = (from) => (from < steps.length ? `以下更改尚未提交：${changes(from)}。` : '')
  const stop = (detail, title = applied.length ? '操作未全部完成' : '操作未完成') => {
    refresh()
    throw new ChainStopped(title, applied.join('') + detail)
  }
  let queue = decidedOn || await fetchQueue()
  for (let index = 0; index < steps.length; index += 1) {
    const step = steps[index]
    let initial
    try {
      initial = await sendChainStep(step, queue, index > 0, checkTarget)
    } catch (error) {
      if (error instanceof ManageApiError) stop(`以下更改未完成：${changes(index)}。${sentence(error.message || SEND_FAILED)}`)
      stop(`以下更改未完成：${changes(index)}。${SEND_FAILED}`)
    }
    let result = initial
    let attempts = 0
    while (isWaiting(result) && initial.commandId && attempts < 30) {
      await delay(1000)
      checkTarget()
      attempts += 1
      try {
        result = await api.fetchCommand(initial.commandId)
      } catch {
        stop(`以下更改暂时无法确认是否已经完成：${step.change}。${RESULT_UNKNOWN_CHECK}${unsent(index + 1)}`)
      }
    }
    if (isRefused(result)) {
      stop(`以下更改未完成：${changes(index)}。${sentence(result.detail || TERMINAL_DID_NOT_EXECUTE)}`)
    } else if (String(result.status).toUpperCase() === 'CANCELLED') {
      // Withdrawn from 等待执行的操作 meanwhile, here or on another device: not done, and the
      // rest is not sent (review 2026-12-16; it used to count as done).
      stop(`以下更改已撤销：${step.change}。${unsent(index + 1)}`)
    } else if (isWaiting(result)) {
      if (index === steps.length - 1) return { ...result, commandId: initial.commandId }
      stop(`以下更改仍在等待现场终端处理：${step.change}。请稍后刷新查看。${unsent(index + 1)}`, '操作未全部完成')
    }
    applied.push(sentence(step.success))
    if (index === steps.length - 1) return result
    const before = queue
    if (!step.shows) {
      queue = await fetchQueue()
    } else {
      const next = await awaitQueue(before.queueRevision, (now) => step.shows(before, now))
      if (!next) stop(`${unsent(index + 1)}${CHAIN_NOT_SYNCED}`)
      queue = next
    }
  }
  throw new Error('a chain always returns from its last command')
}

/**
 * Sends [steps] one after another under one banner (sendManagementChain). [success] is the green
 * banner's title: a single command's own sentence; for several, the caller names the whole.
 */
export function sendChain(operation, subject, keys, steps, { success = null, onDone = null } = {}) {
  if (!steps.length) return null
  const decidedOn = state.overview
  const title = success || (steps.length === 1 ? steps[0].success : '操作已完成。')
  return track({ operation, subject, success: title }, keys, onDone, () => runChain(steps, decidedOn))
}

// --- tick boxes set by a tap (ManagementRequestedTicks) ----------------------------------------

export function requestTicks(ids, value, operation) {
  const next = { ...state.requestedTicks }
  ids.forEach((id) => { next[id] = { value, operation, succeededAtMillis: null } })
  state.requestedTicks = next
}

export function ticksSucceeded(ids, atMillis) {
  const next = { ...state.requestedTicks }
  ids.forEach((id) => { if (next[id]) next[id] = { ...next[id], succeededAtMillis: atMillis } })
  state.requestedTicks = next
}

/** Whether the operation of [id]'s tap is still followed; without one, any of [id]'s. */
export function tickPending(id) {
  const tick = state.requestedTicks[id]
  if (!tick) return false
  if (!tick.operation) return isPending(id)
  return state.pending.some((operation) => operation.id === tick.operation.id)
}

function forgetShownTicks(overview) {
  const shown = new Map(allRegistrations(overview).map((registration) => [registration.registrationId, registration]))
  let changed = false
  const next = { ...state.requestedTicks }
  Object.keys(next).forEach((id) => {
    if (shown.get(id)?.allowsPassing === next[id].value) {
      delete next[id]
      changed = true
    }
  })
  if (changed) state.requestedTicks = next
}

/** What a tick box shows (managementShownTick). */
export function shownTick(id, actual) {
  const requested = state.requestedTicks[id]
  if (!requested || requested.value === actual) return actual
  if (tickPending(id)) return requested.value
  if (requested.succeededAtMillis === null) return actual
  return state.now - requested.succeededAtMillis < REQUESTED_TICK_HOLD_MILLIS ? requested.value : actual
}

/**
 * 允许后方的登记越过 on or off for [registrations] by itself, from the position menu
 * (sendAllowsPassing).
 */
export function sendAllowsPassing(machineId, registrations, enabled, subject) {
  const step = passingStep(registrations, enabled)
  if (!step) return
  const ids = registrations.map((registration) => registration.registrationId)
  const operation = sendChain('更改游玩偏好', subject, [...ids, machineId], [step], {
    onDone: () => ticksSucceeded(ids, Date.now())
  })
  // Not sent (no network): the tick shows what the registration holds.
  if (!operation) return
  requestTicks(ids, enabled, operation)
}
