import { getHttpStatus, getProblemCode } from '@/shared/api'

// Profile Service RFC 7807 problems, mapped by `code` (never by parsing `detail`).
export const PROFILE_ERROR_CODES = Object.freeze({
  PROFILE_NOT_READY: 'PROFILE_NOT_READY',
  VALIDATION_FAILED: 'VALIDATION_FAILED',
  FORBIDDEN: 'FORBIDDEN',
  RESOURCE_NOT_FOUND: 'RESOURCE_NOT_FOUND',
  UNSUPPORTED_MEDIA_TYPE: 'UNSUPPORTED_MEDIA_TYPE',
  FILE_TOO_LARGE: 'FILE_TOO_LARGE',
  DEPENDENCY_UNAVAILABLE: 'DEPENDENCY_UNAVAILABLE',
  STORAGE_UNAVAILABLE: 'STORAGE_UNAVAILABLE',
})

const FIELD_LABELS = { fullName: 'Full name', bio: 'About me', locationId: 'Location', 'learner.currentGrade': 'Current grade or level', currentGrade: 'Current grade or level', file: 'Profile photo', institutionName: 'Institution', degree: 'Degree', fieldOfStudy: 'Field of study', startYear: 'Start year', endYear: 'End year', title: 'Title', organization: 'Organization', startDate: 'Start date', endDate: 'End date', description: 'Description', amount: 'Amount', locationIds: 'Teaching areas', certificateName: 'Certificate name', issuer: 'Issuer', 'tutor.experienceYears': 'Years of experience', 'tutor.teachingMode': 'Teaching mode', experienceYears: 'Years of experience', teachingMode: 'Teaching mode' }

export const isProfileNotReady = error => getProblemCode(error) === PROFILE_ERROR_CODES.PROFILE_NOT_READY
export const isAborted = error => error?.name === 'CanceledError' || error?.code === 'ERR_CANCELED'

// Field errors from the problem (`fieldErrors`, or `errors` on older handlers).
export function getFieldErrors(error) {
  const data = error?.response?.data
  const list = Array.isArray(data?.fieldErrors) ? data.fieldErrors : Array.isArray(data?.errors) ? data.errors : []
  return list.filter(item => typeof item?.field === 'string')
}

// 403 FORBIDDEN that names the profile section the account's role does not permit: the Profile
// Service answers `fieldErrors: [{ field: 'learner' | 'tutor', message: 'Role required' }]`
// before anything is written. Other 403 answers carry no field and keep the generic message.
const ROLE_SECTIONS = Object.freeze({ learner: 'Learner', tutor: 'Tutor' })
export function getForbiddenSection(error) {
  if (getHttpStatus(error) !== 403) return null
  return getFieldErrors(error).map(item => item.field).find(field => Object.hasOwn(ROLE_SECTIONS, field)) ?? null
}

export function getProfileErrorMessage(error) {
  if (!error) return ''
  // Raised by listAllLocations (no HTTP response): the location list is longer than supported.
  if (error.code === 'LOCATION_PAGE_LIMIT') return 'The location list could not be loaded completely. Please try again later.'
  if (!error.response) return 'Unable to reach TutorNET. Check your connection and try again.'
  const status = getHttpStatus(error)
  const code = getProblemCode(error)
  const section = getForbiddenSection(error)
  if (section) return `${ROLE_SECTIONS[section]} details can only be saved by an account with the ${ROLE_SECTIONS[section]} role. Nothing was saved.`
  if (code === PROFILE_ERROR_CODES.PROFILE_NOT_READY) return 'Your profile is still being set up. Please try again in a moment.'
  if (code === PROFILE_ERROR_CODES.VALIDATION_FAILED || status === 422 || status === 400) {
    const fields = [...new Set(getFieldErrors(error).map(item => FIELD_LABELS[item.field] ?? item.field))]
    return fields.length ? `Please check: ${fields.join(', ')}.` : 'Please check the highlighted details and try again.'
  }
  if (code === PROFILE_ERROR_CODES.FILE_TOO_LARGE || status === 413) return 'Please choose a JPG or PNG image up to 5 MB.'
  if (code === PROFILE_ERROR_CODES.UNSUPPORTED_MEDIA_TYPE || status === 415) return 'This file type is not supported. Use JPG or PNG.'
  if (code === PROFILE_ERROR_CODES.FORBIDDEN || status === 403) return 'Your account is not allowed to change this information.'
  if (code === PROFILE_ERROR_CODES.RESOURCE_NOT_FOUND || status === 404) return 'This item no longer exists. Refresh and try again.'
  if (status === 401) return 'Your session has ended. Please sign in again.'
  if (code === PROFILE_ERROR_CODES.STORAGE_UNAVAILABLE) return 'Photo storage is unavailable right now. Your other details were not affected.'
  if (code === PROFILE_ERROR_CODES.DEPENDENCY_UNAVAILABLE || status === 503) return 'The profile service is temporarily unavailable. Please try again later.'
  return 'Something went wrong while loading or saving your profile. Please try again.'
}

// Tutor extension answers: 409 TUTOR_NOT_READY (extension not created yet), 409 INVALID_STATE
// (verification request outside REJECTED) and certificate file problems (PDF, JPEG or PNG ≤ 10 MB).
export function getTutorProfileErrorMessage(error, { file = false } = {}) {
  if (!error?.response) return getProfileErrorMessage(error)
  const status = getHttpStatus(error)
  const code = getProblemCode(error)
  if (code === 'TUTOR_NOT_READY') return 'Save your teaching details (years of experience and teaching mode) first.'
  if (code === 'INVALID_STATE') return 'This action is not available for the current verification status. Refresh and try again.'
  if (file && (code === PROFILE_ERROR_CODES.FILE_TOO_LARGE || status === 413)) return 'Choose a PDF, JPG or PNG file up to 10 MB.'
  if (file && (code === PROFILE_ERROR_CODES.UNSUPPORTED_MEDIA_TYPE || status === 415)) return 'This file type is not supported. Use PDF, JPG or PNG.'
  if (file && getFieldErrors(error).some(item => item.field === 'file')) return 'The file could not be accepted. Use a readable PDF, JPG or PNG up to 10 MB.'
  if (code === PROFILE_ERROR_CODES.STORAGE_UNAVAILABLE) return 'File storage is unavailable right now. Please try again later.'
  return getProfileErrorMessage(error)
}
