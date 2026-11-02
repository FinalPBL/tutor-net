import { ROLES, VERIFICATION_STATUS, CURRENCIES, RATE_UNITS, LOCATIONS, TUTOR_GRADE_IDS, TEACHING_MODES, DAYS_OF_WEEK } from '@/shared/constants'
const CURRENT_USER = {
  id: 'u-1',
  name: 'Quang Huy Nguyen',
  initials: 'QH',
  headline: 'Tutor Grade 6-9 · 2+ yrs exp',
  location: LOCATIONS.DA_NANG,
  subjects: ['math', 'physics'],
  roles: [ROLES.TUTOR],
  verificationStatus: VERIFICATION_STATUS.VERIFIED,
  grades: TUTOR_GRADE_IDS,
  teachingAreas: [LOCATIONS.DA_NANG],
  teachingModes: [TEACHING_MODES.ONLINE, TEACHING_MODES.OFFLINE],
  preferredTimes: [
    { dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '17:00', endTime: '21:00' },
    { dayOfWeek: DAYS_OF_WEEK.WEDNESDAY, startTime: '17:00', endTime: '21:00' },
    { dayOfWeek: DAYS_OF_WEEK.FRIDAY, startTime: '17:00', endTime: '21:00' },
  ],
  rating: 4.9,
  reviewCount: 32,
  isOpenForRequests: true,
  listedRate: { min: 150000, max: 200000, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
  applicationsCount: 3,
  connectionsCount: 8,
  unreadMessages: 4,
}

const SUGGESTED_PEOPLE = [
  { role: 'Parent', location: LOCATIONS.DA_NANG, id: 'p-1', name: 'Ba Khang Huynh', initials: 'BK', subtitle: 'Parent · Same school' },
  { role: 'Student', location: LOCATIONS.DA_NANG, id: 'p-2', name: 'Gia Han Trinh', initials: 'GH', subtitle: `Student · ${LOCATIONS.DA_NANG}` },
]

export const getCurrentUser = () => CURRENT_USER
export const getSuggestedPeople = () => SUGGESTED_PEOPLE
