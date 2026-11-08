import axios from 'axios'
import { ROUTES } from '@/shared/config'
import { CLIENT_TELEMETRY_ENABLED, createClientTelemetry } from '@/shared/observability/clientTelemetry'

export const tokenStore = {
  get access() { return localStorage.getItem('access_token') },
  get refresh() { return localStorage.getItem('refresh_token') },
  set(access, refresh) {
    localStorage.setItem('access_token', access)
    if (refresh) localStorage.setItem('refresh_token', refresh)
  },
  clear() {
    localStorage.removeItem('access_token')
    localStorage.removeItem('refresh_token')
  },
}

export const api = axios.create({
  baseURL: import.meta.env.VITE_API_URL,
})

export const clientTelemetry = createClientTelemetry({
  enabled: CLIENT_TELEMETRY_ENABLED,
  sendBatch: payload => api.post('/api/v1/client-logs/batch', payload, { __clientTelemetry: true }),
})

export function shouldRefreshAfterUnauthorized(error, store = tokenStore) {
  const original = error?.config
  return error?.response?.status === 401
    && Boolean(original)
    && !original?.__clientTelemetry
    && !original?._retry
    && Boolean(store.refresh)
}

api.interceptors.request.use((config) => {
  if (tokenStore.access) {
    config.headers.Authorization = `Bearer ${tokenStore.access}`
  }
  return clientTelemetry.observeRequest(config)
})

let refreshing = null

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
    try {
      refreshing ??= axios
        .post(`${import.meta.env.VITE_API_URL}/auth/refresh`, {
          refreshToken: tokenStore.refresh,
        })
        .finally(() => { refreshing = null })
      const { data } = await refreshing
      tokenStore.set(data.accessToken, data.refreshToken)
      original.headers.Authorization = `Bearer ${data.accessToken}`
      return api(original)
    } catch (e) {
      tokenStore.clear()
      window.location.href = ROUTES.login
      return Promise.reject(e)
    }
  },
)
