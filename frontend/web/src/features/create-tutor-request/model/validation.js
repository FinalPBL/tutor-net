import { ROLES, SUBJECTS, GRADES, TEACHING_MODES } from '@/shared/constants'
import { DAY_OPTIONS, TIME_OPTIONS } from '@/features/opportunity-filter'
import { REQUEST_DESCRIPTION_MAX } from '@/features/create-tutor-request/model/constants'

export function canCreateTutorRequest(user) {
  const roles = user?.roles ?? []
  return roles.includes(ROLES.LEARNER)
}

export function shouldShowCreateTutorRequestCta(account) {
  return account?.mode === ROLES.LEARNER && canCreateTutorRequest(account.user)
}

export function validateTutorRequest(values, catalog) {
  const errors = {}
  const subjects = catalog?.subjects ?? SUBJECTS
  const grades = catalog?.grades ?? GRADES
  if (!subjects.some(subject => subject.id === values.subjectId)) errors.subjectId = 'Choose a subject.'
  if (!grades.some(grade => grade.id === values.gradeId)) errors.gradeId = 'Choose a grade.'
  if (!Object.values(TEACHING_MODES).includes(values.teachingMode)) errors.teachingMode = 'Choose a teaching mode.'
  if (values.feeAmount !== undefined) {
    const amount = Number(values.feeAmount)
    if (values.feeAmount === '' || !Number.isFinite(amount) || amount < 0) errors.feeAmount = 'Enter a non-negative fee amount.'
    if (!['HOUR', 'SESSION', 'MONTH'].includes(values.feeUnit)) errors.feeUnit = 'Choose a fee unit.'
  }
  if (values.feeAmount === undefined) {
    const min = Number(values.budgetMin)
    const max = Number(values.budgetMax)
    if (values.budgetMin === '' || values.budgetMax === '' || !Number.isFinite(min) || !Number.isFinite(max) || min < 0 || max <= 0) errors.budget = 'Enter a non-negative minimum and a positive maximum.'
    else if (min > max) errors.budget = 'Minimum must be less than or equal to maximum.'
  }
  if (!values.days.length || !values.days.every(day => DAY_OPTIONS.some(option => option.id === day))) errors.days = 'Choose at least one day.'
  if (!values.times.length || !values.times.every(time => TIME_OPTIONS.some(option => option.id === time))) errors.times = 'Choose at least one time of day.'
  if (values.description.length > REQUEST_DESCRIPTION_MAX) errors.description = 'Description must be 500 characters or fewer.'
  return errors
}
