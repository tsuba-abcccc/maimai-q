// A missing explicit target requires a choice even if only one other venue is open.
export function chooseManagementVenue(venues, desired, instanceChanged = false) {
  if (instanceChanged) return { id: null, unavailable: true }
  const active = venues.filter((venue) => venue.status === 'ACTIVE')
  if (desired) {
    const id = active.find((venue) => venue.id === desired)?.id || null
    return { id, unavailable: !id }
  }
  return { id: active.length === 1 ? active[0].id : null, unavailable: false }
}

export function venueCaption(venue, venues) {
  if (!venue) return ''
  const label = venue.name || '未命名机厅'
  if (!venue.name || venues.some((v) => v.id !== venue.id && v.name === label)) {
    return label + '（' + venue.code + '）'
  }
  return label
}
