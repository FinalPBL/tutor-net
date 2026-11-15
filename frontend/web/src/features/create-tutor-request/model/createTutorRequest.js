import { addOpportunity, updateOpportunity } from '@/entities/opportunity'
import { SUBJECTS, GRADES, OPPORTUNITY_STATUS, CURRENCIES, RATE_UNITS } from '@/shared/constants'
import { validateTutorRequest, canCreateTutorRequest } from '@/features/create-tutor-request/model/validation'
import { REQUEST_TIME_RANGES } from '@/features/create-tutor-request/model/constants'
import { checkOpportunityQuota } from '@/features/create-tutor-request/api/checkOpportunityQuota'
import { createOpportunity } from '@/features/create-tutor-request/api/createOpportunity'

export async function createTutorRequest(user, values, { save = createOpportunity, checkQuota = checkOpportunityQuota } = {}) {
  if (!canCreateTutorRequest(user)) throw new Error('Only learners and parents can create requests.')
  if (Object.keys(validateTutorRequest(values)).length) throw new Error('Please complete the required request fields.')
  const reservation = await checkQuota(user)
  try {
    const subject = SUBJECTS.find(item => item.id === values.subjectId)
    const grade = GRADES.find(item => item.id === values.gradeId)
    const opportunity = await save({
      id: crypto.randomUUID(), title: subject.name + ' Tutor · ' + grade.name,
      subjectId: subject.id, gradeId: grade.id, status: OPPORTUNITY_STATUS.OPEN,
      teachingMode: values.teachingMode, location: values.area,
      rate: { min: Number(values.budgetMin), max: Number(values.budgetMax), currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
      preferredTimes: values.days.flatMap(dayOfWeek => values.times.map(time => ({ dayOfWeek, ...REQUEST_TIME_RANGES[time] }))),
      description: values.description.trim(), applicantCount: 0, createdBy: user.id, createdAt: Date.now(),
      poster: { name: user.name, initials: user.initials, action: 'is looking for a tutor', subtitle: `${user.roles[0]} · ${values.area} · Just now` },
    })
    addOpportunity(opportunity)
    reservation.commit()
    return opportunity
  } catch (error) {
    reservation.release()
    throw error
  }
}

export async function updateTutorRequest(user, existing, values, { save = createOpportunity } = {}) {
  if (!existing || existing.createdBy !== user?.id) throw new Error('You can only edit your own requests.')
  if (existing.status !== OPPORTUNITY_STATUS.OPEN) throw new Error('Only open requests can be edited.')
  if (Object.keys(validateTutorRequest(values)).length) throw new Error('Please complete the required request fields.')
  const subject = SUBJECTS.find(item => item.id === values.subjectId)
  const grade = GRADES.find(item => item.id === values.gradeId)
  const next = {
    ...existing,
    title: subject.name + ' Tutor · ' + grade.name,
    subjectId: subject.id,
    gradeId: grade.id,
    teachingMode: values.teachingMode,
    location: values.area,
    rate: { min: Number(values.budgetMin), max: Number(values.budgetMax), currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
    preferredTimes: values.days.flatMap(dayOfWeek => values.times.map(time => ({ dayOfWeek, ...REQUEST_TIME_RANGES[time] }))),
    description: values.description.trim(),
    poster: { ...existing.poster, name: user.name, initials: user.initials },
  }
  const saved = await save(next)
  return updateOpportunity(existing.id, saved)
}
