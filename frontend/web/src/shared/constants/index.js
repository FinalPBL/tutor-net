export const ROLES = Object.freeze({ LEARNER: 'learner', PARENT: 'parent', TUTOR: 'tutor' })
export const TEACHING_MODES = Object.freeze({ ONLINE: 'ONLINE', OFFLINE: 'OFFLINE', HYBRID: 'HYBRID' })
export const TEACHING_MODE_LABELS = Object.freeze({
  [TEACHING_MODES.ONLINE]: 'Online',
  [TEACHING_MODES.OFFLINE]: 'Offline',
  [TEACHING_MODES.HYBRID]: 'Hybrid',
})
export const OPPORTUNITY_STATUS = Object.freeze({ OPEN: 'OPEN', MATCHED: 'MATCHED', CLOSED: 'CLOSED' })
export const OFFER_STATUS = Object.freeze({ PENDING: 'PENDING', ACCEPTED: 'ACCEPTED', REJECTED: 'REJECTED', WITHDRAWN: 'WITHDRAWN' })
export const VERIFICATION_STATUS = Object.freeze({ PENDING: 'PENDING', VERIFIED: 'VERIFIED', REJECTED: 'REJECTED' })
export const FEED_ITEM_TYPES = Object.freeze({ SOCIAL_POST: 'SOCIAL_POST', TUTORING_OPPORTUNITY: 'TUTORING_OPPORTUNITY' })
export const POST_ACTION_LABELS = Object.freeze({ SAVE: 'Save', SEND: 'Share' })
export const SUBJECTS = [
  { id: 'math', code: 'MATH', name: 'Math' },
  { id: 'physics', code: 'PHYSICS', name: 'Physics' },
  { id: 'chemistry', code: 'CHEMISTRY', name: 'Chemistry' },
  { id: 'biology', code: 'BIOLOGY', name: 'Biology' },
  { id: 'english', code: 'ENGLISH', name: 'English' },
  { id: 'literature', code: 'LITERATURE', name: 'Literature' },
  { id: 'computer-science', code: 'COMPUTER_SCIENCE', name: 'Computer Science' },
]
const SCHOOL_GRADE_COUNT = 12
export const GRADES = [
  ...Array.from({ length: SCHOOL_GRADE_COUNT }, (_, index) => {
    const grade = index + 1
    return { id: String(grade), code: 'GRADE_' + grade, name: 'Grade ' + grade }
  }),
  { id: 'university', code: 'UNIVERSITY', name: 'University' },
  { id: 'working', code: 'WORKING', name: 'Working' },
]
export const TEACHING_MODE_OPTIONS = Object.values(TEACHING_MODES).map(value => ({ id: value, name: TEACHING_MODE_LABELS[value] }))
export const RATE_UNITS = Object.freeze({ SESSION: 'session', HOUR: 'hour' })
export const CURRENCIES = Object.freeze({ VND: 'VND' })
export const DAYS_OF_WEEK = Object.freeze({ MONDAY: 'MONDAY', TUESDAY: 'TUESDAY', WEDNESDAY: 'WEDNESDAY', THURSDAY: 'THURSDAY', FRIDAY: 'FRIDAY', SATURDAY: 'SATURDAY', SUNDAY: 'SUNDAY' })

export const LOCATIONS = Object.freeze({ DA_NANG: 'Da Nang' })
export const TUTOR_GRADE_IDS = Object.freeze(['6', '7', '8', '9'])
