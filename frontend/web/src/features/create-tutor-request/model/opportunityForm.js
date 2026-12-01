import { TEACHING_MODES } from '@/shared/constants'
import { DAY_OPTIONS, TIME_OPTIONS } from '@/features/opportunity-filter'
import { MARKETPLACE_LIMITS, teachingModeFields, toContractTeachingMode } from '@/entities/opportunity'
import { REQUEST_DESCRIPTION_MAX } from '@/features/create-tutor-request/model/constants'

// Create Tutor Request (POST /api/v1/opportunities). Every rule names its source:
//   BE  = Marketplace OpportunityDetails / TimePreference (verified live, Phase 2A)
//   FE  = rule the form already had before the integration (kept, listed for approval)
// No rule here is stricter than the Backend unless it is marked FE.
export const OPPORTUNITY_FORM_LIMITS = Object.freeze({
  title: MARKETPLACE_LIMITS.title, // BE 255
  province: MARKETPLACE_LIMITS.province, // BE 100
  district: MARKETPLACE_LIMITS.district, // BE 100
  onlinePlatform: MARKETPLACE_LIMITS.onlinePlatform, // BE 255
  description: REQUEST_DESCRIPTION_MAX, // FE 500 (BE: no maximum)
})

export const OPPORTUNITY_FORM_INITIAL = Object.freeze({
  subjectId: '', gradeId: '', title: '', teachingMode: TEACHING_MODES.ONLINE,
  province: '', district: '', onlinePlatform: '',
  days: [], times: [], description: '',
  feeAmount: '', feeUnit: 'SESSION', feeNegotiable: false,
})
// BE (OpportunityDetails): one optional fee — amount ≥ 0 with at most 10 integer digits and 2
// decimals; a unit (HOUR | SESSION | MONTH) is required with an amount; negotiable flag optional.
// Marketplace has no currency field; amounts are VND like the rest of TutorNET.
export const FEE_UNIT_OPTIONS = Object.freeze([{ id: 'HOUR', name: 'Per hour' }, { id: 'SESSION', name: 'Per session' }, { id: 'MONTH', name: 'Per month' }])
const FEE_PATTERN = /^\d{1,10}(\.\d{1,2})?$/

export const OPPORTUNITY_FORM_FIELDS = Object.freeze(['subjectId', 'gradeId', 'title', 'teachingMode', 'province', 'district', 'onlinePlatform', 'days', 'times', 'description', 'feeAmount', 'feeUnit'])

// The server trims and then counts UTF-16 units (String.length); so does the form.
const trimmed = value => (typeof value === 'string' ? value.trim() : '')
function maxLength(errors, field, value, max, label) {
  if (trimmed(value).length > max) errors[field] = `${label} must be ${max} characters or fewer.`
}

export function validateOpportunityForm(values, { subjects = [], grades = [] } = {}) {
  const errors = {}
  // BE: required UUIDs that Skill validates; FE only offers ids the Skill catalog returned.
  if (!values.subjectId) errors.subjectId = 'Choose a subject.'
  else if (!subjects.some(item => item.id === values.subjectId)) errors.subjectId = 'Choose a subject from the list.'
  if (!values.gradeId) errors.gradeId = 'Choose a grade.'
  else if (!grades.some(item => item.id === values.gradeId)) errors.gradeId = 'Choose a grade from the list.'

  // BE: title required (not blank after trimming), at most 255.
  if (!trimmed(values.title)) errors.title = 'Enter a title.'
  else maxLength(errors, 'title', values.title, OPPORTUNITY_FORM_LIMITS.title, 'Title')

  // BE: teachingMode required, ONLINE | OFFLINE | BOTH.
  if (!toContractTeachingMode(values.teachingMode)) errors.teachingMode = 'Choose a teaching mode.'

  // BE: optional, at most 100 / 100 / 255. Only the fields shown for the mode are checked and sent.
  const fields = teachingModeFields(values.teachingMode)
  if (fields.location) {
    maxLength(errors, 'province', values.province, OPPORTUNITY_FORM_LIMITS.province, 'Province or city')
    maxLength(errors, 'district', values.district, OPPORTUNITY_FORM_LIMITS.district, 'District')
  }
  if (fields.platform) maxLength(errors, 'onlinePlatform', values.onlinePlatform, OPPORTUNITY_FORM_LIMITS.onlinePlatform, 'Online platform')

  // BE: optional fee. Blank means no fee is stored.
  const fee = String(values.feeAmount ?? '').trim().replace(/,/g, '')
  if (fee && !FEE_PATTERN.test(fee)) errors.feeAmount = 'Enter an amount of 0 or more (up to 10 digits, at most 2 decimals).'
  if (fee && !FEE_UNIT_OPTIONS.some(option => option.id === values.feeUnit)) errors.feeUnit = 'Choose how the fee is charged.'

  // FE (existing): at least one day and one time of day. BE: windows are optional, start < end.
  if (!values.days?.length || !values.days.every(day => DAY_OPTIONS.some(option => option.id === day))) errors.days = 'Choose at least one day.'
  if (!values.times?.length || !values.times.every(time => TIME_OPTIONS.some(option => option.id === time))) errors.times = 'Choose at least one time of day.'

  // BE: description required (not blank). FE (existing): at most 500.
  if (!trimmed(values.description)) errors.description = 'Describe what you need help with.'
  else maxLength(errors, 'description', values.description, OPPORTUNITY_FORM_LIMITS.description, 'Description')

  return errors
}

// Form values for editing a stored opportunity (normalizeOpportunity output). The form shows time
// windows as preferred days × times of day (REQUEST_TIME_RANGES); `windowsFit` is false when the
// stored windows cannot be shown that way exactly (another client, other hours), so the editor can
// keep them unchanged instead of rewriting them.
export function toOpportunityFormValues(opportunity, timeRanges) {
  const timeOf = window => Object.entries(timeRanges).find(([, range]) => range.startTime === window.startTime && range.endTime === window.endTime)?.[0]
  const windows = opportunity?.timePreferences ?? []
  const days = [...new Set(windows.map(window => window.dayOfWeek))]
  const times = Object.keys(timeRanges).filter(time => windows.some(window => timeOf(window) === time))
  const key = (day, time) => `${day} ${time}`
  const stored = new Set(windows.map(window => key(window.dayOfWeek, timeOf(window))))
  const grid = days.flatMap(day => times.map(time => key(day, time)))
  const windowsFit = windows.length > 0 && windows.every(window => timeOf(window)) && grid.length === stored.size && grid.every(cell => stored.has(cell))
  return {
    values: {
      subjectId: opportunity?.subjectId ?? '',
      gradeId: opportunity?.gradeId ?? '',
      title: opportunity?.title ?? '',
      teachingMode: opportunity?.teachingMode ?? OPPORTUNITY_FORM_INITIAL.teachingMode,
      province: opportunity?.province ?? '',
      district: opportunity?.district ?? '',
      onlinePlatform: opportunity?.onlinePlatform ?? '',
      days: windowsFit ? days : [],
      times: windowsFit ? times : [],
      description: opportunity?.description ?? '',
      feeAmount: opportunity?.fee ? String(opportunity.fee.amount) : '',
      feeUnit: opportunity?.fee?.unit ?? 'SESSION',
      feeNegotiable: opportunity?.feeNegotiable === true,
    },
    windowsFit,
  }
}
