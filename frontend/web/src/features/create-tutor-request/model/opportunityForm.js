import { TEACHING_MODES } from '@/shared/constants'
import { MARKETPLACE_LIMITS, teachingModeFields, toContractTeachingMode } from '@/entities/opportunity'
import { REQUEST_DESCRIPTION_MAX } from '@/features/create-tutor-request/model/constants'
import { DEFAULT_SESSION_DURATION, scheduleToWindows, validateSchedule, windowsToSchedule } from '@/features/create-tutor-request/model/weeklySchedule'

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
  schedule: {}, sessionDuration: DEFAULT_SESSION_DURATION, description: '',
  feeAmount: '', feeUnit: 'SESSION', feeNegotiable: false,
})
// BE (OpportunityDetails): one optional fee — amount ≥ 0 with at most 10 integer digits and 2
// decimals; a unit (HOUR | SESSION | MONTH) is required with an amount; negotiable flag optional.
// Marketplace has no currency field; amounts are VND like the rest of TutorNET.
export const FEE_UNIT_OPTIONS = Object.freeze([{ id: 'HOUR', name: 'Per hour' }, { id: 'SESSION', name: 'Per session' }, { id: 'MONTH', name: 'Per month' }])
const FEE_PATTERN = /^\d{1,10}(\.\d{1,2})?$/

export const OPPORTUNITY_FORM_FIELDS = Object.freeze(['subjectId', 'gradeId', 'title', 'teachingMode', 'province', 'district', 'onlinePlatform', 'schedule', 'description', 'feeAmount', 'feeUnit'])

// The server trims and then counts UTF-16 units (String.length); so does the form.
const trimmed = value => (typeof value === 'string' ? value.trim() : '')
function maxLength(errors, field, value, max, label) {
  if (trimmed(value).length > max) errors[field] = `${label} must be ${max} characters or fewer.`
}

// The province is required only for in-person (OFFLINE) requests.
export const provinceRequired = mode => toContractTeachingMode(mode) === 'OFFLINE'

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
  // Marketplace (feat/marketplace-service) requires the province for OFFLINE requests.
  const fields = teachingModeFields(values.teachingMode)
  if (fields.location) {
    if (provinceRequired(values.teachingMode) && !trimmed(values.province)) errors.province = 'Choose the province or city for in-person lessons.'
    else maxLength(errors, 'province', values.province, OPPORTUNITY_FORM_LIMITS.province, 'Province or city')
    maxLength(errors, 'district', values.district, OPPORTUNITY_FORM_LIMITS.district, 'Ward or commune')
  }
  if (fields.platform) maxLength(errors, 'onlinePlatform', values.onlinePlatform, OPPORTUNITY_FORM_LIMITS.onlinePlatform, 'Online platform')

  // BE: optional fee. Blank means no fee is stored.
  const fee = String(values.feeAmount ?? '').trim().replace(/,/g, '')
  if (fee && !FEE_PATTERN.test(fee)) errors.feeAmount = 'Enter an amount of 0 or more (up to 10 digits, at most 2 decimals).'
  if (fee && !FEE_UNIT_OPTIONS.some(option => option.id === values.feeUnit)) errors.feeUnit = 'Choose how the fee is charged.'

  // FE (existing): at least one day. FIX-25: one start time per day, sessions end the same day.
  const schedule = validateSchedule(values.schedule, values.sessionDuration)
  if (schedule) errors.schedule = schedule

  // BE: description required (not blank). FE (existing): at most 500.
  if (!trimmed(values.description)) errors.description = 'Describe what you need help with.'
  else maxLength(errors, 'description', values.description, OPPORTUNITY_FORM_LIMITS.description, 'Description')

  return errors
}

// The schedule windows to send for these form values.
export const opportunityFormWindows = values => scheduleToWindows(values.schedule, values.sessionDuration)

// What the schedule sends. Create, or an edit that changed the schedule: the windows and
// sessionsPerWeek = the number of sessions chosen. An edit that left the schedule as it was (or
// keeps windows the editor cannot show) sends the stored windows and keeps the stored count.
export function opportunityScheduleBody(values, { opportunity = null, initialValues = null, keepWindows = false } = {}) {
  if (opportunity && keepWindows) return { timePreferences: opportunity.timePreferences ?? [] }
  const timePreferences = opportunityFormWindows(values)
  const unchanged = opportunity && initialValues
    && JSON.stringify(timePreferences) === JSON.stringify(opportunityFormWindows(initialValues))
  return unchanged ? { timePreferences } : { timePreferences, sessionsPerWeek: timePreferences.length }
}

// Form values for editing a stored opportunity (normalizeOpportunity output). `windowsFit` is false
// when the stored windows cannot be shown as one start time per day with one session length (older
// Morning/Afternoon/Evening grids, other clients), so the editor keeps them unchanged.
export function toOpportunityFormValues(opportunity) {
  const { schedule, duration, fits: windowsFit } = windowsToSchedule(opportunity?.timePreferences)
  return {
    values: {
      subjectId: opportunity?.subjectId ?? '',
      gradeId: opportunity?.gradeId ?? '',
      title: opportunity?.title ?? '',
      teachingMode: opportunity?.teachingMode ?? OPPORTUNITY_FORM_INITIAL.teachingMode,
      province: opportunity?.province ?? '',
      district: opportunity?.district ?? '',
      onlinePlatform: opportunity?.onlinePlatform ?? '',
      schedule,
      sessionDuration: duration,
      description: opportunity?.description ?? '',
      feeAmount: opportunity?.fee ? String(opportunity.fee.amount) : '',
      feeUnit: opportunity?.fee?.unit ?? 'SESSION',
      feeNegotiable: opportunity?.feeNegotiable === true,
    },
    windowsFit,
  }
}
