import { useSyncExternalStore } from 'react'
import { isLoggedIn } from '@/entities/session'
import { ROLES } from '@/shared/constants'
import { getActiveMockAccountId, getMockAccount } from '@/features/auth-login/model/mockAccounts'

export const ONBOARDING_STATUS = Object.freeze({
  REGISTERED_UNVERIFIED: 'REGISTERED_UNVERIFIED',
  EMAIL_VERIFIED: 'EMAIL_VERIFIED',
})
export const TUTOR_APPLICATION = Object.freeze({ NONE: 'NONE', DRAFT: 'DRAFT', SUBMITTED: 'SUBMITTED', APPROVED: 'APPROVED', REJECTED: 'REJECTED' })
export const MOCK_ONBOARDING_KEY = 'tutornet.ui-preview.onboarding.v2'
const AUTH_DEMO_KEY = 'tutornet.ui-preview.authenticated-tutor.v1'
const signedIn = () => typeof localStorage !== 'undefined' && isLoggedIn()
const LEGACY_KEY = 'tutornet.ui-preview.onboarding.v1'
const listeners = new Set()
const validEmail = email => typeof email === 'string' && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(email)
const initialPreview = (email, status = ONBOARDING_STATUS.REGISTERED_UNVERIFIED) => ({
  version: 2, email, status, role: ROLES.LEARNER, learnerProfileCompleted: false, tutorApplication: TUTOR_APPLICATION.NONE,
  personalProfile: { fullName: 'Learner preview', phone: '', location: '', bio: '' }, learnerProfile: null, tutorDraft: cleanTutor(), submittedAt: null, rejectionReason: '',
})
function readPreview(key = MOCK_ONBOARDING_KEY) {
  try {
    const raw = sessionStorage.getItem(key)
    if (raw) {
      const value = JSON.parse(raw)
      if (!value || value.version !== 2 || !validEmail(value.email) || value.role !== ROLES.LEARNER ||
        !Object.values(ONBOARDING_STATUS).includes(value.status) || typeof value.learnerProfileCompleted !== 'boolean' ||
        !Object.values(TUTOR_APPLICATION).includes(value.tutorApplication)) return null
      if (value.status === ONBOARDING_STATUS.REGISTERED_UNVERIFIED && (value.learnerProfileCompleted || value.tutorApplication !== TUTOR_APPLICATION.NONE)) return null
      return { ...initialPreview(value.email, value.status), learnerProfileCompleted: value.learnerProfileCompleted, tutorApplication: value.tutorApplication,
        personalProfile: cleanPersonal(value.personalProfile), learnerProfile: cleanLearner(value.learnerProfile), tutorDraft: cleanTutor(value.tutorDraft),
        submittedAt: typeof value.submittedAt === 'string' && Number.isFinite(Date.parse(value.submittedAt)) ? value.submittedAt : null,
        rejectionReason: typeof value.rejectionReason === 'string' ? value.rejectionReason.slice(0, 500) : '' }
    }
    if (key !== MOCK_ONBOARDING_KEY) return null
    const old = JSON.parse(sessionStorage.getItem(LEGACY_KEY))
    if (!old || old.version !== 1 || !validEmail(old.email)) return null
    if (!['REGISTERED_UNVERIFIED', 'EMAIL_VERIFIED', 'ROLE_SELECTED', 'PROFILE_COMPLETED'].includes(old.status)) return null
    if (['ROLE_SELECTED', 'PROFILE_COMPLETED'].includes(old.status) ? ![ROLES.LEARNER, ROLES.TUTOR].includes(old.role) : old.role !== null) return null
    // Legacy role selection/profile completion never grants tutor status or profile completeness.
    const next = initialPreview(old.email, old.status === 'REGISTERED_UNVERIFIED' ? ONBOARDING_STATUS.REGISTERED_UNVERIFIED : ONBOARDING_STATUS.EMAIL_VERIFIED)
    sessionStorage.setItem(key, JSON.stringify(next))
    sessionStorage.removeItem(LEGACY_KEY)
    return next
  } catch { return null }
}
let previewState = readPreview()
const authenticatedKey = () => {
  const accountId = getActiveMockAccountId()
  return accountId ? `${AUTH_DEMO_KEY}.${accountId}` : AUTH_DEMO_KEY
}
const initialAuthenticatedState = () => {
  const account = getMockAccount(getActiveMockAccountId())
  if (!account) return null
  return {
    ...initialPreview(account.identifier, ONBOARDING_STATUS.EMAIL_VERIFIED),
    personalProfile: { fullName: account.name, phone: '', location: account.location ?? '', bio: '' },
    tutorApplication: account.tutorApplication,
    tutorDraft: account.tutorDraft ?? {},
  }
}
let authenticatedDemoState = readPreview(authenticatedKey()) ?? initialAuthenticatedState()
const currentState = () => signedIn() ? authenticatedDemoState : previewState
function setState(next) {
  const key = signedIn() ? authenticatedKey() : MOCK_ONBOARDING_KEY
  if (signedIn()) authenticatedDemoState = next
  else previewState = next
  try {
    if (next) sessionStorage.setItem(key, JSON.stringify(next))
    else sessionStorage.removeItem(key)
    sessionStorage.removeItem(LEGACY_KEY)
  } catch { /* Storage unavailable: preview continues in memory until refresh. */ }
  listeners.forEach(listener => listener())
  return true
}
export const getMockOnboarding = currentState
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const useMockOnboarding = () => useSyncExternalStore(subscribe, getMockOnboarding, () => null)
export const resetMockOnboarding = () => {
  previewState = null; authenticatedDemoState = null
  try { sessionStorage.removeItem(MOCK_ONBOARDING_KEY); sessionStorage.removeItem(AUTH_DEMO_KEY); sessionStorage.removeItem(`${AUTH_DEMO_KEY}.learner`); sessionStorage.removeItem(`${AUTH_DEMO_KEY}.tutor`); sessionStorage.removeItem(LEGACY_KEY) } catch { /* In-memory reset remains available. */ }
  listeners.forEach(listener => listener())
}
// A separate local sandbox, never seeded from or written to authenticated account data.
export function startAuthenticatedTutorDemo() {
  if (!signedIn() || authenticatedDemoState) return false
  const account = getMockAccount(getActiveMockAccountId())
  if (account) {
    return setState({ ...initialAuthenticatedState(), tutorApplication: account.tutorApplication })
  }
  return setState({ ...initialPreview('tutor-demo@example.invalid', ONBOARDING_STATUS.EMAIL_VERIFIED),
    personalProfile: cleanPersonal({ fullName: '' }), tutorApplication: TUTOR_APPLICATION.DRAFT })
}
export function activateAuthenticatedMockAccount() {
  if (!signedIn()) return false
  authenticatedDemoState = readPreview(authenticatedKey()) ?? initialAuthenticatedState()
  listeners.forEach(listener => listener())
  return Boolean(authenticatedDemoState)
}
export function registerMockAccount(email) {
  return validEmail(email) ? setState(initialPreview(email)) : false
}
export function verifyMockEmail() {
  const state = currentState()
  if (state?.status !== ONBOARDING_STATUS.REGISTERED_UNVERIFIED) return false
  return setState({ ...state, status: ONBOARDING_STATUS.EMAIL_VERIFIED })
}
export function completeMockLearnerProfile(values) {
  const state = currentState()
  if (state?.status !== ONBOARDING_STATUS.EMAIL_VERIFIED) return false
  return setState({ ...state, learnerProfileCompleted: true, learnerProfile: cleanLearner(values) })
}
export function startMockTutorApplication() {
  const state = currentState()
  if (state?.status !== ONBOARDING_STATUS.EMAIL_VERIFIED || state.tutorApplication !== TUTOR_APPLICATION.NONE) return false
  return setState({ ...state, tutorApplication: TUTOR_APPLICATION.DRAFT })
}
export function submitMockTutorApplication(values) {
  const state = currentState()
  if (state?.status !== ONBOARDING_STATUS.EMAIL_VERIFIED || state.tutorApplication !== TUTOR_APPLICATION.DRAFT) return false
  const tutorApplication = getActiveMockAccountId() === 'learner' ? TUTOR_APPLICATION.APPROVED : TUTOR_APPLICATION.SUBMITTED
  return setState({ ...state, tutorApplication, tutorDraft: cleanTutor(values ?? state.tutorDraft), submittedAt: new Date().toISOString(), rejectionReason: '' })
}

