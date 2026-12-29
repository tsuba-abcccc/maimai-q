import test from 'node:test'
import assert from 'node:assert/strict'
import { readFileSync } from 'node:fs'
import { runInNewContext } from 'node:vm'
import { chooseManagementVenue, venueCaption } from '../src/manage/venueSelection.js'

const a = { id: 'a', name: '星港', status: 'ACTIVE' }
const b = { ...a, id: 'b' }
const closed = { ...b, status: 'DISABLED' }

test('single active venue opens automatically, zero or several require a choice', () => {
  assert.equal(chooseManagementVenue([a, closed]).id, 'a')
  assert.equal(chooseManagementVenue([closed]).id, null)
  assert.equal(chooseManagementVenue([a, b]).id, null)
  assert.equal(chooseManagementVenue([a, b], 'b').id, 'b')
})

test('a missing, disabled or replaced target never redirects to the remaining venue', () => {
  const unavailable = { id: null, unavailable: true }
  assert.deepEqual(chooseManagementVenue([a], 'b'), unavailable)
  assert.deepEqual(chooseManagementVenue([a, closed], 'b'), unavailable)
  assert.deepEqual(chooseManagementVenue([a], 'a', true), unavailable)
})

test('a title distinguishes same-name venues without exposing internal IDs', () => {
  const here = { ...a, code: '0001' }
  assert.equal(venueCaption(here, [here]), '星港')
  assert.equal(venueCaption(here, [here, b]), '星港（0001）')
})

test('notifications stay separate by venue and never redirect an existing tab', async () => {
  const handlers = {}
  const notices = []
  const opened = []
  const self = {
    location: { origin: 'https://queue.example.test' },
    addEventListener: (event, handler) => { handlers[event] = handler },
    registration: { showNotification: async (_, options) => { notices.push(options) } },
    clients: { openWindow: async (url) => { opened.push(new URL(url)) } }
  }
  const script = readFileSync(new URL('../src/manage/sw-template.js', import.meta.url), 'utf8')
  runInNewContext(script, { self, URL, __PRECACHE__: [] })
  const send = (event, fields) => new Promise(resolve => handlers[event]({ ...fields, waitUntil: resolve }))
  for (const [venue_id, kind] of [['a', 'TERMINAL_OFFLINE'], ['b', 'TERMINAL_OFFLINE'], ['a', 'TERMINAL_ONLINE']]) {
    await send('push', { data: { json: () => ({ venue_id, kind }) } })
  }
  assert.equal(notices[0].tag, notices[2].tag)
  assert.notEqual(notices[0].tag, notices[1].tag)
  for (const data of [notices[1].data, { venueId: 'a', test: true }, {}]) {
    await send('notificationclick', { notification: { data, close() {} } })
  }
  assert.equal(opened[0].searchParams.get('venue_id'), 'b')
  assert.equal(opened[1].searchParams.get('test_notice'), '1')
  assert.equal(opened[2].searchParams.get('choose_venue'), '1')
})
