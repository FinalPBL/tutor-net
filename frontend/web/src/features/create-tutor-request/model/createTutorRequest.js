import { addOpportunity } from '@/entities/opportunity'
import { SUBJECTS, GRADES, OPPORTUNITY_STATUS, CURRENCIES, RATE_UNITS } from '@/shared/constants'
import { validateTutorRequest, canCreateTutorRequest } from '@/features/create-tutor-request/model/validation'
import { REQUEST_TIME_RANGES } from '@/features/create-tutor-request/model/constants'
import { checkOpportunityQuota } from '@/features/create-tutor-request/api/checkOpportunityQuota'
import { createOpportunity } from '@/features/create-tutor-request/api/createOpportunity'

export async function createTutorRequest(user, values, { save = createOpportunity, checkQuota = checkOpportunityQuota, subjects = SUBJECTS, grades = GRADES, requireActiveCatalog = false } = {}) {
  if (!canCreateTutorRequest(user)) throw new Error('Only learners and parents can create requests.')
  if (Object.keys(validateTutorRequest(values, { subjects, grades, requireActiveCatalog })).length) throw new Error('Please complete the required request fields.')
  const reservation = await checkQuota(user)
  try {
    const subject = subjects.find(item => item.id === values.subjectId)
    const grade = grades.find(item => item.id === values.gradeId)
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
