import { TEACHING_MODES } from '@/shared/constants'

// Marketplace enums and server rules (OpportunityDetails, TimePreference, V2__marketplace.sql).
// Lengths are UTF-16 units after trimming, exactly as the server counts them (String.length).
export const MARKETPLACE_TEACHING_MODES = Object.freeze({ ONLINE: 'ONLINE', OFFLINE: 'OFFLINE', BOTH: 'BOTH' })
export const MARKETPLACE_STATUS = Object.freeze({ OPEN: 'OPEN', CLOSED: 'CLOSED', CANCELLED: 'CANCELLED' })
export const MARKETPLACE_DAYS = Object.freeze(['MONDAY', 'TUESDAY', 'WEDNESDAY', 'THURSDAY', 'FRIDAY', 'SATURDAY', 'SUNDAY'])
export const MARKETPLACE_LIMITS = Object.freeze({ title: 255, province: 100, district: 100, onlinePlatform: 255 })

// The UI calls the combined mode "Hybrid"; the contract calls it BOTH.
const TO_CONTRACT_MODE = Object.freeze({
  [TEACHING_MODES.ONLINE]: MARKETPLACE_TEACHING_MODES.ONLINE,
  [TEACHING_MODES.OFFLINE]: MARKETPLACE_TEACHING_MODES.OFFLINE,
  [TEACHING_MODES.HYBRID]: MARKETPLACE_TEACHING_MODES.BOTH,
})
const FROM_CONTRACT_MODE = Object.freeze(Object.fromEntries(Object.entries(TO_CONTRACT_MODE).map(([ui, contract]) => [contract, ui])))
export const toContractTeachingMode = mode => TO_CONTRACT_MODE[mode] ?? null
export const fromContractTeachingMode = mode => FROM_CONTRACT_MODE[mode] ?? null

const usesLocation = mode => mode === TEACHING_MODES.OFFLINE || mode === TEACHING_MODES.HYBRID
const usesPlatform = mode => mode === TEACHING_MODES.ONLINE || mode === TEACHING_MODES.HYBRID
export const teachingModeFields = mode => ({ location: usesLocation(mode), platform: usesPlatform(mode) })

const optionalText = value => {
  const text = typeof value === 'string' ? value.trim() : ''
  return text ? text : undefined
}
const withSeconds = time => (/^\d{2}:\d{2}$/.test(time) ? `${time}:00` : time)

// Builds POST /api/v1/opportunities from form values. Only contract fields are sent; fields
// hidden for the chosen teaching mode and blank optional text are omitted. Fee is not sent:
// the form's budget range has no contract field yet (BE-024).
export function toCreateOpportunityRequest(values, { timeRanges }) {
  const fields = teachingModeFields(values.teachingMode)
  const windows = []
  for (const dayOfWeek of values.days ?? []) {
    for (const time of values.times ?? []) {
      const range = timeRanges[time]
      if (range) windows.push({ dayOfWeek, startTime: withSeconds(range.startTime), endTime: withSeconds(range.endTime) })
    }
  }
  const body = {
    subjectId: values.subjectId,
    gradeId: values.gradeId,
    title: values.title.trim(),
    description: values.description.trim(),
    teachingMode: toContractTeachingMode(values.teachingMode),
    province: fields.location ? optionalText(values.province) : undefined,
    district: fields.location ? optionalText(values.district) : undefined,
    onlinePlatform: fields.platform ? optionalText(values.onlinePlatform) : undefined,
    timePreferences: windows.length ? windows : undefined,
  }
  return Object.fromEntries(Object.entries(body).filter(([, value]) => value !== undefined))
}

