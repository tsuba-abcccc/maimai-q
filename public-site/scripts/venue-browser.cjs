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
const endpoint = (resource) => new URL(resource.url()).pathname
const target = (request) => request.headers()['x-queue-venue-id']
const title = '切换到这个机厅？'

async function exercise(browser) {
  const page = await browser.newPage({ viewport: { width: 390, height: 844 }, reducedMotion: 'reduce' })
  page.setDefaultTimeout(5000)
  await page.addInitScript(() => { delete Navigator.prototype.serviceWorker })
  const errors = []
  const calls = []
  let directoryOverride, holdAccount, legacySnapshot
  page.on('pageerror', (error) => errors.push(error.message))
  await page.route('**/*', async (route) => {
    const request = route.request()
    const url = new URL(request.url())
    if (url.origin !== base) return route.abort()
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
      if (directoryOverride?.status === 404) {
        if (url.pathname === queue) return route.fulfill({ json: legacySnapshot })
        return route.fulfill({ status: 401, json: {} })
      }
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
    // Unload the previous document first so a final account or log read from it cannot
    // be counted as a request made by the new link before confirmation.
    await page.goto('about:blank')
    calls.length = 0
    await page.goto(base + '/' + search)
  }
  const onlyDirectory = () => {
    assert.deepEqual(calls, [{ url: directoryPath, venue: undefined, method: 'GET' }])
    assert.deepEqual(errors, [])
  }
  const scoped = (venue) => {
    const reads = calls.filter((call) => call.url !== directoryPath)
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

  const terminalVersion = async (response) => {
    assert.equal(response.status(), 200)
    return (await response.json()).components.find((entry) => entry.key === 'terminal').current.version
  }
  const [firstVersions] = await Promise.all([waitFor('/api/versions', a), button('机厅与系统').click()])
  const firstVersion = await terminalVersion(firstVersions)
  scoped(a)
  await page.locator('.q-venue-row').click()
  const [empty, secondVersions] = await Promise.all([
    waitFor(accountQueue, b), waitFor('/api/versions', b), row(b).click()
  ])
  assert.equal(await terminalVersion(secondVersions), '1.7.1')
  assert.notEqual(firstVersion, '1.7.1')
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
  const { session_token: session, registration_url: registrationUrl } = await onSite.json()
  assert.ok(session)
  await page.waitForURL((url) => url.searchParams.get('mobile_registration') === session)
  assert.equal(new URL(page.url()).searchParams.get('venue'), b.code)
  assert.equal(await saved(), key(b))
  scoped(b)
  const mobile = '/api/queue-mobile/sessions/' + session
  await Promise.all([waitFor(mobile, b), page.reload()])
  assert.equal(await dialog.count(), 0)
  console.log('PASS real on-site code, machine B, session reload in the same venue')

  // Preserve each server-issued query string. Only replace the fixture's public host with
  // the loopback host at which this test serves the built site.
  const issued = await page.request.post(base + '/__fixture__/qr-links')
  assert.equal(issued.status(), 200)
  const links = { ...(await issued.json()), mobile_registration: registrationUrl }
  for (const [parameter, destination, pathPrefix, visible] of [
    ['mobile_registration', b, '/api/queue-mobile/sessions/', null],
    ['player_profile_creation', b, '/api/player-profile-creation/sessions/', '#creation-password-again'],
    ['account_binding', b, '/api/player-account/bindings/', 'text=待绑定玩家'],
    ['operation_confirmation', a, '/api/player-account/operation-confirmations/', '.oc-confirm'],
  ]) {
    const url = new URL(links[parameter])
    const value = url.searchParams.get(parameter)
    assert.ok(value)
    assert.equal(url.searchParams.get('venue'), destination.code)
    const original = destination.id === b.id ? a : b
    await page.evaluate(([k, v]) => localStorage.setItem(k, v), [storageKey, key(original)])
    await open(url.search)
    await dialog.waitFor()
    assert.ok((await dialog.innerText()).includes(destination.code))
    onlyDirectory()
    const [result] = await Promise.all([waitFor(pathPrefix + value, destination), button('确认并切换机厅').click()])
    assert.equal(result.status(), 200, parameter)
    if (visible) await page.locator(visible).first().waitFor()
    else assert.equal((await result.json()).session.machine_id, 'B')
    assert.equal(await saved(), key(destination))
    scoped(destination)
    assert.ok(calls.every((call) => call.method === 'GET'))
    console.log('PASS ' + parameter + ' with a live link')
  }

  await open(link + '&venue=' + a.code)
  await page.getByRole('alert').waitFor()
  assert.deepEqual(calls, [])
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
  const [single] = await Promise.all([waitFor(queue, a), open()])
  legacySnapshot = await single.json()
  await page.context().clearCookies()
  directoryOverride = { status: 404 }
  const [legacy] = await Promise.all([waitFor(queue, null), open()])
  assert.equal(legacy.status(), 200)
  await page.locator('.q-top h1').filter({ hasText: a.name }).waitFor()
  assert.equal(await page.locator('.q-venue-title').count(), 0)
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
