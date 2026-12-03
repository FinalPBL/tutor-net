import { GRADES } from '@/shared/constants'
import { BUDGET_PRESETS, DAY_OPTIONS, SUBJECT_OPTIONS, TEACHING_MODE_FILTERS, TIME_OPTIONS } from '@/features/opportunity-filter/model/filterConfig'

const GROUP_OPTIONS = Object.freeze({
  subjects: SUBJECT_OPTIONS, grade: GRADES, teachingModes: TEACHING_MODE_FILTERS,
  scheduleDays: DAY_OPTIONS, scheduleTimes: TIME_OPTIONS,
})

export function getEffectiveFilters(filters) {
  const effective = { ...filters }
  for (const [key, options] of Object.entries(GROUP_OPTIONS)) {
    const selected = new Set(Array.isArray(filters[key]) ? filters[key] : filters[key] ? [filters[key]] : [])
    effective[key] = options.every(option => selected.has(option.id))
      ? [] : options.filter(option => selected.has(option.id)).map(option => option.id)
  }
  return effective
}

export function getBudgetPreset(filters) {
  return BUDGET_PRESETS.find(preset =>
    String(preset.min) === String(filters.budgetMin ?? '')
    && String(preset.max) === String(filters.budgetMax ?? ''))?.id ?? ''
}

export function updateBudgetRange(filters, key, value) {
  const next = { ...filters, [key]: value }
  return { ...next, budgetPreset: getBudgetPreset(next) }
}

export function toggleBudgetPreset(filters, preset) {
  const range = getBudgetPreset(filters) === preset.id
    ? { budgetMin: '', budgetMax: '' } : { budgetMin: preset.min, budgetMax: preset.max }
  const next = { ...filters, ...range }
  return { ...next, budgetPreset: getBudgetPreset(next) }
}

export function getSectionFilterCounts(filters) {
  const effective = getEffectiveFilters(filters)
  return {
    subjects: effective.subjects.length,
    grade: effective.grade.length,
    mode: effective.teachingModes.length,
    location: filters.location || filters.locationArea ? 1 : 0,
    budget: filters.budgetMin || filters.budgetMax ? 1 : 0,
    schedule: effective.scheduleDays.length + effective.scheduleTimes.length,
  }
}
