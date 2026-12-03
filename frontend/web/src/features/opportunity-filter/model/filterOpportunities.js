import { matchesFoldedText } from '@/shared/utils'
import { getEffectiveFilters } from '@/features/opportunity-filter/model/effectiveFilters'
import { getGroupedFilters } from '@/features/opportunity-filter/model/activeFilterGroups'

export const INITIAL_OPPORTUNITY_FILTERS = Object.freeze({
  subjects: [],
  grade: [],
  teachingModes: [],
  location: '',
  locationArea: '',
  budgetMin: '',
  budgetMax: '',
  budgetPreset: '',
  scheduleDays: [],
  scheduleTimes: [],
  showMyApplications: true,
  includeClosed: false,
})

export function filterOpportunities(opportunities, selectedFilters) {
  const filters = getEffectiveFilters(selectedFilters)
  const subjects = filters.subjects ?? []
  const teachingModes = filters.teachingModes ?? []
  const scheduleDays = filters.scheduleDays ?? []
  const scheduleTimes = filters.scheduleTimes ?? []
  if (filters.budgetMin && filters.budgetMax && Number(filters.budgetMin) > Number(filters.budgetMax)) return []

  return opportunities.filter(opportunity => {
    const request = opportunity.request ?? opportunity
    const subjectMatches = !subjects.length || subjects.includes(request.subjectId)
    const selectedGrades = Array.isArray(filters.grade) ? filters.grade : (filters.grade ? [filters.grade] : [])
    const gradeMatches = !selectedGrades.length || selectedGrades.includes(request.gradeId)
    const modeMatches = !teachingModes.length || teachingModes.includes(request.teachingMode)
    // "ward, province" text, compared without diacritics so hand-typed older locations match too.
    const locationMatches = matchesFoldedText(request.location, filters.location) && matchesFoldedText(request.location, filters.locationArea)
    const minMatches = !filters.budgetMin || request.rate.max >= Number(filters.budgetMin)
    const maxMatches = !filters.budgetMax || request.rate.min <= Number(filters.budgetMax)
    // Values within a group are OR; different groups are AND, with day/time matched on one slot.
    const scheduleMatches = !scheduleDays.length && !scheduleTimes.length
      || request.preferredTimes.some(time => (
        (!scheduleDays.length || scheduleDays.includes(time.dayOfWeek))
        && (!scheduleTimes.length || scheduleTimes.includes(getTimeOfDay(time.startTime)))
      ))

    return subjectMatches && gradeMatches && modeMatches && locationMatches && minMatches && maxMatches && scheduleMatches
  })
}

const TIME_RANGES = Object.freeze({
  Morning: [5, 12],
  Afternoon: [12, 17],
  Evening: [17, 24],
})

export function getTimeOfDay(time) {
  const hour = Number(time.split(':')[0])
  return Object.entries(TIME_RANGES).find(([, [start, end]]) => hour >= start && hour < end)?.[0] ?? 'Morning'
}

export function getActiveFilterCount(filters) {
  return getGroupedFilters(filters).length
}

export function toggleGradeGroup(selectedGrades, groupGrades) {
  const groupIds = groupGrades.map(grade => grade.id)
  const allSelected = groupIds.every(id => selectedGrades.includes(id))
  return allSelected
    ? selectedGrades.filter(id => !groupIds.includes(id))
    : [...new Set([...selectedGrades, ...groupIds])]
}

export function serializeFilters(filters) {
  const params = new URLSearchParams()
  Object.entries(filters).forEach(([key, value]) => {
    if (typeof value === 'boolean') {
      if (value !== INITIAL_OPPORTUNITY_FILTERS[key]) params.set(key, String(value))
    } else if (Array.isArray(value) && value.length) params.set(key, value.join(','))
    else if (!Array.isArray(value) && value) params.set(key, value)
  })
  return params
}

export function parseFilters(params) {
  return Object.entries(INITIAL_OPPORTUNITY_FILTERS).reduce((filters, [key, initialValue]) => {
    const value = params.get(key)
    if (!value) return filters
    return { ...filters, [key]: typeof initialValue === 'boolean' ? value === 'true' : Array.isArray(initialValue) ? value.split(',') : value }
  }, { ...INITIAL_OPPORTUNITY_FILTERS })
}
