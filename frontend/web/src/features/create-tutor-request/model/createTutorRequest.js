import { addOpportunity, updateOpportunity } from '@/entities/opportunity'
import { SUBJECTS, GRADES, OPPORTUNITY_STATUS, ROLES, CURRENCIES, RATE_UNITS } from '@/shared/constants'
import { validateTutorRequest, canCreateTutorRequest } from '@/features/create-tutor-request/model/validation'
import { REQUEST_TIME_RANGES } from '@/features/create-tutor-request/model/constants'
import { createOpportunity } from '@/features/create-tutor-request/api/createOpportunity'
import { loadMarketplaceCatalog } from '@/features/create-tutor-request/api/skillCatalogApi'

async function resolveCatalog(values, save, catalog) {
  if (save !== createOpportunity || import.meta.env?.MODE === 'test') return { subjects: SUBJECTS, grades: GRADES }
  const resolved = catalog ?? await loadMarketplaceCatalog()
  const find = (items, value) => items.find(item => item.id === value || item.code === value || item.name === value)
  const subject = find(resolved.subjects, values.subjectId)
  const grade = find(resolved.grades, values.gradeId)
  if (!subject || !grade) throw Object.assign(new Error('Skill subject and grade catalog data is unavailable.'), { code: 'CATALOG_UNAVAILABLE' })
  return { subjects: [subject], grades: [grade] }
}

export async function createTutorRequest(user, values, { save = createOpportunity, catalog } = {}) {
  if (!canCreateTutorRequest(user)) throw new Error('Only learners can create requests.')
  // BR-12: quota policy is not defined; do not impose a client-side limit.
  const resolved = await resolveCatalog(values, save, catalog)
  if (Object.keys(validateTutorRequest(values, resolved)).length) throw new Error('Please complete the required request fields.')
  const subject = resolved.subjects.find(item => item.id === values.subjectId || item.code === values.subjectId || item.name === values.subjectId)
  const grade = resolved.grades.find(item => item.id === values.gradeId || item.code === values.gradeId || item.name === values.gradeId)
  const opportunity = await save({
    id: crypto.randomUUID(), title: subject.name + ' Tutor · ' + grade.name,
    subjectId: subject.id, gradeId: grade.id, status: OPPORTUNITY_STATUS.OPEN,
    teachingMode: values.teachingMode, location: values.area?.trim() ?? '',
    rate: { min: Number(values.feeAmount ?? values.budgetMin), max: Number(values.feeAmount ?? values.budgetMax ?? values.feeAmount), currency: CURRENCIES.VND, unit: values.feeUnit === 'HOUR' ? RATE_UNITS.HOUR : values.feeUnit === 'MONTH' ? RATE_UNITS.MONTH : RATE_UNITS.SESSION },
    preferredTimes: values.days.flatMap(dayOfWeek => values.times.map(time => ({ dayOfWeek, ...REQUEST_TIME_RANGES[time] }))),
    description: values.description.trim(), applicantCount: 0, createdBy: user.id, createdAt: Date.now(),
    poster: { name: user.name, initials: user.initials, action: 'is looking for a tutor', subtitle: [ROLES.LEARNER, values.area?.trim(), 'Just now'].filter(Boolean).join(' · ') },
  })
  addOpportunity(opportunity)
  return opportunity
}

export async function updateTutorRequest(user, existing, values, { save = createOpportunity, catalog } = {}) {
  if (!canCreateTutorRequest(user)) throw new Error('Only learners can manage requests.')
  if (!existing || existing.createdBy !== user?.id) throw new Error('You can only edit your own requests.')
  if (existing.status !== OPPORTUNITY_STATUS.OPEN) throw new Error('Only open requests can be edited.')
  const resolved = await resolveCatalog(values, save, catalog)
  if (Object.keys(validateTutorRequest(values, resolved)).length) throw new Error('Please complete the required request fields.')
  const subject = resolved.subjects.find(item => item.id === values.subjectId || item.code === values.subjectId || item.name === values.subjectId)
  const grade = resolved.grades.find(item => item.id === values.gradeId || item.code === values.gradeId || item.name === values.gradeId)
  const next = {
    ...existing,
    title: subject.name + ' Tutor · ' + grade.name,
    subjectId: subject.id,
    gradeId: grade.id,
    teachingMode: values.teachingMode,
    location: values.area?.trim() ?? '',
    rate: { min: Number(values.feeAmount ?? values.budgetMin), max: Number(values.feeAmount ?? values.budgetMax ?? values.feeAmount), currency: CURRENCIES.VND, unit: values.feeUnit === 'HOUR' ? RATE_UNITS.HOUR : values.feeUnit === 'MONTH' ? RATE_UNITS.MONTH : RATE_UNITS.SESSION },
    preferredTimes: values.days.flatMap(dayOfWeek => values.times.map(time => ({ dayOfWeek, ...REQUEST_TIME_RANGES[time] }))),
    description: values.description.trim(),
    poster: { ...existing.poster, name: user.name, initials: user.initials },
  }
  const saved = await save(next)
  return updateOpportunity(existing.id, saved)
}
