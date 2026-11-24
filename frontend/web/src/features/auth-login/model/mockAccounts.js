import { CURRENCIES, DAYS_OF_WEEK, RATE_UNITS, ROLES, TEACHING_MODES, TUTOR_GRADE_IDS, LOCATIONS } from '@/shared/constants'

export const MOCK_ACCOUNT_KEY = 'tutornet.mock.active-account.v1'
// Written only by mockLogin. A real Identity JWT can never equal this value.
export const MOCK_ACCESS_TOKEN = 'mock-access-token'

const accounts = Object.freeze({
  learner: Object.freeze({
    id: 'demo-learner-001',
    identifier: 'learner@tutornet.demo',
    password: 'Demo@123456',
    name: 'Demo Learner',
    initials: 'DL',
    roles: [ROLES.LEARNER],
    tutorApplication: 'NONE',
  }),
  tutor: Object.freeze({
    id: 'demo-tutor-001',
    identifier: 'tutor@tutornet.demo',
    password: 'Demo@123456',
    name: 'Demo Tutor',
    initials: 'DT',
    roles: [ROLES.LEARNER, ROLES.TUTOR],
    tutorApplication: 'APPROVED',
    headline: 'Math and Physics Tutor · 5+ yrs exp',
    location: LOCATIONS.DA_NANG,
    subjects: ['math', 'physics'],
    grades: TUTOR_GRADE_IDS,
    teachingAreas: [LOCATIONS.DA_NANG],
    teachingModes: [TEACHING_MODES.ONLINE, TEACHING_MODES.OFFLINE, TEACHING_MODES.HYBRID],
    preferredTimes: [{ dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '17:00', endTime: '21:00' }],
    rating: 4.9,
    reviewCount: 18,
    isOpenForRequests: true,
    listedRate: { min: 180000, max: 240000, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION },
    tutorDraft: { fullName: 'Demo Tutor', location: LOCATIONS.DA_NANG, headline: 'Math and Physics Tutor · 5+ yrs exp', teachingMode: TEACHING_MODES.HYBRID },
  }),
})

export function getMockAccounts() {
  return Object.values(accounts)
}

export function getMockAccount(id) {
  return accounts[id] ?? null
}

export function getActiveMockAccountId() {
  if (typeof localStorage === 'undefined') return null
  return localStorage.getItem(MOCK_ACCOUNT_KEY)
}

export function setActiveMockAccount(id) {
  if (typeof localStorage === 'undefined' || !accounts[id]) return false
  localStorage.setItem(MOCK_ACCOUNT_KEY, id)
  return true
}

export function clearActiveMockAccount() {
  if (typeof localStorage === 'undefined') return
  localStorage.removeItem(MOCK_ACCOUNT_KEY)
}
