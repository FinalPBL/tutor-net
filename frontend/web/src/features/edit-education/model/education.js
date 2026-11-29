import { validateEducationFields } from '@/entities/profile'

// Education form ↔ Profile contract (EducationWrite / Education, OpenAPI v0.2.0). Limits are
// the contract's (code points); description has no contract limit.
export const EDUCATION_LIMITS = Object.freeze({ institutionName: 255, degree: 150, fieldOfStudy: 255, yearMin: 1, yearMax: 9999 })
export const EMPTY_EDUCATION = Object.freeze({ institutionName: '', degree: '', fieldOfStudy: '', startYear: '', endYear: '', description: '' })

export function toEducationValues(education) {
  if (!education) return { ...EMPTY_EDUCATION }
  return {
    institutionName: education.institutionName ?? '', degree: education.degree ?? '', fieldOfStudy: education.fieldOfStudy ?? '',
    startYear: education.startYear == null ? '' : String(education.startYear), endYear: education.endYear == null ? '' : String(education.endYear),
    description: education.description ?? '',
  }
}

const text = value => (value?.trim() ? value.trim() : null)
const year = value => (String(value ?? '').trim() === '' ? null : Number(value))

// Full representation: on PATCH (merge patch) empty optional fields become null (cleared).
export function toEducationPayload(values) {
  return { institutionName: values.institutionName.trim(), degree: text(values.degree), fieldOfStudy: text(values.fieldOfStudy), startYear: year(values.startYear), endYear: year(values.endYear), description: text(values.description) }
}

// First error (or ''), from the contract-aligned field validator.
export function validateEducation(values, options) {
  return Object.values(validateEducationFields(values, options))[0] ?? ''
}

export function formatEducationYears(education) {
  const { startYear: start, endYear: end } = education
  if (start != null && end != null) return start === end ? String(start) : `${start} – ${end}`
  if (start != null) return `From ${start}`
  if (end != null) return `Until ${end}`
  return ''
}
