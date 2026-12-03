import { DAYS_OF_WEEK, SUBJECTS, TEACHING_MODE_OPTIONS } from '@/shared/constants'

export const SUBJECT_OPTIONS = SUBJECTS
export const TEACHING_MODE_FILTERS = TEACHING_MODE_OPTIONS
export const DAY_OPTIONS = [
  { id: DAYS_OF_WEEK.MONDAY, name: 'Mon' },
  { id: DAYS_OF_WEEK.TUESDAY, name: 'Tue' },
  { id: DAYS_OF_WEEK.WEDNESDAY, name: 'Wed' },
  { id: DAYS_OF_WEEK.THURSDAY, name: 'Thu' },
  { id: DAYS_OF_WEEK.FRIDAY, name: 'Fri' },
  { id: DAYS_OF_WEEK.SATURDAY, name: 'Sat' },
  { id: DAYS_OF_WEEK.SUNDAY, name: 'Sun' },
]
export const TIME_OPTIONS = [
  { id: 'Morning', name: 'Morning' },
  { id: 'Afternoon', name: 'Afternoon' },
  { id: 'Evening', name: 'Evening' },
]
export const LOCATION_OPTIONS = ['Hai Chau', 'Thanh Khe', 'Son Tra', 'Ngu Hanh Son', 'Lien Chieu', 'Cam Le', 'Hoa Vang']
export const BUDGET_PRESETS = [
  { id: 'under-150', label: 'Under 150k', min: '', max: '150000' },
  { id: '150-200', label: '150k–200k', min: '150000', max: '200000' },
  { id: 'over-200', label: 'Over 200k', min: '200000', max: '' },
]

export const FILTER_GROUPS = Object.freeze([
  { id: 'primary', label: '', defaultOpen: true },
  { id: 'secondary', label: 'More filters', defaultOpen: false },
])

export const FILTER_SECTIONS = Object.freeze([
  { id: 'subjects', title: 'Subject', group: 'primary', countKey: 'subjects', defaultOpen: true },
  { id: 'grade', title: 'Grade', group: 'primary', countKey: 'grade', defaultOpen: true },
  { id: 'mode', title: 'Teaching mode', group: 'primary', countKey: 'mode', defaultOpen: true },
  { id: 'budget', title: 'Budget', group: 'primary', countKey: 'budget', defaultOpen: true },
  { id: 'location', title: 'Location', group: 'secondary', countKey: 'location', defaultOpen: false },
  { id: 'schedule', title: 'Schedule', group: 'secondary', countKey: 'schedule', defaultOpen: false },
])
