// Maps Identity Service RFC 7807 problems to user-facing copy using the structured
// `code` property only. `detail` is intentionally generic on the Backend and must not
// be parsed. Messages never reveal whether an account or email exists.

export const AUTH_ERROR_CODES = Object.freeze({
  AUTHENTICATION_FAILED: 'AUTHENTICATION_FAILED',
  EMAIL_EXISTS: 'EMAIL_EXISTS',
  INVALID_INPUT: 'INVALID_INPUT',
  VALIDATION_ERROR: 'VALIDATION_ERROR',
  INVALID_TOKEN: 'INVALID_TOKEN',
  AUTH_RATE_LIMITED: 'AUTH_RATE_LIMITED',
  MAIL_UNAVAILABLE: 'MAIL_UNAVAILABLE',
})

const MAX_RETRY_AFTER_SECONDS = 3600

export function getHttpStatus(error) {
  const status = error?.response?.status
  return Number.isInteger(status) ? status : null
}

export function getProblemCode(error) {
  const code = error?.response?.data?.code
  return typeof code === 'string' ? code : null
}

export function isRateLimited(error) {
  return getHttpStatus(error) === 429 || getProblemCode(error) === AUTH_ERROR_CODES.AUTH_RATE_LIMITED
}

// Retry-After as delta-seconds (what Identity sends) or an HTTP date. Returns null when
// absent or unusable; never negative; capped so a hostile value cannot lock the UI.
export function getRetryAfterSeconds(error, now = Date.now()) {
  const headers = error?.response?.headers
  const raw = typeof headers?.get === 'function' ? headers.get('retry-after') : headers?.['retry-after'] ?? headers?.['Retry-After']
  if (raw === undefined || raw === null || raw === '') return null
  const text = String(raw).trim()
  let seconds
  if (/^\d+$/.test(text)) seconds = Number(text)
  // HTTP-date (e.g. "Tue, 24 Nov 2026 10:00:45 GMT"); bare numbers like "-4" are invalid.
  else if (/[A-Za-z]/.test(text)) seconds = Math.ceil((Date.parse(text) - now) / 1000)
  else return null
  if (!Number.isFinite(seconds)) return null
  seconds = Math.max(0, seconds)
  return Math.min(seconds, MAX_RETRY_AFTER_SECONDS)
}

function rateLimitMessage(error) {
  const seconds = getRetryAfterSeconds(error)
  return seconds ? `Too many attempts. Please wait ${seconds} seconds and try again.` : 'Too many attempts. Please wait a moment and try again.'
}

const isNetworkError = error => Boolean(error) && !error.response
const isInvalidInput = error => [AUTH_ERROR_CODES.INVALID_INPUT, AUTH_ERROR_CODES.VALIDATION_ERROR].includes(getProblemCode(error))
  || getHttpStatus(error) === 400

export function getLoginErrorMessage(error) {
  if (isRateLimited(error)) return rateLimitMessage(error)
  if (isNetworkError(error)) return 'Unable to reach TutorNET. Check your connection and try again.'
  const code = getProblemCode(error)
  // AUTHENTICATION_FAILED also covers unverified accounts: keep it generic (anti-enumeration).
  if (code === AUTH_ERROR_CODES.AUTHENTICATION_FAILED || getHttpStatus(error) === 401)
    return 'Incorrect email/username or password, or your email is not verified yet.'
  if (isInvalidInput(error)) return 'Please check your email/username and password.'
  return 'Unable to sign in right now. Please try again.'
}

export function getRegisterErrorMessage(error) {
  if (isRateLimited(error)) return rateLimitMessage(error)
  if (isNetworkError(error)) return 'Unable to reach TutorNET. Check your connection and try again.'
  const code = getProblemCode(error)
  if (code === AUTH_ERROR_CODES.EMAIL_EXISTS) return 'Unable to create an account with this email. Try signing in or use a different email.'
  if (isInvalidInput(error)) return 'Email or password does not meet the requirements.'
  if (code === AUTH_ERROR_CODES.MAIL_UNAVAILABLE) return 'We could not send the verification email right now. Please try again later.'
  return 'Unable to create your account. Please try again.'
}

export function getResendErrorMessage(error) {
  if (isRateLimited(error)) return rateLimitMessage(error)
  if (isNetworkError(error)) return 'Unable to reach TutorNET. Check your connection and try again.'
  if (isInvalidInput(error)) return 'Enter a valid email address.'
  return "We couldn't resend your verification email. Please try again."
}

// Verification outcome from the structured contract. Identity returns INVALID_TOKEN for
// unknown, expired and already-used tokens alike, and 400 validation problems for
// (VALIDATION_ERROR) for malformed tokens: all of these are one generic "invalid" outcome.
export function getVerificationErrorStatus(error) {
  if (isRateLimited(error)) return 'failed'
  if (getProblemCode(error) === AUTH_ERROR_CODES.INVALID_TOKEN || isInvalidInput(error)) return 'invalid'
  return 'failed'
}

// Forgot password request (202 for every well-formed email). Only throttling and transport
// failures are shown; a 202 is always the same generic success message in the UI.
export function getPasswordResetRequestErrorMessage(error) {
  if (isRateLimited(error)) return rateLimitMessage(error)
  if (isNetworkError(error)) return 'Unable to reach TutorNET. Check your connection and try again.'
  if (isInvalidInput(error)) return 'Enter a valid email address.'
  return "We couldn't send the reset link right now. Please try again."
}

// Reset password confirm outcome. INVALID_TOKEN covers unknown, expired, already-used and
// wrong-purpose tokens alike, so they stay one generic "invalid link" state.
export function getPasswordResetConfirmStatus(error) {
  if (isRateLimited(error)) return 'rate-limited'
  if (getProblemCode(error) === AUTH_ERROR_CODES.INVALID_TOKEN) return 'invalid'
  if (isNetworkError(error)) return 'network'
  if (isInvalidInput(error)) return 'input'
  return 'failed'
}

export function getPasswordResetConfirmMessage(error, status = getPasswordResetConfirmStatus(error)) {
  if (status === 'rate-limited') return rateLimitMessage(error)
  if (status === 'network') return 'Unable to reach TutorNET. Check your connection and try again.'
  if (status === 'input') return 'Password does not meet the requirements.'
  if (status === 'invalid') return 'This reset link is invalid, has expired or has already been used.'
  return 'Unable to reset your password right now. Please try again.'
}
