import { ROLES, VERIFICATION_STATUS, CURRENCIES, RATE_UNITS, LOCATIONS, TUTOR_GRADE_IDS, TEACHING_MODES, DAYS_OF_WEEK } from '@/shared/constants'
import { isLoggedIn } from '@/entities/session'
import { useSessionUserId } from '@/entities/profile/model/profileQueries'

const CURRENT_USER = {
  id: 'u-1', name: 'Quang Huy Nguyen', initials: 'QH', headline: 'Tutor Grade 6-9 · 2+ yrs exp',
  location: LOCATIONS.DA_NANG, subjects: ['math', 'physics'], roles: [ROLES.TUTOR],
  verificationStatus: VERIFICATION_STATUS.VERIFIED, grades: TUTOR_GRADE_IDS,
  teachingAreas: [LOCATIONS.DA_NANG], teachingModes: [TEACHING_MODES.ONLINE, TEACHING_MODES.OFFLINE], preferredTimes: [
    { dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '17:00', endTime: '21:00' },
    { dayOfWeek: DAYS_OF_WEEK.WEDNESDAY, startTime: '17:00', endTime: '21:00' },
    { dayOfWeek: DAYS_OF_WEEK.FRIDAY, startTime: '17:00', endTime: '21:00' },
  ],
  rating: 4.9, reviewCount: 32, isOpenForRequests: true,
  listedRate: { min: 150000, max: 200000, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
  applicationsCount: 3, connectionsCount: 8, unreadMessages: 4,
}

const SUGGESTED_PEOPLE = [
  { role: 'Parent', location: LOCATIONS.DA_NANG, id: 'p-1', name: 'Ba Khang Huynh', initials: 'BK', subtitle: 'Parent · Same school' },
  { role: 'Student', location: LOCATIONS.DA_NANG, id: 'p-2', name: 'Gia Han Trinh', initials: 'GH', subtitle: `Student · ${LOCATIONS.DA_NANG}` },
]

// Safe placeholder for a real authenticated account: carries no demo name, avatar, rating,
// tutor role or verified status. Pages overlay the real Profile (entities/profile) where it
// is integrated; the shape matches CURRENT_USER so other consumers render safely.
export const INCOMPLETE_PROFILE_USER = {
  id: 'me',
  name: 'TutorNET member',
  initials: 'TN',
  headline: '',
  location: '',
  subjects: [],
  roles: [ROLES.LEARNER],
  verificationStatus: VERIFICATION_STATUS.PENDING,
  grades: [],
  teachingAreas: [],
  teachingModes: [],
  preferredTimes: [],
  rating: null,
  reviewCount: 0,
  isOpenForRequests: false,
  listedRate: null,
  applicationsCount: 0,
  connectionsCount: 0,
  unreadMessages: 0,
  profileStatus: 'INCOMPLETE',
}

export const getCurrentUser = () => {
  const loggedIn = typeof localStorage !== 'undefined' && isLoggedIn()
  // The sample identity is retained only for isolated test rendering; production
  // sessions use the real Identity/Profile path below.
  if (!loggedIn) return import.meta.env?.MODE === 'test' ? CURRENT_USER : INCOMPLETE_PROFILE_USER
  // Every signed-in session is a real Identity session: never demo identity, roles,
  // verification or tutor status (Profile Service not integrated yet).
  return INCOMPLETE_PROFILE_USER
}
export const getSuggestedPeople = () => SUGGESTED_PEOPLE

export function useInboxActorId() {
  const userId = useSessionUserId()
  if (import.meta.env?.MODE === 'test' && !isLoggedIn()) return CURRENT_USER.id
  return userId
}
