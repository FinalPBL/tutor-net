import { api, tokenStore } from '@/shared/api'

export async function login({ identifier, password }) {
  const { data } = await api.post('/api/v1/auth/login', {
    email: identifier?.trim(),
    password,
  })
  tokenStore.set(data.accessToken, data.refreshToken)
  return data
}

export async function register({ email, password }) {
  const { data } = await api.post('/api/v1/auth/register', {
    email: email?.trim(),
    password,
  })
  return data
}

export async function requestVerification(email) {
  const { data } = await api.post('/api/v1/auth/verification/request', {
    email: email?.trim(),
  })
  return data
}

export async function verifyEmail(token) {
  const { data } = await api.post('/api/v1/auth/verification/confirm', {
    token: token?.trim(),
  })
  return data
}

// Local logout is immediate and unconditional: tokens are cleared (and the session epoch
// bumped, so an in-flight refresh cannot restore them) before the network call.
// Resolves { serverRevoked } to distinguish server-side revocation from local-only logout
// (no refresh token, Backend unreachable or rejected). Never throws.
export async function logout() {
  const refreshToken = tokenStore.refresh
  tokenStore.clear()
  if (!refreshToken) return { serverRevoked: false }
  try {
    await api.post('/api/v1/auth/logout', { refreshToken })
    return { serverRevoked: true }
  } catch {
    return { serverRevoked: false }
  }
}

export function isLoggedIn() {
  return Boolean(tokenStore.access)
}

