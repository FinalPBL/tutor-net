// UI-preview authentication mocks are opt-in and development-only.
// Production builds always return false, even if VITE_ENABLE_AUTH_MOCKS is set by mistake.
export function isAuthMockEnabled(env = import.meta.env) {
  if (!env || env.PROD === true || env.PROD === 'true') return false
  if (!(env.DEV === true || env.DEV === 'true')) return false
  return env.VITE_ENABLE_AUTH_MOCKS === 'true' || env.VITE_ENABLE_AUTH_MOCKS === true
}
