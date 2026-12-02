import { useSyncExternalStore } from 'react'
import { getCurrentUser } from '@/entities/user'
import { isLoggedIn, useSessionRoles } from '@/entities/session'
import { useSessionUserId } from '@/entities/profile'
import { ROLES } from '@/shared/constants'

// Learner/Tutor mode is a presentation preference only. It never grants, stores or implies a role:
// Tutor mode is offered only when the access token itself carries TUTOR, and every Backend call is
// still authorized by the token. The preference is remembered per account (token subject) so a
// reload keeps the chosen mode, and one account never inherits another's choice.
export const ACCOUNT_MODE_KEY = 'tutornet.account-mode.v1'
const MAX_REMEMBERED_ACCOUNTS = 20
const MODES = [ROLES.LEARNER, ROLES.TUTOR]

const listeners = new Set()
// Used only when storage is unavailable (private mode, disabled storage): the choice then lasts
// until the page is reloaded.
const memory = new Map()
let memoryVersion = 0
const notify = () => listeners.forEach(listener => listener())

function readStored() {
  try { return typeof localStorage === 'undefined' ? null : localStorage.getItem(ACCOUNT_MODE_KEY) } catch { return null }
}
function parsePreferences(raw) {
  try {
    const value = JSON.parse(raw)
    return value && typeof value === 'object' && !Array.isArray(value) ? value : {}
  } catch { return {} }
}
// A primitive snapshot keeps useSyncExternalStore stable between renders.
const getSnapshot = () => `${memoryVersion}|${readStored() ?? ''}`
const onStorage = event => { if (event.key === ACCOUNT_MODE_KEY || event.key === null) notify() }
function subscribe(listener) {
  listeners.add(listener)
  if (listeners.size === 1 && typeof window !== 'undefined') window.addEventListener?.('storage', onStorage)
  return () => {
    listeners.delete(listener)
    if (listeners.size === 0 && typeof window !== 'undefined') window.removeEventListener?.('storage', onStorage)
  }
}

export function getRememberedMode(accountId) {
  if (!accountId) return null
  const mode = memory.get(accountId) ?? parsePreferences(readStored())[accountId]
  return MODES.includes(mode) ? mode : null
}

export function rememberMode(accountId, mode) {
  if (!accountId || !MODES.includes(mode)) return false
  try {
    const all = parsePreferences(readStored())
    delete all[accountId]
    all[accountId] = mode // re-inserted last: most recently used
    const ids = Object.keys(all)
    for (const old of ids.slice(0, Math.max(0, ids.length - MAX_REMEMBERED_ACCOUNTS))) delete all[old]
    localStorage.setItem(ACCOUNT_MODE_KEY, JSON.stringify(all))
    memory.delete(accountId)
  } catch {
    memory.set(accountId, mode)
    memoryVersion += 1
  }
  notify()
  return true
}

export function resolveAccountMode({ user, source, preferredMode }) {
  // Only a real Identity session ('authenticated') is a role source. Every other source,
  // including the removed preview / demo-account ones, is a plain Learner without switching.
  const trusted = source === 'authenticated'
  const roles = trusted ? (user.roles ?? []) : [ROLES.LEARNER]
  const tutor = roles.includes(ROLES.TUTOR)
  const learner = roles.includes(ROLES.LEARNER)
  const isAuthorizedTutor = trusted && tutor
  // Switching needs both roles. A TUTOR-only account has no Learner mode (its Learner calls would
  // be refused), so it always uses Tutor mode.
  const canSwitch = isAuthorizedTutor && learner
  const tutorOnly = isAuthorizedTutor && !learner
  // Learner mode is the default, also for accounts holding both roles; Tutor mode only when the
  // session really has TUTOR and the user chose it (or TUTOR is the only role).
  const mode = tutorOnly || (canSwitch && preferredMode === ROLES.TUTOR) ? ROLES.TUTOR : ROLES.LEARNER
  // Tutor registration has no Backend yet (BE-012): the entry point stays, nothing is tracked.
  const applicationLabel = tutor ? null : 'Become a Tutor'
  return { isAuthorizedTutor, user: { ...user, roles }, source, canSwitch, mode, applicationLabel }
}

export function useAccountMode() {
  useSyncExternalStore(subscribe, getSnapshot, () => '')
  const sessionRoles = useSessionRoles()
  const sessionUserId = useSessionUserId()
  const authenticated = typeof localStorage !== 'undefined' && isLoggedIn()
  // A signed-in session is always a real Identity session: roles come only from the `roles` claim
  // of its access token (the same roles every service authorizes with).
  const base = getCurrentUser()
  const user = authenticated ? { ...base, roles: [...sessionRoles] } : base
  const source = authenticated ? 'authenticated' : 'sample'
  const accountId = authenticated ? sessionUserId ?? null : null
  const account = resolveAccountMode({ user, source, preferredMode: getRememberedMode(accountId) })
  return { ...account, setMode(mode) {
    if (!account.canSwitch || !MODES.includes(mode) || !accountId) return false
    return rememberMode(accountId, mode)
  } }
}
