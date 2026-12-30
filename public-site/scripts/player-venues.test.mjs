import assert from 'node:assert/strict'
import test from 'node:test'
import { parsePlayerDirectory, playerVenueFetch, readPlayerDirectory, resolvePlayerVenue } from '../src/queue/playerVenues.js'

const instance = { instance_id: '00000000-0000-0000-0000-000000000001' }
const a = {
  id: '00000000-0000-0000-0000-000000000002', name: '同名店', code: 'AA234567',
  city: '杭州', description: '靠近车站。', status: 'ACTIVE'
}
const b = { ...a, id: '00000000-0000-0000-0000-000000000003', code: 'BB234567' }
const directory = parsePlayerDirectory({ instance, venues: [a, b] })

test('selection uses stable ids, confirms other venues, and never guesses a replacement', () => {
  const [one, two] = directory.venues
  assert.equal(one.city, '杭州')
  assert.equal(one.description, '靠近车站。')
  const currentKey = one.key
  assert.equal(resolvePlayerVenue(directory).kind, 'CHOOSE')
  assert.equal(resolvePlayerVenue(directory, { legacyCode: b.code }).venue, two)
  assert.equal(resolvePlayerVenue(directory, { currentKey, scannedCode: a.code }).kind, 'SELECTED')
  assert.deepEqual(resolvePlayerVenue(directory, { currentKey, scannedCode: b.code }),
    { kind: 'CONFIRM_SCAN', venue: two })
  assert.equal(resolvePlayerVenue(directory, { currentKey, scannedCode: 'CC234567' }).kind, 'UNAVAILABLE')
  const single = parsePlayerDirectory({ instance, venues: [b] })
  assert.equal(resolvePlayerVenue(single).venue.key, two.key)
  assert.equal(resolvePlayerVenue(single, { currentKey }).kind, 'CHOOSE')
  assert.equal(resolvePlayerVenue(single, { currentKey: 'old', legacyCode: b.code }).kind, 'CHOOSE')
  assert.equal(resolvePlayerVenue({ venues: [] }).kind, 'UNAVAILABLE')
})

test('a malformed or disabled row never silently turns a directory into a single venue', () => {
  for (const row of [a, { ...b, code: a.code }, { ...b, status: 'DISABLED' }, { ...b, id: 'short' }]) {
    assert.throws(() => parsePlayerDirectory({ instance, venues: [a, row] }))
  }
})

test('public discovery preserves the deployment prefix, omits credentials and supports older directories', async () => {
  const calls = []
  const api = 'https://q.test/base/api/queue-status/?venue=STALE#x'
  const venues = await readPlayerDirectory(api, async (url, opts) => {
    assert.equal(opts.credentials, 'omit')
    calls.push(url.href)
    return Response.json(calls.length === 1 ? { venues: [a, b] } : { instance })
  })
  assert.deepEqual(calls, ['https://q.test/base/api/queue-venues', 'https://q.test/base/api/queue-instance'])
  assert.deepEqual(venues, directory)
  assert.equal(await readPlayerDirectory(api, async () => new Response('', { status: 404 })), null)
  await assert.rejects(readPlayerDirectory(api, async () => new Response('', { status: 503 })))
  await assert.rejects(readPlayerDirectory(api, async () => Response.json({})))
})

test('a retry belongs to the original venue even after switching to another venue', async () => {
  const calls = []
  const headers = { 'X-CSRF-Token': 'session' }
  const request = async (_, options) => {
    assert.equal(options.headers.get('X-CSRF-Token'), 'session')
    calls.push(options.headers.get('X-Queue-Venue-ID'))
  }
  const [first, second] = directory.venues.map((venue) => playerVenueFetch(venue, request))
  await first('/api/queue-mobile/on-site', { headers })
  await second('/api/queue-status', { headers })
  await first('/api/queue-mobile/on-site', { headers })
  assert.deepEqual(calls, [a.id, b.id, a.id])
  assert.deepEqual(headers, { 'X-CSRF-Token': 'session' })
  assert.throws(() => first('/api/player-account', { headers: { 'X-Queue-Venue-ID': b.id } }))
  assert.equal(playerVenueFetch(null, request), request)
})
