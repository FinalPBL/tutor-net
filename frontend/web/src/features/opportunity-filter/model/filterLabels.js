import { GRADES } from '@/shared/constants'
import { BUDGET_PRESETS, DAY_OPTIONS, SUBJECT_OPTIONS, TEACHING_MODE_FILTERS, TIME_OPTIONS } from '@/features/opportunity-filter/model/filterConfig'
import { formatBudgetInput } from '@/features/opportunity-filter/model/formatBudgetInput'

function labelFor(options, value) {
  return options.find(option => option.id === value)?.name ?? value
}

export const formatSubjectLabel = value => labelFor(SUBJECT_OPTIONS, value)
export const formatTeachingModeLabel = value => labelFor(TEACHING_MODE_FILTERS, value)
export const formatDayLabel = value => labelFor(DAY_OPTIONS, value)
export const formatTimeLabel = value => labelFor(TIME_OPTIONS, value)
export const formatBudgetPresetLabel = value => labelFor(BUDGET_PRESETS, value)
export const formatBudgetValue = value => {
  const amount = Number(value)
  const THOUSAND = 1000
  return amount >= THOUSAND ? `${amount / THOUSAND}k` : formatBudgetInput(value)
}
export const formatGradeLabel = value => GRADES.find(grade => grade.id === value)?.name.replace('Grade ', '') ?? value

export function formatGradeValues(grades) {
  const numericGrades = grades.filter(value => /^\d+$/.test(value)).map(Number).sort((a, b) => a - b)
  const ranges = []
  for (let index = 0; index < numericGrades.length;) {
    const start = numericGrades[index]
    let end = start
    while (numericGrades[index + 1] === end + 1) end = numericGrades[++index]
    ranges.push(start === end ? String(start) : `${start}–${end}`)
    index++
  }
  return [...ranges, ...grades.filter(value => !/^\d+$/.test(value)).map(formatGradeLabel)].join(', ')
}
