export const formatDateTime = value => {
  const date = value ? new Date(value) : null
  return date && !Number.isNaN(date.getTime()) ? date.toLocaleString('en-GB', { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' }) : '—'
}
export const shortId = value => String(value ?? '').slice(0, 8)
export const VERIFICATION_FILTERS = Object.freeze([{ id: '', name: 'All statuses' }, { id: 'PENDING', name: 'Pending' }, { id: 'VERIFIED', name: 'Verified' }, { id: 'REJECTED', name: 'Rejected' }])