// Builds PUT /api/v1/opportunities/{id}. PUT replaces the whole opportunity, so contract fields the
// form does not edit (sessions per week, tutor requirements, fee, expected start date) are sent back
// unchanged from the stored opportunity; leaving them out would erase them. `timePreferences`, when
// given, replaces the windows built from the form (used to keep windows the form cannot show).
export function toUpdateOpportunityRequest(values, opportunity, { timeRanges, timePreferences } = {}) {
  const body = toCreateOpportunityRequest(values, { timeRanges })
  if (timePreferences) {
    delete body.timePreferences
    if (timePreferences.length) body.timePreferences = timePreferences.map(item => ({ dayOfWeek: item.dayOfWeek, startTime: withSeconds(item.startTime), endTime: withSeconds(item.endTime) }))
  }
  const kept = {
    sessionsPerWeek: opportunity?.sessionsPerWeek ?? undefined,
    tutorRequirements: opportunity?.tutorRequirements ?? undefined,
    feeAmount: opportunity?.fee ? opportunity.fee.amount : undefined,
    feeUnit: opportunity?.fee ? opportunity.fee.unit ?? undefined : undefined,
    feeNegotiable: opportunity?.feeNegotiable === true ? true : undefined,
    expectedStartDate: opportunity?.expectedStartDate ?? undefined,
  }
  for (const [key, value] of Object.entries(kept)) if (value !== undefined) body[key] = value
  return body
}

const withoutSeconds = time => (typeof time === 'string' ? time.slice(0, 5) : time)
// Normalizes an Opportunity response; unknown enum values stay visible as null, never guessed.
export function normalizeOpportunity(dto) {
  if (!dto || typeof dto !== 'object') return null
  return {
    id: dto.id,
    learnerUserId: dto.learnerUserId,
    subjectId: dto.subjectId,
    gradeId: dto.gradeId,
    title: dto.title ?? '',
    description: dto.description ?? '',
    teachingMode: fromContractTeachingMode(dto.teachingMode),
    province: dto.province ?? null,
    district: dto.district ?? null,
    onlinePlatform: dto.onlinePlatform ?? null,
    sessionsPerWeek: dto.sessionsPerWeek ?? null,
    tutorRequirements: dto.tutorRequirements ?? null,
    fee: dto.feeAmount == null ? null : { amount: Number(dto.feeAmount), unit: dto.feeUnit ?? null, negotiable: dto.feeNegotiable === true },
    feeNegotiable: dto.feeNegotiable === true,
    expectedStartDate: dto.expectedStartDate ?? null,
    timePreferences: (dto.timePreferences ?? []).map(item => ({ dayOfWeek: item.dayOfWeek, startTime: withoutSeconds(item.startTime), endTime: withoutSeconds(item.endTime) })),
    status: Object.values(MARKETPLACE_STATUS).includes(dto.status) ? dto.status : null,
    createdAt: dto.createdAt ?? null,
    updatedAt: dto.updatedAt ?? null,
  }
}

export const MARKETPLACE_OFFER_STATUS = Object.freeze({ PENDING: 'PENDING', ACCEPTED: 'ACCEPTED', REJECTED: 'REJECTED' })
// Offer response: id, opportunityId, tutorUserId, message, status, createdAt, updatedAt.
export function normalizeOffer(dto) {
  if (!dto || typeof dto !== 'object') return null
  return {
    id: dto.id,
    opportunityId: dto.opportunityId,
    tutorUserId: dto.tutorUserId,
    message: dto.message ?? null,
    status: Object.values(MARKETPLACE_OFFER_STATUS).includes(dto.status) ? dto.status : null,
    createdAt: dto.createdAt ?? null,
    updatedAt: dto.updatedAt ?? null,
  }
}
// Relationship response: id, learnerUserId, tutorUserId, acceptedOfferId, createdAt (no opportunityId, BE-024).
export function normalizeRelationship(dto) {
  if (!dto || typeof dto !== 'object') return null
  return { id: dto.id, learnerUserId: dto.learnerUserId, tutorUserId: dto.tutorUserId, acceptedOfferId: dto.acceptedOfferId, createdAt: dto.createdAt ?? null }
}
