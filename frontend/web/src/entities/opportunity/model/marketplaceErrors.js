import { getHttpStatus, getProblemCode } from '@/shared/api'

// Marketplace RFC 9457 problems, mapped by status and `code` (never by parsing `detail`).
export const MARKETPLACE_ERROR_CODES = Object.freeze({
  VALIDATION_FAILED: 'VALIDATION_FAILED',
  FORBIDDEN: 'FORBIDDEN',
  RESOURCE_NOT_FOUND: 'RESOURCE_NOT_FOUND',
  INVALID_STATE: 'INVALID_STATE',
  DUPLICATE: 'DUPLICATE',
  CONFLICT: 'CONFLICT',
  DEPENDENCY_UNAVAILABLE: 'DEPENDENCY_UNAVAILABLE',
  MALFORMED_JSON: 'MALFORMED_JSON',
})

export const isAbortedRequest = error => error?.name === 'CanceledError' || error?.code === 'ERR_CANCELED'

export function getMarketplaceFieldErrors(error) {
  const list = error?.response?.data?.fieldErrors
  return Array.isArray(list) ? list.filter(item => typeof item?.field === 'string') : []
}

// Server field names → form fields. `skill` (Subject and grade must both be active Skill
// resources) belongs to both selects; `timePreferences` to the weekly schedule.
const FORM_FIELDS = Object.freeze({
  subjectId: ['subjectId'], gradeId: ['gradeId'], skill: ['subjectId', 'gradeId'], title: ['title'],
  description: ['description'], teachingMode: ['teachingMode'], province: ['province'], district: ['district'],
  onlinePlatform: ['onlinePlatform'], timePreferences: ['schedule'],
})
const SERVER_MESSAGES = Object.freeze({
  skill: 'This subject or grade is no longer available. Choose another one.',
  timePreferences: 'Choose a valid weekly schedule.',
})

// Returns { formErrors, unmapped }: messages for fields the form shows, plus server fields it
// does not (reported in the summary so nothing is silently lost).
export function mapOpportunityFieldErrors(error) {
  const formErrors = {}
  const unmapped = []
  for (const item of getMarketplaceFieldErrors(error)) {
    const targets = FORM_FIELDS[item.field]
    if (!targets) { unmapped.push(item.field); continue }
    const message = SERVER_MESSAGES[item.field] ?? (typeof item.message === 'string' && item.message ? sentence(item.message) : 'Check this field.')
    for (const field of targets) formErrors[field] ??= message
  }
  return { formErrors, unmapped }
}
const sentence = text => (/[.!?]$/.test(text) ? text : `${text}.`).replace(/^\w/, c => c.toUpperCase())

export function getCreateOpportunityErrorMessage(error) {
  if (!error) return ''
  if (!error.response) return 'Unable to reach TutorNET. Check your connection and try again. Your request was not posted.'
  const status = getHttpStatus(error)
  const code = getProblemCode(error)
  if (status === 401) return 'Your session has ended. Please sign in again. Your request was not posted.'
  if (status === 403) return 'Only accounts with the Learner role can post tutoring requests. Nothing was posted.'
  if (status === 422 || code === MARKETPLACE_ERROR_CODES.VALIDATION_FAILED) {
    const { unmapped } = mapOpportunityFieldErrors(error)
    return unmapped.length
      ? `Please check: ${unmapped.join(', ')}. Your request was not posted.`
      : 'Please check the highlighted fields. Your request was not posted.'
  }
  if (status === 400) return 'Some details were not in a format TutorNET accepts. Check your choices and try again.'
  if (status === 404) return 'This item no longer exists. Refresh and try again.'
  if (status === 409) return 'This request conflicts with existing data. Refresh and try again.'
  if (status === 429) return 'Too many attempts. Please wait a moment and try again.'
  if (code === MARKETPLACE_ERROR_CODES.DEPENDENCY_UNAVAILABLE || status === 503) return 'Subject and grade checks are temporarily unavailable. Your request was not posted; please try again shortly.'
  return 'Something went wrong while posting your request. Please try again.'
}

// Messages for reading the signed-in Learner's requests (GET /api/v1/opportunities/mine). Nothing is
// being posted here, so the create messages above do not apply.
export function getMyOpportunitiesErrorMessage(error) {
  if (!error) return ''
  if (!error.response) return 'Unable to reach TutorNET. Check your connection and try again.'
  const status = getHttpStatus(error)
  if (status === 401) return 'Your session has ended. Please sign in again.'
  if (status === 403) return 'My Requests is available to accounts with the Learner role.'
  if (status === 429) return 'Too many attempts. Please wait a moment and try again.'
  return 'Something went wrong while loading your requests. Please try again.'
}

