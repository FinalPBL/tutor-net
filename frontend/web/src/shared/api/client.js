import axios from 'axios'
import { ROUTES } from '@/shared/config'
import { joinApiUrl, resolveApiBaseUrl } from '@/shared/config/apiConfig'
import { CLIENT_TELEMETRY_ENABLED, createClientTelemetry } from '@/shared/observability/clientTelemetry'

// Canonical refresh path: Identity maps both /refresh and /token/refresh; the API Gateway
// only exposes /token/refresh publicly, so this path works direct and through the Gateway.
export const REFRESH_PATH = '/api/v1/auth/token/refresh'

// Unauthenticated Identity endpoints. A 401 from these is a real answer (wrong password,
// invalid tokenâ€¦), never a reason to refresh, and they are sent without a bearer token.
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
// Listeners receive 'set' (sign-in), 'clear' (sign-out), 'rotate' or 'storage' (another tab;
// a refresh rotation there also lands here, so listeners compare the token subject).
const notifySessionChange = cause => sessionListeners.forEach(listener => listener(cause))
if (typeof window !== 'undefined' && typeof window.addEventListener === 'function') {
  window.addEventListener('storage', event => {
    if (event.key === 'access_token' || event.key === null) {
      // A storage event comes from another tab, so no local clear/set path bumps this epoch.
      // Advance it here to fence Firebase listeners and in-flight requests from that session.
      sessionEpoch += 1
      notifySessionChange('storage')
    }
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
    && !original?.__skipSessionRefresh
    && !original?._retry
    && !isAuthEndpoint(original)
    && Boolean(store.refresh)
}

class StaleSessionError extends Error {
  constructor() { super('Session changed while sending a request'); this.name = 'StaleSessionError' }
}

api.interceptors.request.use((config) => {
  if (Number.isSafeInteger(config.__expectedSessionEpoch) && config.__expectedSessionEpoch !== tokenStore.epoch) {
    return Promise.reject(new StaleSessionError())
  }
  config.__sessionEpoch = Number.isSafeInteger(config.__expectedSessionEpoch) ? config.__expectedSessionEpoch : tokenStore.epoch
  if (!config.__preserveAuthorization && tokenStore.access && !isAuthEndpoint(config)) {
    config.headers.Authorization = `Bearer ${tokenStore.access}`
  }
  return clientTelemetry.observeRequest(config)
})

let refreshing = null

// Single-flight: concurrent 401s share one refresh request.
export function refreshSession() {
  if (refreshing) return refreshing
  const epoch = tokenStore.epoch
  const usedRefreshToken = tokenStore.refresh
  if (!usedRefreshToken) return Promise.reject(new StaleSessionError())
  refreshing = axios
    .post(joinApiUrl(API_BASE_URL, REFRESH_PATH), { refreshToken: usedRefreshToken })
    .then(({ data }) => {
      if (tokenStore.epoch !== epoch || tokenStore.refresh !== usedRefreshToken) throw new StaleSessionError()
      tokenStore.rotate(data.accessToken, data.refreshToken)
      return { accessToken: data.accessToken }
    }, (cause) => {
      const failure = new Error('Refresh failed', { cause })
      failure.refreshFailure = true
      failure.staleSession = tokenStore.epoch !== epoch
      throw failure
    })
    .finally(() => { refreshing = null })
  return refreshing
}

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
        window.location.href = ROUTES.login
      }
      return Promise.reject(e instanceof StaleSessionError ? error : e)
    }
  },
)
