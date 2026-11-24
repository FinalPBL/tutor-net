import { useSyncExternalStore } from 'react'
import { isLoggedIn } from '@/entities/session'
import { ROLES } from '@/shared/constants'

// Local workspace for features whose Backend is not integrated yet (learner details and the
// tutor application draft: Profile Service / BE-012). It exists only for a signed-in real
// Identity session, is cleared on sign-in and sign-out, and never creates an account, a
// session, an email-verification state or a role. Nothing here is authentication.
export const ONBOARDING_STATUS = Object.freeze({
  REGISTERED_UNVERIFIED: 'REGISTERED_UNVERIFIED',
  EMAIL_VERIFIED: 'EMAIL_VERIFIED',
})
export const TUTOR_APPLICATION = Object.freeze({ NONE: 'NONE', DRAFT: 'DRAFT', SUBMITTED: 'SUBMITTED', APPROVED: 'APPROVED', REJECTED: 'REJECTED' })
const WORKSPACE_KEY = 'tutornet.ui-preview.authenticated-tutor.v1'
// Written by removed preview / demo-login flows; cleared so no stale demo state survives.
const OBSOLETE_KEYS = ['tutornet.ui-preview.onboarding.v2', 'tutornet.ui-preview.onboarding.v1', `${WORKSPACE_KEY}.learner`, `${WORKSPACE_KEY}.tutor`]
// The local workspace can draft, submit or be rejected; it can never be approved.
const WORKSPACE_APPLICATION_STATES = [TUTOR_APPLICATION.NONE, TUTOR_APPLICATION.DRAFT, TUTOR_APPLICATION.SUBMITTED, TUTOR_APPLICATION.REJECTED]
const signedIn = () => typeof localStorage !== 'undefined' && isLoggedIn()
const listeners = new Set()
const initialWorkspace = () => ({
  version: 2, email: '', status: ONBOARDING_STATUS.EMAIL_VERIFIED, role: ROLES.LEARNER, learnerProfileCompleted: false, tutorApplication: TUTOR_APPLICATION.NONE,
  personalProfile: cleanPersonal(), learnerProfile: null, tutorDraft: cleanTutor(), submittedAt: null, rejectionReason: '',
})
function readWorkspace() {
  try {
    const value = JSON.parse(sessionStorage.getItem(WORKSPACE_KEY))
    if (!value || value.version !== 2 || value.role !== ROLES.LEARNER || value.status !== ONBOARDING_STATUS.EMAIL_VERIFIED ||
      typeof value.learnerProfileCompleted !== 'boolean' || !WORKSPACE_APPLICATION_STATES.includes(value.tutorApplication)) return null
    return { ...initialWorkspace(), learnerProfileCompleted: value.learnerProfileCompleted, tutorApplication: value.tutorApplication,
      personalProfile: cleanPersonal(value.personalProfile), learnerProfile: cleanLearner(value.learnerProfile), tutorDraft: cleanTutor(value.tutorDraft),
      submittedAt: typeof value.submittedAt === 'string' && Number.isFinite(Date.parse(value.submittedAt)) ? value.submittedAt : null,
      rejectionReason: typeof value.rejectionReason === 'string' ? value.rejectionReason.slice(0, 500) : '' }
  } catch { return null }
}
let workspace = readWorkspace()
const currentState = () => (signedIn() ? workspace : null)
function setState(next) {
  if (!signedIn()) return false
  workspace = next
  try {
    if (next) sessionStorage.setItem(WORKSPACE_KEY, JSON.stringify(next))
    else sessionStorage.removeItem(WORKSPACE_KEY)
  } catch { /* Storage unavailable: the workspace continues in memory until refresh. */ }
  listeners.forEach(listener => listener())
  return true
}
export const getMockOnboarding = currentState
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const useMockOnboarding = () => useSyncExternalStore(subscribe, getMockOnboarding, () => null)
export const resetMockOnboarding = () => {
  workspace = null
  try { for (const key of [WORKSPACE_KEY, ...OBSOLETE_KEYS]) sessionStorage.removeItem(key) } catch { /* In-memory reset remains available. */ }
  listeners.forEach(listener => listener())
}
// Opens the local workspace for the current signed-in session. Signed-out visitors get none.
export function ensureMockWorkspace() {
  if (!signedIn()) return false
  if (workspace) return true
  return setState(initialWorkspace())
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
  return setState({ ...state, tutorApplication: TUTOR_APPLICATION.SUBMITTED, tutorDraft: cleanTutor(values ?? state.tutorDraft), submittedAt: new Date().toISOString(), rejectionReason: '' })
}

function stringFields(value, fields) { return Object.fromEntries(fields.map(key => [key, typeof value?.[key] === 'string' ? value[key].slice(0, 1000) : ''])) }
function cleanPersonal(value) {
  return { fullName: '', phone: '', location: '', bio: '', ...stringFields(value ?? {}, ['fullName', 'phone', 'location', 'bio']) }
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
// Development-only review simulation. Approval is not simulated: TUTOR can only come from
// Identity, so the local workspace can never grant or display Tutor status.
export function reviewMockTutorApplication(outcome) {
  const state = currentState()
  if (!import.meta.env.DEV || state?.tutorApplication !== TUTOR_APPLICATION.SUBMITTED || outcome !== TUTOR_APPLICATION.REJECTED) return false
  return setState({ ...state, tutorApplication: outcome, rejectionReason: 'Please clarify your teaching experience and add your education details before resubmitting.' })
}
