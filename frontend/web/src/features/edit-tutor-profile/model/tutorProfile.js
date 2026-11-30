import { TEACHING_MODES, TEACHING_MODE_LABELS, VERIFICATION_STATUS } from '@/shared/constants'
import { formatLocation } from '@/entities/profile'

// Profile Service teaching modes are ONLINE | OFFLINE | BOTH; the FE option "Hybrid" is BOTH (BE-013).
const TO_API_MODE = Object.freeze({ [TEACHING_MODES.ONLINE]: 'ONLINE', [TEACHING_MODES.OFFLINE]: 'OFFLINE', [TEACHING_MODES.HYBRID]: 'BOTH' })
export const toApiTeachingMode = mode => TO_API_MODE[mode] ?? null
export const fromApiTeachingMode = mode => (mode === 'BOTH' ? TEACHING_MODES.HYBRID : Object.hasOwn(TO_API_MODE, mode ?? '') ? mode : '')
export const formatApiTeachingMode = mode => TEACHING_MODE_LABELS[fromApiTeachingMode(mode)] ?? ''

export const MAX_EXPERIENCE_YEARS = 60
export const TEXT_LIMIT = 255
export const MAX_RATE = 9_999_999_999
export const CERTIFICATE_MAX_BYTES = 10 * 1024 * 1024
export const CERTIFICATE_TYPES = Object.freeze(['application/pdf', 'image/jpeg', 'image/png'])
export const CERTIFICATE_ACCEPT = '.pdf,.jpg,.jpeg,.png,application/pdf,image/jpeg,image/png'

export const RATE_UNIT_LABELS = Object.freeze({ HOUR: 'Per hour', SESSION: 'Per session', MONTH: 'Per month' })
export const RATE_UNIT_SUFFIX = Object.freeze({ HOUR: 'hour', SESSION: 'session', MONTH: 'month' })
export const formatVnd = amount => `${Number(amount).toLocaleString('en-US', { maximumFractionDigits: 2 })} VND`
export const formatRate = rate => `${formatVnd(rate.amount)} / ${RATE_UNIT_SUFFIX[rate.billingUnit] ?? String(rate.billingUnit).toLowerCase()}`

export const VERIFICATION_COPY = Object.freeze({
  [VERIFICATION_STATUS.PENDING]: { label: 'Verification pending', text: 'An administrator reviews your tutor profile. Any change to your tutor details sends it back for review.' },
  [VERIFICATION_STATUS.VERIFIED]: { label: 'Verified', text: 'Your tutor profile has been verified. Changing your tutor details sends it back for review.' },
  [VERIFICATION_STATUS.REJECTED]: { label: 'Verification rejected', text: 'Your tutor profile was not approved. Update your details, then request verification again.' },
})
export const CERTIFICATE_STATUS_LABELS = Object.freeze({ PENDING: 'Pending review', VERIFIED: 'Verified', REJECTED: 'Rejected' })

export const formatTeachingAreas = areas => (Array.isArray(areas) ? areas.map(formatLocation).filter(Boolean).join('; ') : '')

// ---- Teaching details (experience years + mode) ----
export function validateTeachingDetails({ experienceYears, teachingMode }) {
  const errors = {}
  const text = String(experienceYears ?? '').trim()
  const years = Number(text)
  if (text === '') errors.experienceYears = 'Enter your years of experience.'
  else if (!Number.isInteger(years) || years < 0 || years > MAX_EXPERIENCE_YEARS) errors.experienceYears = `Use a whole number from 0 to ${MAX_EXPERIENCE_YEARS}.`
  if (!toApiTeachingMode(teachingMode)) errors.teachingMode = 'Choose a teaching mode.'
  return errors
}

// ---- Experience ----
export const EMPTY_EXPERIENCE = Object.freeze({ title: '', organization: '', startDate: '', endDate: '', description: '' })
export const toExperienceValues = item => ({ title: item?.title ?? '', organization: item?.organization ?? '', startDate: item?.startDate ?? '', endDate: item?.endDate ?? '', description: item?.description ?? '' })
const DATE = /^\d{4}-\d{2}-\d{2}$/
export function validateExperience(values) {
  const errors = {}
  if (!values.title.trim()) errors.title = 'Enter a title.'
  else if (values.title.trim().length > TEXT_LIMIT) errors.title = `Use at most ${TEXT_LIMIT} characters.`
  if (values.organization.trim().length > TEXT_LIMIT) errors.organization = `Use at most ${TEXT_LIMIT} characters.`
  if (values.startDate && !DATE.test(values.startDate)) errors.startDate = 'Use a valid date.'
  if (values.endDate && !DATE.test(values.endDate)) errors.endDate = 'Use a valid date.'
  if (!errors.startDate && !errors.endDate && values.startDate && values.endDate && values.endDate < values.startDate) errors.endDate = 'End date cannot be before the start date.'
  return errors
}
// Empty optional values are sent as null so an edit can clear them (merge patch).
export const toExperiencePayload = values => ({
  title: values.title.trim(),
  organization: values.organization.trim() || null,
  startDate: values.startDate || null,
  endDate: values.endDate || null,
  description: values.description.trim() || null,
})
export function formatExperienceDates(item) {
  const fmt = value => (value ? new Date(`${value}T00:00:00Z`).toLocaleDateString('en-GB', { month: 'short', year: 'numeric', timeZone: 'UTC' }) : '')
  if (!item?.startDate && !item?.endDate) return ''
  return `${fmt(item.startDate) || '…'} – ${fmt(item.endDate) || 'Present'}`
}

// ---- Rates ----
export function validateRate(text) {
  const value = String(text ?? '').trim()
  if (!value) return 'Enter an amount.'
  const amount = Number(value)
  if (!/^\d+(\.\d{1,2})?$/.test(value) || !(amount > 0)) return 'Use a positive VND amount.'
  if (amount > MAX_RATE) return 'This amount is too large.'
  return ''
}

// ---- Certificates ----
export function certificateFileError(file) {
  if (!file) return 'Choose a file.'
  const name = file.name?.toLowerCase() ?? ''
  const typeOk = CERTIFICATE_TYPES.includes(file.type) || /\.(pdf|jpe?g|png)$/.test(name)
  if (!typeOk) return 'Use a PDF, JPG or PNG file.'
  if (!file.size) return 'This file is empty.'
  if (file.size > CERTIFICATE_MAX_BYTES) return 'Choose a file up to 10 MB.'
  return ''
}
export function validateCertificate({ certificateName, issuer }) {
  const errors = {}
  if (!certificateName.trim()) errors.certificateName = 'Enter the certificate name.'
  else if (certificateName.trim().length > TEXT_LIMIT) errors.certificateName = `Use at most ${TEXT_LIMIT} characters.`
  if (issuer.trim().length > TEXT_LIMIT) errors.issuer = `Use at most ${TEXT_LIMIT} characters.`
  return errors
}
