// The web management console's service worker (plan docs/plans/management-additions-2026-12.md,
// 二, “作为应用安装”), written into manage/sw.js at build time (vite.config.js) with the console's
// files. Its scope is /manage/ only, apart from the website's worker. It keeps the console's page
// and files so that it opens without a network (the page then shows the queue last read, every
// operation unavailable, and refreshes when the connection is back); the data itself is never
// kept here (the page keeps only the queue, and forgets it on 退出登录). A new build waits until
// the page offers 网页端管理端已更新 › 重新载入. It shows the console's notifications
// (docs/plans/management-additions-api-2026-12.md, 七).
const VERSION = '__VERSION__'
const PRECACHE = __PRECACHE__
const CACHE = `maimai-q-manage-${VERSION}`
const CACHE_PREFIX = 'maimai-q-manage-'

self.addEventListener('install', (event) => {
  event.waitUntil(caches.open(CACHE).then((cache) => (
    cache.addAll(PRECACHE.map((path) => new Request(path, { cache: 'reload' })))
  )))
})

self.addEventListener('activate', (event) => {
  event.waitUntil((async () => {
    const keys = await caches.keys()
    await Promise.all(keys
      .filter((key) => key.startsWith(CACHE_PREFIX) && key !== CACHE)
      .map((key) => caches.delete(key)))
    await self.clients.claim()
  })())
})

self.addEventListener('message', (event) => {
  if (event.data && event.data.type === 'SKIP_WAITING') self.skipWaiting()
  if (event.data && event.data.type === 'PRECACHE' && event.ports[0]) event.ports[0].postMessage(PRECACHE)
})

self.addEventListener('fetch', (event) => {
  const request = event.request
  if (request.method !== 'GET') return
  const url = new URL(request.url)
  if (url.origin !== self.location.origin) return
  // The data always comes from the server.
  if (url.pathname.startsWith('/api/')) return
  if (request.mode === 'navigate') {
    if (!url.pathname.startsWith('/manage/')) return
    event.respondWith(fetch(request).catch(async () => (
      (await caches.match('/manage/', { cacheName: CACHE })) || Response.error()
    )))
    return
  }
  if (PRECACHE.includes(url.pathname)) {
    event.respondWith(caches.match(url.pathname, { cacheName: CACHE }).then((hit) => hit || fetch(request)))
  }
})

// A notification of the server (contract, 服务端实现时的调整 8): {title, body, kind, command_id,
// url, sent_at}, kind TERMINAL_OFFLINE, TERMINAL_ONLINE or COMMAND_FAILED. 现场终端离线 and its
// recovery share one tag, so that the recovery replaces the notice of going offline; each
// operation that was not carried out has its own.
self.addEventListener('push', (event) => {
  let data = {}
  try {
    data = event.data ? event.data.json() : {}
  } catch {
    data = { body: event.data ? event.data.text() : '' }
  }
  const kind = typeof data.kind === 'string' ? data.kind : ''
  const tag = kind === 'TERMINAL_OFFLINE' || kind === 'TERMINAL_ONLINE'
    ? `manage-terminal-${data.venue_id || 'legacy'}`
    : kind === 'COMMAND_FAILED' && data.command_id ? `manage-command-${data.command_id}` : undefined
  event.waitUntil(self.registration.showNotification(data.title || 'maimai Q 管理端', {
    body: data.body || '',
    tag,
    renotify: Boolean(tag),
    icon: '/manage/icons/icon-192.png',
    timestamp: Number(data.sent_at) || Date.now(),
    data: { url: typeof data.url === 'string' ? data.url : '', venueId: data.venue_id, test: data.test }
  }))
})

/** The address a notification opens: the server's url where it is an http(s) address, else /manage/. */
function notificationTarget(url) {
  try {
    const target = new URL(url || '/manage/', self.location.origin)
    if (target.protocol === 'https:' || target.protocol === 'http:') return target
  } catch {
    // fall through
  }
  return new URL('/manage/', self.location.origin)
}

self.addEventListener('notificationclick', (event) => {
  event.notification.close()
  const target = notificationTarget(event.notification.data?.url)
  const { venueId, test } = event.notification.data || {}
  if (venueId) target.searchParams.set('venue_id', venueId)
  else target.searchParams.set('choose_venue', '1')
  if (test) target.searchParams.set('test_notice', '1')
  // A notification must not change the venue or discard drafts in an open tab.
  event.waitUntil(self.clients.openWindow(target.href))
})
