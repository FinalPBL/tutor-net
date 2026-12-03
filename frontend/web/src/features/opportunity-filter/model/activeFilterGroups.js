import { getEffectiveFilters } from '@/features/opportunity-filter/model/effectiveFilters'
import { formatDayLabel, formatGradeLabel, formatSubjectLabel, formatTeachingModeLabel, formatTimeLabel, formatBudgetValue } from '@/features/opportunity-filter/model/filterLabels'

const MAX_GROUP_VALUES = 3
const PREVIEW_GROUP_VALUES = 2

function groupLabel(prefix, values) {
  const title = `${prefix}: ${values.join(', ')}`
  const label = values.length > MAX_GROUP_VALUES
    ? `${prefix}: ${values.slice(0, PREVIEW_GROUP_VALUES).join(', ')} +${values.length - PREVIEW_GROUP_VALUES}`
    : title
  return { label, title }
}

export function getGroupedFilters(selectedFilters) {
  const filters = getEffectiveFilters(selectedFilters)
  const groups = []
  if (filters.subjects.length) groups.push({ key: 'subjects', section: 'subjects', ...groupLabel('Subject', filters.subjects.map(formatSubjectLabel)), clear: () => ({ subjects: [] }) })
  if (filters.grade?.filter(Boolean).length) {
    const grades = filters.grade.filter(Boolean)
    const gradeLabel = grades.length > 2 ? `Grade: ${grades.length} selected` : `Grade: ${grades.map(formatGradeLabel).join(', ')}`
    groups.push({ key: 'grade', section: 'grade', label: gradeLabel, title: `Grade: ${grades.map(formatGradeLabel).join(', ')}`, clear: () => ({ grade: [] }) })
  }
  if (filters.teachingModes.length) groups.push({ key: 'mode', section: 'mode', ...groupLabel('Mode', filters.teachingModes.map(formatTeachingModeLabel)), clear: () => ({ teachingModes: [] }) })
  if (filters.location || filters.locationArea) groups.push({ key: 'location', section: 'location', label: `Location: ${[filters.locationArea, filters.location].filter(Boolean).join(', ')}`, clear: () => ({ location: '', locationArea: '' }) })
  if (filters.budgetMin || filters.budgetMax) {
    const min = formatBudgetValue(filters.budgetMin)
    const max = formatBudgetValue(filters.budgetMax)
    const budget = min && max ? `${min}–${max} ₫` : max ? `up to ${max} ₫` : `from ${min} ₫`
    groups.push({ key: 'budget', section: 'budget', label: `Budget: ${budget}`, clear: () => ({ budgetMin: '', budgetMax: '', budgetPreset: '' }) })
  }
  if (filters.scheduleDays.length) groups.push({ key: 'days', section: 'schedule', ...groupLabel('Days', filters.scheduleDays.map(formatDayLabel)), clear: () => ({ scheduleDays: [] }) })
  if (filters.scheduleTimes.length) groups.push({ key: 'times', section: 'schedule', ...groupLabel('Time', filters.scheduleTimes.map(formatTimeLabel)), clear: () => ({ scheduleTimes: [] }) })
  return groups
}
