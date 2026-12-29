import assert from 'node:assert/strict'
import test from 'node:test'
import { parseTerminalLink, readScannedText } from '../src/queue/qrScan.js'

const here = new URL('https://q.example.test/queue-status?venue=AA234567')
const token = 'abc_'.repeat(10)
const code = '29933044.cVenOjFP1EeQ-_ml'
const scan = `https://q.example.test/?on_site=${code}&machine=B`

test('all terminal actions keep the issuing venue when the scan page rebuilds the URL', () => {
  for (const key of ['mobile_registration', 'player_profile_creation', 'account_binding', 'on_site', 'operation_confirmation']) {
    const value = key === 'on_site' ? code : token
    const text = `https://q.example.test/?ignore=1&%76enue=%51Y234567&${key}=${value}&machine=B#page`
    const result = readScannedText(text, here)
    assert.equal(result.kind, 'OPEN')
    const url = new URL(result.url, here)
    assert.equal(url.pathname, here.pathname)
    assert.deepEqual([...url.searchParams], [
      [key, value], ['venue', 'QY234567'], ...(key === 'on_site' ? [['machine', 'B']] : []),
    ])
    assert.equal(parseTerminalLink(url.href).venueCode, 'QY234567')
  }
})

test('legacy links, cross-server scans and malformed venue codes remain distinct', () => {
  assert.equal(parseTerminalLink(scan).venueCode, null)
  assert.deepEqual(readScannedText(scan, here), { kind: 'OPEN', url: `/queue-status?on_site=${code}&machine=B` })
  assert.deepEqual(readScannedText(scan + '&venue=QY234567', new URL('https://other.test/')), { kind: 'OTHER_VENUE' })
  for (const bad of ['', '00000000', 'SHORT', 'QY234567&%76enue=QY234567', 'QY234567%26x']) {
    assert.deepEqual(readScannedText(scan + '&venue=' + bad, here), { kind: 'UNREADABLE' })
  }
})
