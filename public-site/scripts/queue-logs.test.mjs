import assert from 'node:assert/strict'
import test from 'node:test'
import { fetchApiResponse } from '../src/queue/fetchApiResponse.js'
import { concernsRegistration, refreshLogPages } from '../src/queue/queueLogPages.js'
import { normalizeLogLayout, registrationLogTitle } from '../src/queue/queueSnapshot.js'

test('a registration log title identifies the registration by its display name', () => {
  assert.equal(registrationLogTitle('北川'), '“北川”的登记日志')
})

test('a cached HTML page at a log detail URL is retried once, keeping the queue and timeout', async (t) => {
  globalThis.window = { location: { href: 'https://example.test/' } }
  t.after(() => { delete globalThis.window })
  const signal = new AbortController().signal
  const calls = []
  t.mock.method(globalThis, 'fetch', async (url, options) => {
    calls.push(String(url))
    assert.equal(options.signal, signal)
    if (calls.length === 1) return new Response('index', { headers: { 'Content-Type': 'text/html' } })
    return Response.json({ log: { layout: { machines: [{ name: '机台 A', positions: [{ label: 'A1' }] }] } } })
  })
  const url = new URL('/api/queue-logs/entry?queue_id=first', window.location.href)
  const response = await fetchApiResponse(url, { signal })
  const layout = normalizeLogLayout((await response.json()).log.layout)
  assert.equal(layout.machines[0].positions[0].label, 'A1')
  assert.equal(calls.length, 2)
  assert.equal(calls[0], url.href)
  const fresh = new URL(calls[1])
  assert.equal(fresh.searchParams.has('_refresh'), true)
  fresh.searchParams.delete('_refresh')
  assert.equal(fresh.href, url.href)
})

test('persistent HTML is an error and a change to a kept profile is never repeated', async (t) => {
  globalThis.window = { location: { href: 'https://example.test/' } }
  t.after(() => { delete globalThis.window })
  const fetch = t.mock.method(globalThis, 'fetch', async () => (
    new Response('index', { headers: { 'Content-Type': 'text/html' } })
  ))
  for (const method of ['POST', 'DELETE', 'GET']) {
    await assert.rejects(fetchApiResponse('/api/player-profile-memory', { method }))
  }
  assert.equal(fetch.mock.callCount(), 4)
})

test('log response retries can use a fixed venue request function', async () => {
  globalThis.window = { location: { href: 'https://example.test/' } }
  const calls = []
  const request = async (url, options) => {
    calls.push({ url: String(url), venue: options.headers['X-Queue-Venue-ID'] })
    return Response.json({ ok: true })
  }
  const response = await fetchApiResponse(
    '/api/queue-logs?queue_id=first',
    { headers: { 'X-Queue-Venue-ID': 'venue-a' } },
    request
  )
  assert.equal(response.status, 200)
  assert.deepEqual(calls, [{ url: '/api/queue-logs?queue_id=first', venue: 'venue-a' }])
  delete globalThis.window
})

test('a background refresh keeps earlier pages and their cursor only with an overlapping boundary', () => {
  const rows = (...ids) => ids.map((eventId) => ({ eventId }))
  const previous = rows('4', '3', '2', '1')
  const first = { logs: rows('5', '4'), nextCursor: 4 }
  assert.deepEqual(refreshLogPages(previous, 1, first), { logs: rows('5', '4', '3', '2', '1'), nextCursor: 1 })
  assert.equal(refreshLogPages(rows('4', '3'), 3, first), first)
  const gap = { logs: rows('7', '6'), nextCursor: 6 }
  assert.equal(refreshLogPages(previous, 1, gap), gap)
  const cleared = { logs: [], nextCursor: null }
  assert.equal(refreshLogPages(previous, 1, cleared), cleared)
})

test('one registration shows an affected rollback and a machine restore but not the whole startup restore', () => {
  const startup = { registrationIds: ['a'], type: 'QUEUE_RESTORED', title: '上次队列已恢复' }
  assert.equal(concernsRegistration(startup, 'a'), false)
  assert.equal(concernsRegistration({ ...startup, machineId: 'A' }, 'a'), true)
  const rollback = { ...startup, title: '排队状态已回溯' }
  assert.equal(concernsRegistration(rollback, 'a'), true)
  assert.equal(concernsRegistration(rollback, 'b'), false)
  // As the server gives it since 1.4.0 (review 2026-12-21: it was left out).
  assert.equal(concernsRegistration({ ...startup, title: '回溯排队状态' }, 'a'), true)
})
