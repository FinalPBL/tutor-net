import { useSyncExternalStore } from 'react'
import { TUTOR_APPLICATION } from '@/entities/onboarding'
import { getCurrentUser } from '@/entities/user'
import { isLoggedIn } from '@/entities/session'
import { getSessionUserId, hasTutorAccessToken, useCurrentAccount, useMyProfile, useTutorToken } from '@/entities/profile/model/profileQueries'
import { ROLES } from '@/shared/constants'

// Presentation preference only. Never write roles, credentials or application state.
let preference = null
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
const getPreference = () => preference

function rememberMode(identity, mode) {
  preference = { identity, mode }
  listeners.forEach(listener => listener())
}

export function selectApprovedTutorMode(account) {
  if (account.userId !== getSessionUserId() || !account.roles?.includes('TUTOR') || !hasTutorAccessToken()) return false
  rememberMode("authenticated:" + account.userId, ROLES.TUTOR)
  return true
}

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
  const { profile } = useMyProfile()
  const preferred = useSyncExternalStore(subscribe, getPreference, () => null)
  const authenticated = typeof localStorage !== 'undefined' && isLoggedIn()
  // A signed-in session is always a real Identity session: roles come from the real user
  // only. The local tutor-application workspace never adds roles.
  const identityAccount = useCurrentAccount().data
  const tutorToken = useTutorToken()
  const fallbackUser = getCurrentUser()
  const user = authenticated && identityAccount
    ? {
        ...fallbackUser,
        id: identityAccount.userId,
        email: identityAccount.email,
        name: profile?.fullName || fallbackUser.name,
        roles: (identityAccount.roles ?? []).map(role => role.toLowerCase()).filter(role => role !== ROLES.TUTOR || tutorToken),
      }
    : authenticated ? { ...fallbackUser, roles: [ROLES.LEARNER] } : fallbackUser
  const source = authenticated ? 'authenticated' : import.meta.env?.MODE === 'test' ? 'sample' : 'unauthenticated'
  const identity = `${source}:${user.id}`
  const application = authenticated ? ({
    DRAFT: TUTOR_APPLICATION.DRAFT, PENDING: TUTOR_APPLICATION.SUBMITTED,
    VERIFIED: TUTOR_APPLICATION.APPROVED, REJECTED: TUTOR_APPLICATION.REJECTED,
  }[profile?.tutor?.verificationStatus] ?? TUTOR_APPLICATION.NONE) : TUTOR_APPLICATION.NONE
  const account = resolveAccountMode({ user, source, application,
    preferredMode: preferred?.identity === identity ? preferred.mode : null })
  return { ...account, setMode(mode) {
    if (!account.canSwitch || ![ROLES.LEARNER, ROLES.TUTOR].includes(mode)) return false
    rememberMode(identity, mode)
    return true
  } }
}
