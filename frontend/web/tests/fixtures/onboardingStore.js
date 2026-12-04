import { useSyncExternalStore } from 'react'
import { isLoggedIn } from '@/entities/session'
import { ROLES } from '@/shared/constants'

// Local workspace for the tutor application draft only (no self-service TUTOR path: BE-012).
// Learner and personal details live in the Profile Service (entities/profile), not here.
// It exists only for a signed-in real Identity session, is cleared on sign-in and sign-out,
// and never creates an account, a session, an email-verification state or a role.
// Nothing here is authentication.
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
// v3 dropped the local learner/personal profile (v2 workspaces are ignored and cleared).
const WORKSPACE_VERSION = 3
const initialWorkspace = () => ({
  version: WORKSPACE_VERSION, email: '', status: ONBOARDING_STATUS.EMAIL_VERIFIED, role: ROLES.LEARNER, tutorApplication: TUTOR_APPLICATION.NONE,
  tutorDraft: cleanTutor(), submittedAt: null, rejectionReason: '',
})
function readWorkspace() {
  try {
    const value = JSON.parse(sessionStorage.getItem(WORKSPACE_KEY))
    if (!value || value.version !== WORKSPACE_VERSION || value.role !== ROLES.LEARNER || value.status !== ONBOARDING_STATUS.EMAIL_VERIFIED ||
      !WORKSPACE_APPLICATION_STATES.includes(value.tutorApplication)) return null
    return { ...initialWorkspace(), tutorApplication: value.tutorApplication, tutorDraft: cleanTutor(value.tutorDraft),
      submittedAt: typeof value.submittedAt === 'string' && Number.isFinite(Date.parse(value.submittedAt)) ? value.submittedAt : null,
      rejectionReason: typeof value.rejectionReason === 'string' ? value.rejectionReason.slice(0, 500) : '' }
  } catch { return null }
}
const isTestEnvironment = () => import.meta.env?.MODE === 'test'
let workspace = isTestEnvironment() ? readWorkspace() : null
const currentState = () => (signedIn() ? workspace : null)
function setState(next) {
  if (!isTestEnvironment() || !signedIn()) return false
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
  if (!isTestEnvironment() || !signedIn()) return false
  if (workspace) return true
  return setState(initialWorkspace())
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
export function cleanTutor(value = {}) {
  const result = stringFields(value, ['headline', 'bio', 'teachingMode', 'experienceYears', 'fullName', 'location', 'education', 'certifications', 'achievements', 'availability', 'hourlyRate'])
  for (const key of ['subjects', 'grades', 'teachingAreas']) result[key] = Array.isArray(value[key]) ? value[key].filter(item => typeof item === 'string').slice(0, 20) : []
  return result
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
  if (!isTestEnvironment() || !import.meta.env.DEV || state?.tutorApplication !== TUTOR_APPLICATION.SUBMITTED || outcome !== TUTOR_APPLICATION.REJECTED) return false
  return setState({ ...state, tutorApplication: outcome, rejectionReason: 'Please clarify your teaching experience and add your education details before resubmitting.' })
}

