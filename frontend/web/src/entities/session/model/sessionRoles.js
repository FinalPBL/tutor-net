import { useSyncExternalStore } from 'react'
import { tokenStore } from '@/shared/api'
import { ROLES } from '@/shared/constants'

// Roles of the signed-in account, from the `roles` claim of the Identity-issued access token
// (Identity puts the same roles in the token it uses to authorize every service). Used only to
// decide what the UI offers; the Backend still authorizes every request with the token itself.
// Never taken from a mock account, a local preference or any other storage key.
const TOKEN_ROLES = Object.freeze({ LEARNER: ROLES.LEARNER, TUTOR: ROLES.TUTOR })
const NONE = Object.freeze([])

export function rolesFromToken(token) {
  if (typeof token !== 'string') return NONE
  const part = token.split('.')[1]
  if (!part) return NONE
  try {
    const json = JSON.parse(atob(part.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(part.length / 4) * 4, '=')))
    if (!Array.isArray(json.roles)) return NONE
    return Object.freeze([...new Set(json.roles.map(role => TOKEN_ROLES[role]).filter(Boolean))])
  } catch {
    return NONE
  }
}

let cachedToken
let cachedRoles = NONE
export function getSessionRoles() {
  const token = tokenStore.access
  if (token !== cachedToken) {
    cachedToken = token
    cachedRoles = rolesFromToken(token)
  }
  return cachedRoles
}

const subscribe = listener => tokenStore.subscribe(listener)
export const useSessionRoles = () => useSyncExternalStore(subscribe, getSessionRoles, getSessionRoles)
export const hasLearnerRole = roles => roles.includes(ROLES.LEARNER)

// ADMIN is read separately: it is not an account mode (LEARNER/TUTOR) and never changes what the
// learner or tutor screens offer. It only opens the admin dashboard UI; every admin endpoint is
// still authorized by its service from the token (Identity also checks delegated permissions).
export function isAdminToken(token) {
  if (typeof token !== 'string') return false
  const part = token.split('.')[1]
  if (!part) return false
  try {
    const json = JSON.parse(atob(part.replace(/-/g, '+').replace(/_/g, '/').padEnd(Math.ceil(part.length / 4) * 4, '=')))
    return Array.isArray(json.roles) && json.roles.includes('ADMIN')
  } catch {
    return false
  }
}
// The signed-in session is an administrator: it uses the admin workspace only.
export const isAdminSession = () => isAdminToken(tokenStore.access)
const getIsAdmin = isAdminSession
export const useIsAdmin = () => useSyncExternalStore(subscribe, getIsAdmin, getIsAdmin)
