import { describeCatalogRef } from '@/entities/skill'
import { MARKETPLACE_STATUS } from '@/entities/opportunity/model/marketplaceContract'
import { formatPreferredTimes, formatTeachingMode, scheduleSummary } from '@/shared/utils'

// Display helpers for Marketplace opportunities (shared by My Requests, Find Requests, My Applications) (normalizeOpportunity output). Nothing here
// invents data: absent values read "Not specified", and the fee shows only when one is stored.
export const STATUS_LABELS = Object.freeze({
  [MARKETPLACE_STATUS.OPEN]: 'Open',
  [MARKETPLACE_STATUS.CLOSED]: 'Matched', // CLOSED = an offer was accepted (FIX-18)
  [MARKETPLACE_STATUS.CANCELLED]: 'Cancelled',
})
export const statusLabel = status => STATUS_LABELS[status] ?? 'Unknown status'

const FEE_UNITS = Object.freeze({ HOUR: 'hour', SESSION: 'session', MONTH: 'month' })
const amountFormat = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 })
export function formatFee(fee) {
  if (!fee || !Number.isFinite(fee.amount)) return null
  const unit = FEE_UNITS[fee.unit]
  return `${amountFormat.format(fee.amount)} VND${unit ? ` / ${unit}` : ''}${fee.negotiable ? ' (negotiable)' : ''}`
}

export function formatLocation(request) {
  const place = [request.district, request.province].filter(Boolean).join(', ')
  return [place, request.onlinePlatform].filter(Boolean).join(' · ') || null
}

export function formatCreated(value) {
  const date = value ? new Date(value) : null
  return date && !Number.isNaN(date.getTime()) ? date.toLocaleDateString('en-GB', { day: 'numeric', month: 'short', year: 'numeric' }) : null
}

export function describeRequest(request, lookup = {}) {
  return {
    subject: describeCatalogRef(lookup.subjects, request.subjectId, 'subject'),
    grade: describeCatalogRef(lookup.grades, request.gradeId, 'grade'),
    mode: request.teachingMode ? formatTeachingMode(request.teachingMode) : null,
    location: formatLocation(request),
    schedule: request.timePreferences?.length ? `${formatPreferredTimes(request.timePreferences)} (${scheduleSummary(request.timePreferences)})` : null,
    fee: formatFee(request.fee) ?? (request.feeNegotiable ? 'Negotiable' : null),
    created: formatCreated(request.createdAt),
    status: statusLabel(request.status),
  }
}

export function matchesSearch(request, view, search) {
  const needle = search.toLowerCase().trim()
  if (!needle) return true
  return [request.title, request.description, view.subject.label, view.grade.label, view.location]
    .filter(Boolean).join(' ').toLowerCase().includes(needle)
}

// Adapts a Marketplace opportunity to the shape the existing request filters read
// (features/opportunity-filter filterOpportunities): subject and grade become the FE catalog ids
// through the Skill code (MATH → 'math', GRADE_10 → '10'), location is "district, province", and
// time windows become preferredTimes. There is no rate: budget filters do not apply (BE-024).
// Server-side filters of GET /opportunities (feat/marketplace-service): one subjectId and one gradeId.
// A single selected FE subject / grade maps to its catalog id through the shared `code`; several
// selections (or a catalog that could not be loaded) are not sent and stay client-side filters.
// `ready` is false while a catalog the selection needs is still loading, so the list is asked for
// once with the final filters instead of once per catalog.
export function toServerFilters(filters, lookup = {}, { subjects = [], grades = [] } = {}) {
  const catalogId = (selected, catalog, map) => {
    const ids = Array.isArray(selected) ? selected : (selected ? [selected] : [])
    if (ids.length !== 1 || !map) return null
    const code = catalog.find(item => item.id === ids[0])?.code
    if (!code) return null
    const matches = [...map].filter(([, entry]) => entry.code === code)
    return (matches.find(([, entry]) => entry.active) ?? matches[0])?.[0] ?? null
  }
  const single = value => (Array.isArray(value) ? value.length === 1 : Boolean(value))
  const waiting = lookup.isPending && !lookup.isError && ((single(filters?.subjects) && !lookup.subjects) || (single(filters?.grade) && !lookup.grades))
  return { subjectId: catalogId(filters?.subjects, subjects, lookup.subjects), gradeId: catalogId(filters?.grade, grades, lookup.grades), ready: !waiting }
}

export function toFilterableRequest(request, lookup = {}, { subjects = [], grades = [] } = {}) {
  const feId = (catalog, entry) => (entry?.code ? catalog.find(item => item.code === entry.code)?.id ?? null : null)
  return {
    id: request.id,
    subjectId: feId(subjects, lookup.subjects?.get(request.subjectId)),
    gradeId: feId(grades, lookup.grades?.get(request.gradeId)),
    teachingMode: request.teachingMode,
    location: [request.district, request.province].filter(Boolean).join(', '),
    preferredTimes: request.timePreferences ?? [],
    rate: null,
  }
}
