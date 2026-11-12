import { api, tokenStore } from '@/shared/api'

export async function login({ identifier, password }) {
  const { data } = await api.post('/api/v1/auth/login', { email: identifier, password })
  tokenStore.set(data.accessToken, data.refreshToken)
  return data
}

export async function logout() {
  const refreshToken = tokenStore.refresh
  try {
    if (refreshToken) await api.post('/api/v1/auth/logout', { refreshToken })
    return true
  } catch {
    return false
  } finally {
    tokenStore.clear()
  }
}

export function isLoggedIn() {
  return Boolean(tokenStore.access)
}

