// Reset token handling. Identity sends `<reset-url>#token=<43-char base64url>`. The token lives
// in the URL fragment so it never reaches server access logs, Referer headers or the query.
// Accepted ONLY from the fragment (the email link's shape); `?token=` is deliberately ignored.

export const RESET_TOKEN_PATTERN = /^[A-Za-z0-9_-]{43}$/

// Returns the token when the fragment carries a well-formed one, otherwise null. A missing
// and a malformed token are both null: no request is sent for either.
export function readResetToken(hash) {
  // Only a real fragment counts: a leading '?' (query) must not be parsed as one.
  const value = String(hash ?? '')
  if (!value.startsWith('#')) return null
  const params = new URLSearchParams(value.slice(1))
  const token = params.get('token')
  return typeof token === 'string' && RESET_TOKEN_PATTERN.test(token) ? token : null
}

// Removes the fragment from the address bar after the token has been captured in memory,
// keeping the pathname, query and router state. Called from an effect, never during render,
// so React Strict Mode's double render still sees the token in the fragment.
export function clearTokenFragment(win = typeof window !== 'undefined' ? window : undefined) {
  if (!win?.history?.replaceState || !win.location?.hash) return
  win.history.replaceState(win.history.state, '', win.location.pathname + win.location.search)
}
