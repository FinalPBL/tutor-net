import { getHttpStatus, getProblemCode } from '@/shared/api'

// Admin problems by HTTP status and code only (`detail` is never parsed).
export function getAdminErrorMessage(error, action = 'Nothing was changed') {
  if (!error) return ''
  if (!error.response) return `Unable to reach TutorNET. Check your connection and try again. ${action}.`
  const status = getHttpStatus(error)
  const code = getProblemCode(error)
  if (status === 401) return 'Your session has ended. Please sign in again.'
  if (status === 403) return 'Your account is not allowed to do this. The service refused the request.'
  if (code === 'LAST_ADMIN') return 'This is the last active administrator, so this change is not allowed.'
  if (status === 404) return 'This record no longer exists. Refresh and try again.'
  if (status === 409) return `The record is not in a state that allows this action. Refresh and try again. ${action}.`
  if (status === 400 || status === 422) {
    const fields = (error.response.data?.errors ?? error.response.data?.fieldErrors ?? []).map(item => item?.field).filter(Boolean)
    return fields.length ? `Please check: ${[...new Set(fields)].join(', ')}. ${action}.` : `Please check the values you entered. ${action}.`
  }
  if (status === 429) return 'Too many requests. Please wait a moment and try again.'
  return `The service is unavailable right now. ${action}. Please try again later.`
}
