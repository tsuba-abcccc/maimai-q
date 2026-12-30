// 在此设备上记住这份资料 (1.4.0, docs/plans/remembered-profile-2026-12.md): a QQ whose profile has
// no player account can be kept in this browser. 我的排队 then follows that profile, and its
// notices can be pushed here; nothing of the registration or the profile can be changed, which
// needs the account (principle 2). The browser holds an HttpOnly cookie, as for the sign-in, and
// the server's answers carry the CSRF token of the website's requests. A browser keeps a profile
// or is signed in, never both. The sentences are the app's (Sheets.kt, ProfileTab.kt,
// QueueScreen.kt), in the website's own places (W1–W3).

import { fetchApiResponse } from './fetchApiResponse.js'

const QUEUE_API_URL = import.meta.env.VITE_QUEUE_STATUS_API_URL ||
  (typeof window !== 'undefined' ? `${window.location.origin}/api/queue-status` : '/api/queue-status')
export const PROFILE_MEMORY_API_URL = import.meta.env.VITE_PROFILE_MEMORY_API_URL ||
  QUEUE_API_URL.replace(/queue-status\/?(?:\?.*)?$/, 'player-profile-memory')
export const PROFILE_MEMORY_CSRF_COOKIE = 'maimai_q_profile_csrf'

// W1 (plan 第八章).
export const KEEP_NOTE_TITLE = '这个 QQ 仅绑定了本地玩家资料'
export const KEEP_NOTE_TEXT = '可以先在此设备上记住这份资料，查看你的登记并接收排队通知。修改资料或更改登记前，需要在现场终端绑定玩家账户。'
export const KEEP_ACTION = '在此设备上记住这份资料'
export const KEEP_SCAN_ACTION = '扫描现场终端上的二维码'
export const KEEP_REPLACES_MARK = '记住这份资料后，当前浏览器中的“我的排队”标记将被取消。'
// W2.
export const BIND_ACCOUNT = '绑定玩家账户'
export const KEPT_CARD_FOOT = '绑定玩家账户后，可以在这里更改游玩偏好、转至其他机台、延后游玩或退出排队。'
// The join pages' note under the profile's default preference: without an account, 我的排队
// cannot change it, the terminal's menu can.
export const KEPT_PREFERENCE_NOTE = '这是玩家资料中的默认游玩偏好；加入排队以后，可以在现场终端点按这份登记更改游玩偏好。'
// W3.
export const KEPT_ACCOUNT_LINE = '玩家账户·未绑定'
export const KEPT_PROFILE_NOTE = '此设备已记住这份玩家资料。修改资料或更改登记前，需要先绑定玩家账户。'
export const FORGET_KEPT = '取消记住'
export const KEPT_NOTIFICATIONS_NOTE = '绑定玩家账户后，可以在这里修改排队通知设置。'
// The binding guide (A5), from the terminal's home page; ⋮ is drawn as the button (MoreIconText).
export const KEPT_BINDING_FOOT = '完成后，此设备将改为登录这份资料的玩家账户；其他设备将不再记住这份玩家资料。'
export function keptBindingSteps(nickname) {
  return [
    '点按现场终端右上角的 ⋮。',
    '点按“玩家资料库”。',
    `在玩家资料库中点按“${nickname}”。`,
    '点按“绑定玩家账户”。',
    '用此设备扫描现场终端上显示的二维码，并设置密码。'
  ]
}
// The forgetting (A6).
export const FORGET_KEPT_TITLE = '取消记住这份玩家资料？'
export function forgetKeptText(nickname) {
  return `此设备的“我的排队”将不再显示“${nickname}”的登记，也不再接收排队通知。玩家资料和登记不受影响。`
}
// The profile was bound elsewhere, or is gone (A7).
export const KEPT_BOUND_TITLE = '这份玩家资料已绑定玩家账户'
export const KEPT_BOUND_TEXT = '请使用 QQ 号和密码登录。此设备不再记住这份玩家资料。'
export const KEPT_ENDED_TEXT = '此设备不再记住这份玩家资料。'
// The card for the other ends: the profile changed its QQ or is gone, or it was forgotten (by the
// management app, another keeping on this device, the time limit).
export const KEPT_ENDED_TITLE = '此设备不再记住这份玩家资料'
export const KEPT_UNUSABLE_TITLE = '此设备记住的玩家资料已不可用'
export const KEPT_UNUSABLE_TEXT = '请重新输入 QQ 号。'

