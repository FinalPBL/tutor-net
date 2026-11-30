import { describeCatalogRef } from '@/entities/skill'
import { MARKETPLACE_STATUS } from '@/entities/opportunity/model/marketplaceContract'
import { formatPreferredTimes, formatTeachingMode } from '@/shared/utils'

// Display helpers for Marketplace opportunities (shared by My Requests, Find Requests, My Applications) (normalizeOpportunity output). Nothing here
// invents data: absent values read "Not specified", and the fee shows only when the Backend
// stored one (the create form cannot send a fee yet, BE-024).
export const STATUS_LABELS = Object.freeze({
  [MARKETPLACE_STATUS.OPEN]: 'Open',
  [MARKETPLACE_STATUS.CLOSED]: 'Closed',
  [MARKETPLACE_STATUS.CANCELLED]: 'Cancelled',
})
export const statusLabel = status => STATUS_LABELS[status] ?? 'Unknown status'

const FEE_UNITS = Object.freeze({ HOUR: 'hour', SESSION: 'session', MONTH: 'month' })
const amountFormat = new Intl.NumberFormat('en-US', { maximumFractionDigits: 2 })
export function formatFee(fee) {
  if (!fee || !Number.isFinite(fee.amount)) return null
  const unit = FEE_UNITS[fee.unit]
  return `${amountFormat.format(fee.amount)}${unit ? ` / ${unit}` : ''}${fee.negotiable ? ' (negotiable)' : ''}`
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
    schedule: request.timePreferences?.length ? formatPreferredTimes(request.timePreferences) : null,
    fee: formatFee(request.fee),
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
