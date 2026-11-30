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

// Forgot password (Identity: generic 202 for every email; the same answer is returned for
// unknown, Google-only and disabled accounts, so the UI never reveals which one it is).
export async function requestPasswordReset(email) {
  await api.post('/api/v1/auth/password/reset/request', {
    email: email?.trim(),
  })
}

// Reset password with the single-use token from the email link. 204 on success; the session
// is NOT started here (the user signs in again). The password is sent unchanged.
export async function confirmPasswordReset({ token, password }) {
  await api.post('/api/v1/auth/password/reset/confirm', {
    token,
    password,
  })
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

// Current account from Identity (API-11): { userId, email, roles }. Requires the bearer token.
export async function getCurrentAccount({ signal } = {}) {
  const { data } = await api.get('/api/v1/users/me', { signal })
  return data
}

// Own account (Identity AccountController). A password change bumps the account's auth version:
// every session, including this one, must sign in again. Passwords are sent as typed, like
// login and register (the server normalizes them).
export async function changePassword({ currentPassword, newPassword }, { signal } = {}) {
  await api.post('/api/v1/users/me/password', { currentPassword, newPassword }, { signal })
}
// Sessions: [{ sessionId, createdAt, lastUsedAt, expiresAt, current }].
export async function listSessions({ signal } = {}) {
  const { data } = await api.get('/api/v1/users/me/sessions', { signal })
  return data
}
export async function revokeSession(sessionId, { signal } = {}) {
  await api.delete(`/api/v1/users/me/sessions/${encodeURIComponent(sessionId)}`, { signal })
}
// Signs out every session of the account, this one included.
export async function revokeAllSessions({ signal } = {}) {
  await api.delete('/api/v1/users/me/sessions', { signal })
}