// PUT /opportunities/{id}: the same field rules as create, plus owner/state checks.
export function getUpdateOpportunityErrorMessage(error) {
  if (!error) return ''
  if (!error.response) return 'Unable to reach TutorNET. Check your connection and try again. Your changes were not saved.'
  const status = getHttpStatus(error)
  if (status === 401) return 'Your session has ended. Please sign in again. Your changes were not saved.'
  if (status === 403) return 'You can only edit your own tutoring requests. Your changes were not saved.'
  if (status === 404) return 'This request no longer exists.'
  if (status === 409) return 'This request is no longer open, so it can’t be edited.'
  if (status === 422 || getProblemCode(error) === MARKETPLACE_ERROR_CODES.VALIDATION_FAILED) {
    const { unmapped } = mapOpportunityFieldErrors(error)
    return unmapped.length
      ? `Please check: ${unmapped.join(', ')}. Your changes were not saved.`
      : 'Please check the highlighted fields. Your changes were not saved.'
  }
  if (status === 400) return 'Some details were not in a format TutorNET accepts. Check your choices and try again.'
  if (status === 429) return 'Too many attempts. Please wait a moment and try again.'
  if (getProblemCode(error) === MARKETPLACE_ERROR_CODES.DEPENDENCY_UNAVAILABLE || status === 503) return 'Subject and grade checks are temporarily unavailable. Your changes were not saved; please try again shortly.'
  return 'Something went wrong while saving your changes. Please try again.'
}

// POST /opportunities/{id}/cancel.
export function getCancelOpportunityErrorMessage(error) {
  if (!error) return ''
  if (!error.response) return 'Unable to reach TutorNET. Check your connection and try again. The request is still open.'
  const status = getHttpStatus(error)
  if (status === 401) return 'Your session has ended. Please sign in again. The request is still open.'
  if (status === 403) return 'You can only close your own tutoring requests.'
  if (status === 404) return 'This request no longer exists.'
  if (status === 409) return 'This request is already matched or cancelled.'
  if (status === 429) return 'Too many attempts. Please wait a moment and try again.'
  return 'Something went wrong while closing the request. Please try again.'
}

// The server state changed under the user (closed, cancelled or deleted elsewhere): refetch.
// FIX-22: the tutor already has an offer on this request (Marketplace 409 DUPLICATE, one offer per tutor).
export const isDuplicateOfferError = error => getHttpStatus(error) === 409 && getProblemCode(error) === MARKETPLACE_ERROR_CODES.DUPLICATE
export const isStaleOpportunityError = error => [404, 409].includes(getHttpStatus(error))

// Offer actions: send (TUTOR), accept / reject (owner LEARNER).
export function getOfferErrorMessage(error, action) {
  if (!error) return ''
  const unchanged = { send: 'Your offer was not sent.', accept: 'Nothing was changed.', reject: 'Nothing was changed.' }[action] ?? ''
  if (!error.response) return `Unable to reach TutorNET. Check your connection and try again. ${unchanged}`.trim()
  const status = getHttpStatus(error)
  const code = getProblemCode(error)
  if (status === 401) return `Your session has ended. Please sign in again. ${unchanged}`.trim()
  if (status === 403) return action === 'send' ? 'Only tutors can send offers, and not on their own requests.' : 'Only the learner who posted this request can decide on its offers.'
  if (status === 404) return 'This request or offer no longer exists.'
  if (status === 409 && code === MARKETPLACE_ERROR_CODES.DUPLICATE) return 'You have already sent an offer for this request.'
  if (status === 409) return action === 'send' ? 'This request is no longer open for offers.' : 'This offer has already been decided, or the request is no longer open.'
  if (status === 422) return `Please check your message. ${unchanged}`.trim()
  if (status === 429) return 'Too many attempts. Please wait a moment and try again.'
  return `Something went wrong. Please try again. ${unchanged}`.trim()
}

// Reading lists other than /mine (open requests, offers, relationships).
export function getMarketplaceLoadErrorMessage(error, noun = 'requests') {
  if (!error) return ''
  if (!error.response) return 'Unable to reach TutorNET. Check your connection and try again.'
  const status = getHttpStatus(error)
  if (status === 401) return 'Your session has ended. Please sign in again.'
  if (status === 403) return `Your account can’t view these ${noun}.`
  if (status === 404) return 'This request no longer exists.'
  if (status === 429) return 'Too many attempts. Please wait a moment and try again.'
  return `Something went wrong while loading ${noun}. Please try again.`
}
