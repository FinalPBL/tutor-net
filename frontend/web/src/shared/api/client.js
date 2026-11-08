import axios from 'axios'
import { ROUTES } from '@/shared/config'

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

api.interceptors.request.use((config) => {
  if (tokenStore.access) {
    config.headers.Authorization = `Bearer ${tokenStore.access}`
  }
  return config
})

let refreshing = null

api.interceptors.response.use(
  (res) => res,
  async (error) => {
    const original = error.config
    if (error.response?.status !== 401 || original._retry || !tokenStore.refresh) {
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