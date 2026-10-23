import { api, tokenStore } from '@/shared/api'

export async function login({ identifier, password }) {
  const { data } = await api.post('/auth/login', { identifier, password })
  tokenStore.set(data.accessToken, data.refreshToken)
  return data
}

export function logout() {
  tokenStore.clear()
}

export function isLoggedIn() {
  return Boolean(tokenStore.access)
}

