import { AUTH_ERROR_CODES, getHttpStatus, getProblemCode, getRetryAfterSeconds } from '@/shared/api'

// Identity problems for the signed-in account (codes only; `detail` is never parsed).
export function getChangePasswordErrorMessage(error) {
  if (!error?.response) return 'Unable to reach TutorNET. Check your connection and try again. Your password was not changed.'
  const status = getHttpStatus(error)
  const code = getProblemCode(error)
  if (status === 429 || code === AUTH_ERROR_CODES.AUTH_RATE_LIMITED) {
    const seconds = getRetryAfterSeconds(error)
    return seconds ? `Too many attempts. Please wait ${seconds} seconds and try again.` : 'Too many attempts. Please wait a moment and try again.'
  }
  if (code === AUTH_ERROR_CODES.AUTHENTICATION_FAILED) return 'Your current password is incorrect. Your password was not changed.'
  if (status === 401) return 'Your session has ended. Please sign in again.'
  if (status === 400 || status === 422) return 'The new password does not meet the password rules. Your password was not changed.'
  return 'Something went wrong. Your password was not changed. Please try again.'
}

export function getSessionsErrorMessage(error) {
  if (!error?.response) return 'Unable to reach TutorNET. Check your connection and try again.'
  const status = getHttpStatus(error)
  if (status === 401) return 'Your session has ended. Please sign in again.'
  if (status === 404) return 'This session has already ended.'
  if (status === 429) return 'Too many attempts. Please wait a moment and try again.'
  return 'Something went wrong. Please try again.'
}
