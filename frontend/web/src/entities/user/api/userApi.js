import { ROLES, VERIFICATION_STATUS, CURRENCIES, RATE_UNITS, LOCATIONS, TUTOR_GRADE_IDS, TEACHING_MODES, DAYS_OF_WEEK } from '@/shared/constants'
import { getActiveMockAccountId, getMockAccount, MOCK_ACCESS_TOKEN } from '@/features/auth-login/model/mockAccounts'
import { getMockOnboarding, TUTOR_APPLICATION } from '@/entities/onboarding'
import { isLoggedIn } from '@/entities/session'
import { tokenStore } from '@/shared/api'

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

// Safe placeholder for a real authenticated account until Profile Service integration
// (Phase 9). Carries no demo name, avatar, rating, tutor role or verified status; the
// shape matches CURRENT_USER so existing consumers render without null references.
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

// Demo accounts apply only to a session created by mockLogin (mock access token).
const isMockSession = () => tokenStore.access === MOCK_ACCESS_TOKEN

export const getCurrentUser = () => {
  const loggedIn = typeof localStorage !== 'undefined' && isLoggedIn()
  // Signed-out UI preview keeps the existing static sample user.
  if (!loggedIn) return CURRENT_USER
  const account = isMockSession() ? getMockAccount(getActiveMockAccountId()) : null
  // A real account never receives demo identity, roles or verification.
  if (!account) return INCOMPLETE_PROFILE_USER
  const onboarding = getMockOnboarding()
  const approved = onboarding?.tutorApplication === TUTOR_APPLICATION.APPROVED
  const tutor = onboarding?.tutorDraft ?? {}
  return {
    ...CURRENT_USER,
    ...account,
    ...(approved ? tutor : {}),
    roles: approved ? [ROLES.LEARNER, ROLES.TUTOR] : account.roles,
    verificationStatus: VERIFICATION_STATUS.VERIFIED,
  }
}
export const getSuggestedPeople = () => SUGGESTED_PEOPLE
