import axios from 'axios'
import { ROUTES } from '@/shared/config'
import { joinApiUrl, resolveApiBaseUrl } from '@/shared/config/apiConfig'
import { CLIENT_TELEMETRY_ENABLED, createClientTelemetry } from '@/shared/observability/clientTelemetry'

// Canonical refresh path: Identity maps both /refresh and /token/refresh; the API Gateway
// only exposes /token/refresh publicly, so this path works direct and through the Gateway.
export const REFRESH_PATH = '/api/v1/auth/token/refresh'

// Unauthenticated Identity endpoints. A 401 from these is a real answer (wrong password,
// invalid token…), never a reason to refresh, and they are sent without a bearer token.
const AUTH_ENDPOINT_PATTERN = /^\/api\/v1\/auth\/(login|register|google|refresh|token\/refresh|logout|verification\/|email-verifications\/|password\/reset\/|password-reset)/

// Session epoch: bumped when a session starts (login) or ends (logout/clear); refresh
// rotation keeps it. A refresh or request that began in an older epoch must not write
// tokens or be retried (no resurrection after logout, no overwrite of a newer account's
// session). In-memory per tab; cross-tab safety also compares the stored refresh token.
let sessionEpoch = 0
const hasStorage = () => typeof localStorage !== 'undefined'
function writeTokens(access, refresh) {
  if (!hasStorage()) return
  localStorage.setItem('access_token', access)
  if (refresh) localStorage.setItem('refresh_token', refresh)
}

// Session-change listeners (login, logout, forced clear, and another tab changing the stored
// access token). User-scoped caches subscribe so one account never sees another's data.
const sessionListeners = new Set()
// Listeners receive the cause: 'set' (sign-in), 'clear' (sign-out) or 'storage' (another tab;
// a refresh rotation there also lands here, so listeners compare the token subject).
const notifySessionChange = cause => sessionListeners.forEach(listener => listener(cause))
if (typeof window !== 'undefined' && typeof window.addEventListener === 'function') {
  window.addEventListener('storage', event => {
    if (event.key === 'access_token' || event.key === null) notifySessionChange('storage')
  })
}

export const tokenStore = {
  get access() { return hasStorage() ? localStorage.getItem('access_token') : null },
  get refresh() { return hasStorage() ? localStorage.getItem('refresh_token') : null },
  get epoch() { return sessionEpoch },
  subscribe(listener) {
    sessionListeners.add(listener)
    return () => sessionListeners.delete(listener)
  },
  set(access, refresh) {
    sessionEpoch += 1
    writeTokens(access, refresh)
    notifySessionChange('set')
  },
  // Same session, rotated tokens (refresh). Does not change the epoch.
  // Listeners hear 'rotate': roles read from the token (e.g. TUTOR granted after Become a Tutor)
  // update at once; user-scoped caches keep their data because the subject is the same.
  rotate(access, refresh) {
    writeTokens(access, refresh)
    notifySessionChange('rotate')
  },
  clear() {
    sessionEpoch += 1
    if (hasStorage()) {
      localStorage.removeItem('access_token')
      localStorage.removeItem('refresh_token')
    }
    notifySessionChange('clear')
  },
}

// Single Base URL for every service call (see shared/config/apiConfig.js).
export const API_BASE_URL = resolveApiBaseUrl()

export const api = axios.create({
  baseURL: API_BASE_URL,
})

export const clientTelemetry = createClientTelemetry({
  enabled: CLIENT_TELEMETRY_ENABLED,
  sendBatch: payload => api.post('/api/v1/client-logs/batch', payload, { __clientTelemetry: true }),
})

