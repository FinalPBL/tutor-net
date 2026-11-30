import { useSyncExternalStore } from 'react'
import { useMockOnboarding, TUTOR_APPLICATION } from '@/entities/onboarding'
import { getCurrentUser } from '@/entities/user'
import { isLoggedIn, useSessionRoles } from '@/entities/session'
import { useSessionUserId } from '@/entities/profile'
import { ROLES } from '@/shared/constants'

// Presentation preference only. Never write roles, credentials or application state.
let preference = null
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
const getPreference = () => preference

export function resolveAccountMode({ user, application = TUTOR_APPLICATION.NONE, source, preferredMode }) {
  if (source === 'sample') application = TUTOR_APPLICATION.NONE
  // Only a real Identity session ('authenticated') is a role source. Every other source,
  // including the removed preview / demo-account ones, is a plain Learner without switching.
  const trusted = source === 'authenticated'
  const roles = trusted ? (user.roles ?? []) : [ROLES.LEARNER]
  const tutor = roles.includes(ROLES.TUTOR)
  const isAuthorizedTutor = trusted && tutor
  const canSwitch = isAuthorizedTutor
  const mode = canSwitch && (preferredMode === ROLES.TUTOR || preferredMode == null) ? ROLES.TUTOR : ROLES.LEARNER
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
  const workspace = useMockOnboarding()
  const preferred = useSyncExternalStore(subscribe, getPreference, () => null)
  const sessionRoles = useSessionRoles()
  const sessionUserId = useSessionUserId()
  const authenticated = typeof localStorage !== 'undefined' && isLoggedIn()
  // A signed-in session is always a real Identity session: roles come only from the `roles` claim
  // of its access token (the same roles every service authorizes with). The local
  // tutor-application workspace never adds roles.
  const base = getCurrentUser()
  const user = authenticated ? { ...base, roles: [...sessionRoles] } : base
  const source = authenticated ? 'authenticated' : 'sample'
  // The mode preference is remembered per account (token subject), never shared between accounts.
  const identity = `${source}:${authenticated ? sessionUserId ?? 'unknown' : user.id}`
  const application = authenticated ? workspace?.tutorApplication ?? TUTOR_APPLICATION.NONE : TUTOR_APPLICATION.NONE
  const account = resolveAccountMode({ user, source, application,
    preferredMode: preferred?.identity === identity ? preferred.mode : null })
  return { ...account, localApplication: application !== TUTOR_APPLICATION.NONE, setMode(mode) {
    if (!account.canSwitch || ![ROLES.LEARNER, ROLES.TUTOR].includes(mode)) return false
    preference = { identity, mode }
    listeners.forEach(listener => listener())
    return true
  } }
}
