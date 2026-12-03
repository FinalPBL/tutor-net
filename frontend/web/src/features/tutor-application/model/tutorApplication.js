import { getSessionRoles } from '@/entities/session'
import { refreshSession, tokenStore } from '@/shared/api'
import { ROLES } from '@/shared/constants'
import { rememberMode } from '@/features/account-mode/model/accountMode'

// Become a Tutor (BE-012, Profile + Identity). The application is the Tutor extension of the
// owner's profile: tutor.verificationStatus DRAFT → PENDING (submitted) → VERIFIED | REJECTED.
// VERIFIED makes Profile publish profile.tutor.verification.decided; Identity then grants TUTOR
// and the next token refresh carries it. Nothing here grants a role.
export const APPLICATION = Object.freeze({ NONE: 'NONE', DRAFT: 'DRAFT', PENDING: 'PENDING', VERIFIED: 'VERIFIED', REJECTED: 'REJECTED' })
export function applicationStatus(profile) {
  const status = profile?.tutor?.verificationStatus
  return Object.hasOwn(APPLICATION, status ?? '') ? status : APPLICATION.NONE
}
export const canEditApplication = status => [APPLICATION.NONE, APPLICATION.DRAFT, APPLICATION.REJECTED].includes(status)

// After approval Identity grants TUTOR from Kafka (usually within seconds). The page polls at
// TUTOR_GRANT_RETRY_MS (visible tab only) until the session's access token carries it.
export const TUTOR_GRANT_RETRY_MS = 3000
export const TUTOR_GRANT_MAX_TRIES = 20

// Refreshes the session (same sign-in, no logout) when the access token lacks TUTOR. It never
// changes the account mode. Answers 'granted' | 'pending' (not granted yet) | 'stale' (the
// session changed meanwhile).
export async function refreshTutorAccess() {
  const epoch = tokenStore.epoch
  if (!getSessionRoles().includes(ROLES.TUTOR)) await refreshSession()
  if (tokenStore.epoch !== epoch) return 'stale'
  return getSessionRoles().includes(ROLES.TUTOR) ? 'granted' : 'pending'
}

// The user's own choice to use Tutor mode; only when the session really has TUTOR.
export function switchToTutorMode(userId) {
  if (!userId || !getSessionRoles().includes(ROLES.TUTOR)) return false
  return rememberMode(userId, ROLES.TUTOR)
}
