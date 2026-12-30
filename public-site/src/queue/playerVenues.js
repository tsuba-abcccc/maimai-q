// Public codes are for QR links. An instance and venue UUID pair identifies local queue state.
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/
const CODE = /^[23456789ABCDEFGHJKLMNPQRSTUVWXYZ]{8}$/
export const isPublicVenueCode = (value) => typeof value === 'string' && CODE.test(value)

export function parsePlayerDirectory(payload) {
  const instanceId = payload?.instance?.instance_id
  if (!UUID.test(instanceId) || !Array.isArray(payload.venues)) throw new TypeError('Invalid venue directory')
  const ids = new Set()
  const codes = new Set()
  const venues = payload.venues.map((row) => {
    if (row?.status !== 'ACTIVE' || !UUID.test(row.id) || !isPublicVenueCode(row.code) ||
        ids.has(row.id) || codes.has(row.code)) throw new TypeError('Invalid venue entry')
    ids.add(row.id)
    codes.add(row.code)
    return Object.freeze({
      instanceId,
      id: row.id,
      code: row.code,
      name: typeof row.name === 'string' ? row.name : '',
      city: typeof row.city === 'string' ? row.city : '',
      description: typeof row.description === 'string' ? row.description : '',
      key: `${instanceId}:${row.id}`,
    })
  })
  return { instanceId, venues }
}

// Public discovery must not fetch another queue or use the signed-in player's credentials.
export async function readPlayerDirectory(queueApiUrl, request = fetch) {
  const base = new URL(queueApiUrl, globalThis.location?.href)
  if (!base.pathname.match(/\/queue-status\/?$/)) throw new TypeError('Invalid queue endpoint')
  const get = (endpoint) => request(new URL(endpoint, base.href.replace(/queue-status\/?(?:[?#].*)?$/, '')), {
    credentials: 'omit', cache: 'no-store', headers: { Accept: 'application/json' },
  })
  const result = await get('queue-venues')
  if (result.status === 404) return null
  if (!result.ok) throw new Error(`Venue directory HTTP ${result.status}`)
  const payload = await result.json()
  if (!Object.hasOwn(payload, 'instance') && Array.isArray(payload.venues)) {
    const info = await get('queue-instance')
    if (!info.ok) throw new Error(`Instance HTTP ${info.status}`)
    payload.instance = (await info.json()).instance
  }
  return parsePlayerDirectory(payload)
}

// Choosing a venue is separate from switching. A confirmation result has no side effects.
export function resolvePlayerVenue({ venues }, { currentKey, legacyCode, scannedCode } = {}) {
  if (venues.length === 0) return { kind: 'UNAVAILABLE' }
  const saved = currentKey ? venues.find((venue) => venue.key === currentKey)
    : legacyCode ? venues.find((venue) => venue.code === legacyCode)
      : venues.length === 1 ? venues[0] : null
  if (scannedCode != null) {
    const target = venues.find((venue) => venue.code === scannedCode)
    if (!target) return { kind: 'UNAVAILABLE' }
    if (target !== saved) return { kind: 'CONFIRM_SCAN', venue: target }
  }
  return saved ? { kind: 'SELECTED', venue: saved } : { kind: 'CHOOSE' }
}

// Capture the venue for a whole flow. A later selection must never retarget an existing retry.
export function playerVenueFetch(venue, request = fetch) {
  if (venue == null) return request
  const { id } = venue
  if (!UUID.test(id)) throw new TypeError('Invalid venue id')
  return (url, options = {}) => {
    const headers = new Headers(options.headers)
    const previous = headers.get('X-Queue-Venue-ID')
    if (previous != null && previous !== id) throw new TypeError('Venue mismatch')
    headers.set('X-Queue-Venue-ID', id)
    return request(url, { ...options, headers })
  }
}
