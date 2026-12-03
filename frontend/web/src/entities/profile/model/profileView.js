import { GRADES } from '@/shared/constants'
import { validatePersonalFields } from '@/entities/profile/model/profileValidation'

// Pure mapping between the Profile contract and existing UI fields.

// Learner completion = the Backend's learner state (verified live 2026-11-25):
// - `learner.missingFields` lists the required details still missing (fullName, currentGrade);
//   `learner.visibility` is PUBLIC only when nothing is missing (and the account is a Learner).
// - `learner` is null until a learner field is written. The same two required fields are then
//   checked on the returned data and the profile is treated as not visible (HIDDEN).
// - `onboardingStatus` is a different, account-level state (fullName only) and is not shown as
//   profile completion. UI state only — it never grants roles or permissions.
export const LEARNER_REQUIRED_FIELDS = Object.freeze(['fullName', 'currentGrade'])
export const LEARNER_FIELD_LABELS = Object.freeze({ fullName: 'Full name', currentGrade: 'Current grade' })

export function getLearnerMissingFields(profile) {
  if (!profile) return [...LEARNER_REQUIRED_FIELDS]
  if (profile.learner && Array.isArray(profile.learner.missingFields)) return profile.learner.missingFields
  return LEARNER_REQUIRED_FIELDS.filter(field => field === 'fullName' ? !profile.fullName?.trim() : !profile.learner?.currentGrade?.trim())
}

export function getLearnerCompletion(profile) {
  const missing = getLearnerMissingFields(profile)
  // Required details: the known ones plus any the Backend reports that the UI does not know yet.
  const required = [...new Set([...LEARNER_REQUIRED_FIELDS, ...missing])]
  const fields = required.map(key => ({ key, label: LEARNER_FIELD_LABELS[key] ?? key, done: !missing.includes(key) }))
  const done = fields.filter(field => field.done).length
  const visibility = profile?.learner?.visibility ?? 'HIDDEN'
  const complete = Boolean(profile) && missing.length === 0
  const missingLabels = fields.filter(field => !field.done).map(field => field.label)
  return {
    complete, visibility, fields, missing, done, total: fields.length,
    source: profile?.learner ? 'backend' : 'derived',
    summary: `${done} of ${fields.length} required details`,
    status: !profile ? 'Loading…'
      : complete ? (visibility === 'PUBLIC' ? 'Complete — visible to tutors' : 'Complete — not visible to tutors yet')
        : `Incomplete — add: ${missingLabels.join(', ')}`,
  }
}

export const formatLocation = location => (location ? [location.district, location.province].filter(Boolean).join(', ') : '')
export const toLocationOptions = page => (page?.items ?? []).map(item => ({ id: item.id, name: formatLocation(item) || 'Unnamed location' }))

// currentGrade is free text (≤ 50) on the Backend; the UI stores the readable grade name.
export const gradeToContract = gradeId => GRADES.find(grade => grade.id === gradeId)?.name ?? null
export const gradeFromContract = value => GRADES.find(grade => grade.name === value || grade.id === value)?.id ?? ''

// First code point of the first two words (never half of a surrogate pair, e.g. emoji).
export const initialsOf = name => name?.trim().split(/\s+/).filter(Boolean).slice(0, 2).map(part => [...part][0].toUpperCase()).join('') || ''

// Form values for the existing Personal Information form (phone is not in the contract).
export function toPersonalValues(profile) {
  return { fullName: profile?.fullName ?? '', phone: '', locationId: profile?.location?.id ?? '', bio: profile?.bio ?? '' }
}

export function toPersonalPatch(values) {
  const bio = values.bio?.trim()
  return { fullName: values.fullName.trim(), bio: bio ? bio : null, locationId: values.locationId || null }
}

export function toLearnerValues(profile) {
  return { grade: gradeFromContract(profile?.learner?.currentGrade), location: profile?.location?.id ?? '', interestedSubjects: [], learningGoal: '' }
}

export function toLearnerPatch(values) {
  return { locationId: values.location || null, learner: { currentGrade: gradeToContract(values.grade) } }
}

// First personal-information error (or ''), from the contract-aligned field validator.
export function validatePersonal(values) {
  return Object.values(validatePersonalFields(values))[0] ?? ''
}
