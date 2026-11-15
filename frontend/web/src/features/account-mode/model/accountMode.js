import { useSyncExternalStore } from 'react'
import { useMockOnboarding, getMockProfileUser, ONBOARDING_STATUS, TUTOR_APPLICATION } from '@/entities/onboarding'
import { getCurrentUser } from '@/entities/user'
import { isLoggedIn } from '@/entities/session'
import { ROLES } from '@/shared/constants'
import { getActiveMockAccountId } from '@/features/auth-login/model/mockAccounts'

// Presentation preference only. Never write roles, credentials or application state.
let preference = null
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
const getPreference = () => preference

export function resolveAccountMode({ user, application = TUTOR_APPLICATION.NONE, source, preferredMode }) {
  if (source === 'sample') application = TUTOR_APPLICATION.NONE
  const trusted = source === 'authenticated' || source === 'authenticated-account'
  const demo = source === 'preview'
  const roles = trusted || demo ? (user.roles ?? []) : [ROLES.LEARNER]
  const tutor = roles.includes(ROLES.TUTOR)
  // The static signed-in sample is not an authorization source.
  const isAuthorizedTutor = trusted && tutor
  const canSwitch = isAuthorizedTutor || (demo && tutor && application === TUTOR_APPLICATION.APPROVED)
  const mode = canSwitch && preferredMode === ROLES.TUTOR ? ROLES.TUTOR : ROLES.LEARNER
  const applicationLabel = tutor ? null : {
    NONE: 'Become a Tutor', DRAFT: 'Continue Tutor Registration',
    SUBMITTED: 'Application Pending', UNDER_REVIEW: 'Application Pending',
    APPROVED: 'View Application Details', REJECTED: 'View Application Feedback',
  }[application] ?? null
  const applicationStatus = { NONE: 'Not Applied', DRAFT: 'Draft', SUBMITTED: 'Under Review',
    UNDER_REVIEW: 'Under Review', APPROVED: 'Approved', REJECTED: 'Rejected' }[application] ?? 'Status unavailable'
  return { isAuthorizedTutor, applicationStatus, user: { ...user, roles }, source, application, canSwitch, mode, applicationLabel }
}

export function useAccountMode() {
  const preview = useMockOnboarding()
  const preferred = useSyncExternalStore(subscribe, getPreference, () => null)
  const authenticated = typeof localStorage !== 'undefined' && isLoggedIn()
  const isPreview = !authenticated && preview?.status === ONBOARDING_STATUS.EMAIL_VERIFIED
  const baseUser = isPreview ? getMockProfileUser(preview) : getCurrentUser()
  const source = isPreview ? 'preview' : authenticated && getActiveMockAccountId() ? 'authenticated-account' : 'sample'
  const user = source === 'authenticated-account' && preview?.tutorApplication === TUTOR_APPLICATION.APPROVED
    ? { ...baseUser, roles: [ROLES.LEARNER, ROLES.TUTOR] }
    : baseUser
  const identity = `${source}:${user.id}`
  const account = resolveAccountMode({ user, source,
    application: (isPreview || source === 'authenticated-account') ? preview.tutorApplication : TUTOR_APPLICATION.NONE,
    preferredMode: preferred?.identity === identity ? preferred.mode : null })
  return { ...account, setMode(mode) {
    if (!account.canSwitch || ![ROLES.LEARNER, ROLES.TUTOR].includes(mode)) return false
    preference = { identity, mode }
    listeners.forEach(listener => listener())
    return true
  } }
}