function requestPath(config) {
  const url = config?.url
  if (typeof url !== 'string') return ''
  try { return new URL(url, 'http://relative.invalid').pathname } catch { return url.split(/[?#]/)[0] }
}

export function isAuthEndpoint(config) {
  return AUTH_ENDPOINT_PATTERN.test(requestPath(config))
}

export function shouldRefreshAfterUnauthorized(error, store = tokenStore) {
  const original = error?.config
  return error?.response?.status === 401
    && Boolean(original)
    && !original?.__clientTelemetry
    && !original?._retry
    && !isAuthEndpoint(original)
    && Boolean(store.refresh)
}

api.interceptors.request.use((config) => {
  config.__sessionEpoch = tokenStore.epoch
  if (tokenStore.access && !isAuthEndpoint(config)) {
    config.headers.Authorization = `Bearer ${tokenStore.access}`
  }
  return clientTelemetry.observeRequest(config)
})

class StaleSessionError extends Error {
  constructor() { super('Session changed while refreshing'); this.name = 'StaleSessionError' }
}

let refreshing = null

// Cross-tab: Identity rotates the refresh token on every use and treats a second use of the same
// token as theft (the whole session family is revoked). Tabs share the stored tokens, so only one
// tab may refresh at a time: the Web Locks API serialises refreshes across this origin, and inside
// the lock the stored token is read again. When another tab has already rotated it, this tab adopts
// the rotated tokens instead of sending the consumed one. Rotation and reuse detection are not
// weakened: a consumed token is never sent on purpose. Without Web Locks the per-tab single-flight
// below still applies.
export const REFRESH_LOCK_NAME = 'tutornet:auth-refresh'
function withRefreshLock(task) {
  const locks = typeof navigator !== 'undefined' ? navigator.locks : undefined
  return typeof locks?.request === 'function' ? locks.request(REFRESH_LOCK_NAME, task) : task()
}

function refreshFailure(cause, epoch) {
  const failure = new Error('Refresh failed', { cause })
  failure.refreshFailure = true
  failure.staleSession = tokenStore.epoch !== epoch
  return failure
}

// Single-flight: concurrent 401s share one refresh request. Also used on purpose to pick up roles
// granted since sign-in (Become a Tutor), without signing out.
export function refreshSession() {
  if (refreshing) return refreshing
  const epoch = tokenStore.epoch
  const usedRefreshToken = tokenStore.refresh
  refreshing = withRefreshLock(async () => {
    // This tab signed out or signed in as someone else while waiting: never refresh for them.
    if (tokenStore.epoch !== epoch) throw new StaleSessionError()
    const current = tokenStore.refresh
    // Another tab ended the session (logout, or its own refresh failed).
    if (!current) throw refreshFailure(new Error('Session ended in another tab'), epoch)
    // Another tab rotated the tokens while this one waited: use them, do not resend the old one.
    if (current !== usedRefreshToken && tokenStore.access) return { accessToken: tokenStore.access }
    let data
    try {
      ({ data } = await axios.post(joinApiUrl(API_BASE_URL, REFRESH_PATH), { refreshToken: current }))
    } catch (cause) {
      throw refreshFailure(cause, epoch)
    }
    if (tokenStore.epoch !== epoch || tokenStore.refresh !== current) throw new StaleSessionError()
    tokenStore.rotate(data.accessToken, data.refreshToken)
    return { accessToken: data.accessToken }
  }).finally(() => { refreshing = null })
  return refreshing
}

// Where an ended session sends the user: the login page explains why before asking to sign in.
export const SESSION_ENDED_PARAM = 'session'
export const SESSION_ENDED_LOGIN_URL = `${ROUTES.login}?${SESSION_ENDED_PARAM}=ended`

api.interceptors.response.use(
  (res) => {
    clientTelemetry.observeResponse(res)
    return res
  },
  async (error) => {
    clientTelemetry.observeError(error)
    const original = error.config
    if (!shouldRefreshAfterUnauthorized(error)) {
      return Promise.reject(error)
    }
    original._retry = true
    // The session that sent this request has ended (logout or another login): do not
    // refresh or replay it under a different session.
    if (original.__sessionEpoch !== undefined && original.__sessionEpoch !== tokenStore.epoch) {
      return Promise.reject(error)
    }
    // Token already rotated by another request since this one was sent: just retry.
    const sentWith = original.headers?.Authorization
    if (tokenStore.access && sentWith && sentWith !== `Bearer ${tokenStore.access}` && !refreshing) {
      original.headers.Authorization = `Bearer ${tokenStore.access}`
      return api(original)
    }
    try {
      const { accessToken } = await refreshSession()
      original.headers.Authorization = `Bearer ${accessToken}`
      return api(original)
    } catch (e) {
      // Only end the session this refresh belonged to; a newer session (re-login) survives.
      if (e?.refreshFailure && !e.staleSession) {
        tokenStore.clear()
        window.location.href = SESSION_ENDED_LOGIN_URL
      }
      return Promise.reject(e instanceof StaleSessionError ? error : e)
    }
  },
)