// Local demo persona, never an authenticated identity or a source of permissions.
export const MOCK_LEARNER_USER = Object.freeze({ id: 'ui-preview-learner', name: 'Learner preview', initials: 'LP', roles: [ROLES.LEARNER] })

function stringFields(value, fields) { return Object.fromEntries(fields.map(key => [key, typeof value?.[key] === 'string' ? value[key].slice(0, 1000) : ''])) }
function cleanPersonal(value) {
  return { fullName: 'Learner preview', phone: '', location: '', bio: '', ...stringFields(value ?? { fullName: 'Learner preview' }, ['fullName', 'phone', 'location', 'bio']) }
}
function cleanLearner(value) {
  if (!value || typeof value !== 'object') return null
  return { ...stringFields(value, ['grade', 'location', 'learningGoal']), interestedSubjects: Array.isArray(value.interestedSubjects) ? value.interestedSubjects.filter(item => typeof item === 'string').slice(0, 20) : [] }
}
export function cleanTutor(value = {}) {
  const result = stringFields(value, ['headline', 'bio', 'teachingMode', 'experienceYears', 'fullName', 'location', 'education', 'certifications', 'achievements', 'availability', 'hourlyRate'])
  for (const key of ['subjects', 'grades', 'teachingAreas']) result[key] = Array.isArray(value[key]) ? value[key].filter(item => typeof item === 'string').slice(0, 20) : []
  return result
}
export function saveMockPersonalProfile(values) {
  const state = currentState()
  if (state?.status !== ONBOARDING_STATUS.EMAIL_VERIFIED) return false
  const next = cleanPersonal(values)
  if (!next.fullName.trim() || next.fullName.length > 100 || (next.phone && !/^[+()\d\s-]{7,25}$/.test(next.phone)) || next.bio.length > 500 || next.location.length > 100) return false
  return setState({ ...state, personalProfile: next })
}
export function saveMockTutorDraft(values) {
  const state = currentState()
  if (state?.tutorApplication !== TUTOR_APPLICATION.DRAFT) return false
  return setState({ ...state, tutorDraft: cleanTutor(values) })
}
export function reopenMockTutorApplication() {
  const state = currentState()
  if (state?.tutorApplication !== TUTOR_APPLICATION.REJECTED) return false
  return setState({ ...state, tutorApplication: TUTOR_APPLICATION.DRAFT })
}
export function reviewMockTutorApplication(outcome) {
  const state = currentState()
  if (!import.meta.env.DEV || state?.tutorApplication !== TUTOR_APPLICATION.SUBMITTED || ![TUTOR_APPLICATION.APPROVED, TUTOR_APPLICATION.REJECTED].includes(outcome)) return false
  return setState({ ...state, tutorApplication: outcome, rejectionReason: outcome === TUTOR_APPLICATION.REJECTED ? 'Please clarify your teaching experience and add your education details before resubmitting.' : '' })
}
export function getMockProfileUser(snapshot = currentState()) {
  if (!snapshot) return MOCK_LEARNER_USER
  const name = snapshot.personalProfile.fullName || 'Learner preview'
  return { ...MOCK_LEARNER_USER, id: `ui-preview:${snapshot.email}`, name, initials: name.split(/\s+/).filter(Boolean).slice(0, 2).map(part => part[0]).join('').toUpperCase(), email: snapshot.email,
    roles: snapshot.tutorApplication === TUTOR_APPLICATION.APPROVED ? [ROLES.LEARNER, ROLES.TUTOR] : [ROLES.LEARNER] }
}

export function getMockLearnerUser(snapshot = currentState()) { return { ...getMockProfileUser(snapshot), roles: [ROLES.LEARNER] } }
