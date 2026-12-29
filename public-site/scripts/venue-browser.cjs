// Run from public-site after pnpm build, with playwright-core and Chromium available.
// Start android/player-client/tools/live_server.py 18789 --two-venues first. Only this
// disposable localhost fixture receives requests. Serve the built files in the browser.
const assert = require('node:assert/strict')
const fs = require('node:fs')
const path = require('node:path')
const { chromium } = require('playwright-core')

const base = 'http://127.0.0.1:18789'
const root = path.resolve(process.argv[2] || path.join(__dirname, '../dist'))
const directoryPath = '/api/queue-venues'
const queue = '/api/queue-status'
const accountQueue = '/api/player-account/queue'
const storageKey = 'maimai-q:player-venue'
const token = 't'.repeat(43)
const endpoint = (resource) => new URL(resource.url()).pathname
const target = (request) => request.headers()['x-queue-venue-id']
const title = '切换到这个机厅？'

async function exercise(browser) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 }, reducedMotion: 'reduce' })
  page.setDefaultTimeout(5000)
  await page.addInitScript(() => { delete Navigator.prototype.serviceWorker })
  const errors = []
  const calls = []
  let directoryOverride, holdAccount
  page.on('pageerror', (error) => errors.push(error.message))
  await page.route('**/*', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    if (url.origin !== base) return route.abort()
    if (request.isNavigationRequest()) calls.length = 0
    if (url.pathname.startsWith('/api/')) {
      calls.push({ url: url.pathname, venue: target(request), method: request.method() })
      if (url.pathname === accountQueue && holdAccount && target(request) === a.id) {
        const pending = holdAccount
        holdAccount = null
        const response = await route.fetch()
        await pending
        return route.fulfill({ response })
      }
      if (url.pathname === directoryPath && directoryOverride) return route.fulfill(directoryOverride)
      if (url.pathname.endsWith('versions')) return route.fulfill({ status: 404 })
      return route.continue()
    }
    const file = path.resolve(root, '.' + url.pathname.replace(/\/$/, '/index.html'))
    if (!file.startsWith(root + path.sep) || !fs.existsSync(file) || !fs.statSync(file).isFile()) {
      return route.fulfill({ status: 404 })
    }
    return route.fulfill({ path: file })
  })

  const directory = await (await page.request.get(base + directoryPath)).json()
  const [a, b] = directory.venues
  assert.equal(a.name, '甲店')
  assert.equal(b.name, '乙店')
  const key = (venue) => directory.instance.instance_id + ':' + venue.id
  const saved = () => page.evaluate((k) => localStorage.getItem(k), storageKey)
  const button = (name) => page.getByRole('button', { name, exact: true })
  const row = (venue) => page.getByRole('radio').filter({ hasText: venue.code })
  const dialog = page.getByRole('alertdialog', { name: title })
  const waitFor = (url, venue) => page.waitForResponse((r) =>
    endpoint(r) === url && target(r.request()) === venue?.id)
  const open = async (search = '') => {
    await page.goto(base + '/' + search)
  }
  const onlyDirectory = () => {
    assert.deepEqual(calls, [{ url: directoryPath, venue: undefined, method: 'GET' }])
    assert.deepEqual(errors, [])
  }
  const scoped = (venue) => {
    const reads = calls.filter((call) => call.url !== directoryPath && !call.url.endsWith('versions'))
    assert.ok(reads.length && reads.every((call) => call.venue === venue.id), JSON.stringify(reads))
    assert.deepEqual(errors, [])
  }
  const login = await page.request.post(base + '/api/player-account/login', {
    data: { qq: '12345678', password: 'live-password' }, headers: { 'X-Queue-Venue-ID': a.id }
  })
  assert.equal(login.status(), 200)
  await open()
  await row(a).waitFor()
  onlyDirectory()
  assert.equal(await button('加入排队').count(), 0)
  const [personal] = await Promise.all([waitFor(accountQueue, a), row(a).click()])
  assert.equal((await personal.json()).registrations.length, 1)
  assert.equal(await saved(), key(a))
  scoped(a)

  await button('机厅与系统').click()
  await page.locator('.q-venue-row').click()
  const [empty] = await Promise.all([waitFor(accountQueue, b), row(b).click()])
  assert.equal((await empty.json()).registrations.length, 0)
  await page.goBack()
  await page.locator('.q-venue-title').filter({ hasText: b.name }).waitFor()
  await page.goForward()
  await page.locator('.q-venue-row').filter({ hasText: b.name }).waitFor()
  await page.goBack()
  await Promise.all([waitFor(accountQueue, b), page.reload()])
  await page.locator('.q-venue-title').click()
  await Promise.all([waitFor(accountQueue, a), row(b).press('Home')])
  assert.equal(await saved(), key(a))
  console.log('PASS first selection, login, settings, back/forward, refresh and keyboard')

  // Hold the first account's queue until B is visible. The test server deliberately uses
  // the same queue id in both venues, so comparing queue ids alone cannot suppress this reply.
  let release
  holdAccount = new Promise((resolve) => { release = resolve })
  await Promise.all([
    page.waitForRequest((r) => endpoint(r) === accountQueue && target(r) === a.id),
    page.reload()
  ])
  await page.locator('.q-venue-title').click()
  await Promise.all([waitFor(accountQueue, b), row(b).click()])
  const late = waitFor(accountQueue, a)
  release()
  await late
  await page.evaluate(() => new Promise((resolve) => requestAnimationFrame(() => requestAnimationFrame(resolve))))
  assert.equal(await page.locator('.q-my').count(), 0)
  await page.locator('.q-venue-title').click()
  await Promise.all([waitFor(accountQueue, a), row(a).click()])
  await page.locator('.q-my').waitFor()
  console.log('PASS old account response is ignored and switching back restores the registration')

  const code = (await (await page.request.get(base + '/__fixture__/on-site')).json()).code
  const link = '?venue=' + b.code + '&on_site=' + code + '&machine=B'
  await open(link)
  await dialog.waitFor()
  assert.ok((await dialog.innerText()).includes(b.code))
  onlyDirectory()
  const sent = []
  const watchCancel = (request) => {
    if (request.method() !== 'GET' || target(request) === b.id) sent.push(endpoint(request))
  }
  page.on('request', watchCancel)
  await Promise.all([waitFor(accountQueue, a), button('取消').click()])
  page.off('request', watchCancel)
  assert.deepEqual(sent, [])
  assert.equal(new URL(page.url()).search, '')
  assert.equal(await saved(), key(a))
  scoped(a)
  assert.ok(calls.every((call) => call.method === 'GET'))
  console.log('PASS cancellation keeps original venue without submitting')

  await open(link)
  await dialog.waitFor()
  onlyDirectory()
  const [onSite] = await Promise.all([waitFor('/api/queue-mobile/on-site', b), button('确认并切换机厅').click()])
  assert.ok(onSite.ok(), await onSite.text())
  assert.equal(onSite.request().postDataJSON().machine_id, 'B')
  const session = (await onSite.json()).session_token
  assert.ok(session)
  await page.waitForURL((url) => url.searchParams.get('mobile_registration') === session)
  assert.equal(new URL(page.url()).searchParams.get('venue'), b.code)
  assert.equal(await saved(), key(b))
  scoped(b)
  const mobile = '/api/queue-mobile/sessions/' + session
  await Promise.all([waitFor(mobile, b), page.reload()])
  assert.equal(await dialog.count(), 0)
  console.log('PASS real on-site code, machine B, session reload in the same venue')

  // A live registration session and three expired tokens exercise entry into each flow.
  for (const [parameter, value, url] of [
    ['mobile_registration', session, mobile],
    ['player_profile_creation', token, '/api/player-profile-creation/sessions/' + token],
    ['account_binding', token, '/api/player-account/bindings/' + token],
    ['operation_confirmation', token, '/api/player-account/operation-confirmations/' + token],
  ]) {
    await page.evaluate(([k, v]) => localStorage.setItem(k, v), [storageKey, key(a)])
    await open('?venue=' + b.code + '&' + parameter + '=' + value)
    await dialog.waitFor()
    onlyDirectory()
    await Promise.all([waitFor(url, b), button('确认并切换机厅').click()])
    assert.equal(await saved(), key(b))
    scoped(b)
    console.log('PASS ' + parameter)
  }

  await open(link + '&venue=' + a.code)
  await page.getByRole('alert').waitFor()
  assert.equal(calls.length, 0)
  await page.evaluate((k) => localStorage.removeItem(k), storageKey)
  await open('?mobile_registration=' + session)
  await row(b).waitFor()
  onlyDirectory()
  await Promise.all([waitFor(mobile, b), waitFor('/api/player-account', b), row(b).click()])
  scoped(b)
  directoryOverride = { status: 503 }
  await open('#/account')
  await button('重试').waitFor()
  onlyDirectory()
  directoryOverride = { json: { ...directory, venues: [] } }
  await button('重试').click()
  await page.getByText('当前没有可用的机厅').waitFor()
  directoryOverride = { json: { ...directory, venues: [a] } }
  await button('重试').click()
  await row(a).waitFor()
  assert.ok(calls.every((call) => call.url === directoryPath))
  await page.evaluate((k) => localStorage.removeItem(k), storageKey)
  await Promise.all([waitFor(queue, a), open()])
  directoryOverride = { status: 404 }
  await Promise.all([waitFor(queue, null), open()])
  assert.deepEqual(errors, [])
  console.log('PASS invalid and legacy links, retry, removed target, single venue and directory 404')
}

async function run() {
  const browser = await chromium.launch()
  const timeout = setTimeout(() => browser.close(), 30000)
  try {
    await exercise(browser)
  } finally {
    clearTimeout(timeout)
    await browser.close()
  }
}
run().catch((error) => {
  console.error(error)
  process.exitCode = 1
})