/** The 我的排队 card's title and text for an ended keeping ({ bound, reason }). */
export function keptEndedCard(ended) {
  if (ended.bound) return { title: KEPT_BOUND_TITLE, text: KEPT_BOUND_TEXT }
  if (ended.reason === 'QQ_CHANGED' || ended.reason === 'GONE') return { title: KEPT_UNUSABLE_TITLE, text: KEPT_UNUSABLE_TEXT }
  return { title: KEPT_ENDED_TITLE, text: '' }
}
// A binding QR of another profile scanned in a browser that keeps one.
export function keptBindingOtherProfileNote(nickname) {
  return `此设备当前记住的是“${nickname}”。完成后，将改为登录这份资料的玩家账户。`
}

function cookieValue(name) {
  if (typeof document === 'undefined') return ''
  const prefix = `${encodeURIComponent(name)}=`
  const value = document.cookie.split(';').map((part) => part.trim())
    .find((part) => part.startsWith(prefix))?.slice(prefix.length) || ''
  try {
    return decodeURIComponent(value)
  } catch {
    return ''
  }
}

export function keptCsrfHeaders(token = '') {
  const value = token || cookieValue(PROFILE_MEMORY_CSRF_COOKIE)
  return value ? { 'X-CSRF-Token': value } : {}
}

async function request(path = '', options = {}, fetcher = fetch) {
  const { headers = {}, ...rest } = options
  const response = await fetchApiResponse(`${PROFILE_MEMORY_API_URL}${path}`, {
    credentials: 'include',
    cache: 'no-store',
    ...rest,
    headers: { Accept: 'application/json', ...(rest.body ? { 'Content-Type': 'application/json' } : {}), ...headers }
  }, fetcher)
  const payload = response.status === 204 ? {} : await response.json().catch(() => ({}))
  return { response, payload }
}

// What the server said of a memory that cannot be read: null when the browser keeps nothing (or
// the server has no memories), { unavailable } during a test whose terminal lacks the profile
// (kept, read again afterwards), or { ended } with why it ended.
function refusal(response, payload) {
  if (response.status !== 401) return null
  if (payload.code === 'PROFILE_MEMORY_UNAVAILABLE') return { unavailable: true }
  if (payload.code === 'PROFILE_MEMORY_ENDED') {
    return {
      ended: {
        bound: payload.reason === 'BOUND',
        reason: payload.reason || '',
        message: payload.error || KEPT_ENDED_TEXT
      }
    }
  }
  return null
}

// GET: { kept } (the profile, its venue and the CSRF token), or what refusal() says, or null.
export async function readKeptProfile(fetcher = fetch, options = {}) {
  try {
    const { response, payload } = await request('', options, fetcher)
    if (response.ok && payload?.profile) return { kept: payload }
    return refusal(response, payload)
  } catch {
    return { failed: true }
  }
}

// The kept profile's registrations, as /api/player-account/queue for an account.
export async function readKeptQueue(fetcher = fetch, options = {}) {
  try {
    const { response, payload } = await request('/queue', options, fetcher)
    if (response.ok) return { queue: payload }
    if (response.status !== 401) return { failed: true }
    return refusal(response, payload) || { gone: true }
  } catch {
    return { failed: true }
  }
}

// POST: keeps the profile of `qq`. Throws with the server's sentence when it cannot.
export async function rememberProfile(qq, fetcher = fetch) {
  const { response, payload } = await request('', { method: 'POST', body: JSON.stringify({ qq }) }, fetcher)
  if (!response.ok) {
    const failure = new Error(payload.error || '暂时无法连接服务端，请稍后重试。')
    failure.code = payload.code || null
    throw failure
  }
  return payload
}

// DELETE: 取消记住 on this browser.
export async function forgetKeptProfile(csrfToken = '', fetcher = fetch) {
  const { response, payload } = await request('', { method: 'DELETE', headers: keptCsrfHeaders(csrfToken) }, fetcher)
  if (!response.ok && response.status !== 401) {
    throw new Error(payload.error || '暂时无法连接服务端，请稍后重试。')
  }
}
