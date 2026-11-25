import { TEACHING_MODE_OPTIONS, MIN_EXPERIENCE, MAX_EXPERIENCE } from '@/features/tutor-profile-setup/model/constants.js'

export function validateTutorProfile({ headline, subjects, grades, teachingMode, experienceYears }) {
  if (!headline.trim()) return 'Please enter your headline'
  if (!subjects.length) return 'Please select at least one subject'
  if (!grades.length) return 'Please select at least one grade'
  if (!TEACHING_MODE_OPTIONS.some(mode => mode.id === teachingMode)) return 'Please select a teaching mode'
  if (experienceYears === '') return 'Please enter your years of experience'
  const years = Number(experienceYears)
  if (!Number.isFinite(years) || !Number.isInteger(years) || years < MIN_EXPERIENCE || years > MAX_EXPERIENCE) return `Years of experience must be a whole number between ${MIN_EXPERIENCE} and ${MAX_EXPERIENCE}`
  return ''
}
