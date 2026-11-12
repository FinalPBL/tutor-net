import { ROLES, SUBJECTS, GRADES, TEACHING_MODES } from '@/shared/constants'
import { LOCATION_OPTIONS, DAY_OPTIONS, TIME_OPTIONS } from '@/features/opportunity-filter'
import { REQUEST_DESCRIPTION_MAX } from '@/features/create-tutor-request/model/constants'

export function canCreateTutorRequest(user) {
  const roles = user?.roles ?? []
  return !roles.includes(ROLES.TUTOR) && roles.some(role => role === ROLES.LEARNER || role === ROLES.PARENT)
}

export function validateTutorRequest(values, { subjects = SUBJECTS, grades = GRADES, requireActiveCatalog = false } = {}) {
  const errors = {}
  const isAllowedCatalogItem = item => requireActiveCatalog ? item.status === 'ACTIVE' : (!item.status || item.status === 'ACTIVE')
  if (!subjects.some(subject => subject.id === values.subjectId && isAllowedCatalogItem(subject))) errors.subjectId = 'Choose a subject.'
  if (!grades.some(grade => grade.id === values.gradeId && isAllowedCatalogItem(grade))) errors.gradeId = 'Choose a grade.'
  if (!Object.values(TEACHING_MODES).includes(values.teachingMode)) errors.teachingMode = 'Choose a teaching mode.'
  if (!LOCATION_OPTIONS.includes(values.area)) errors.area = 'Choose a Da Nang district.'
  const min = Number(values.budgetMin)
  const max = Number(values.budgetMax)
  if (values.budgetMin === '' || values.budgetMax === '' || !Number.isFinite(min) || !Number.isFinite(max) || min < 0 || max <= 0) errors.budget = 'Enter a non-negative minimum and a positive maximum.'
  else if (min > max) errors.budget = 'Minimum must be less than or equal to maximum.'
  if (!values.days.length || !values.days.every(day => DAY_OPTIONS.some(option => option.id === day))) errors.days = 'Choose at least one day.'
  if (!values.times.length || !values.times.every(time => TIME_OPTIONS.some(option => option.id === time))) errors.times = 'Choose at least one time of day.'
  if (values.description.length > REQUEST_DESCRIPTION_MAX) errors.description = 'Description must be 500 characters or fewer.'
  return errors
}
