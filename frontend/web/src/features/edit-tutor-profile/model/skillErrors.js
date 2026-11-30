import { getHttpStatus } from '@/shared/api'

export function getSkillErrorMessage(error) {
  if (!error) return ''
  if (!error.response) return 'Unable to reach TutorNET. Check your connection and try again.'
  const status = getHttpStatus(error)
  if (status === 401) return 'Your session has ended. Please sign in again.'
  if (status === 403) return 'Only your own tutor account can change these subjects and grades.'
  if (status === 404) return 'A selected subject or grade is no longer offered. Refresh and choose again.'
  if (status === 400 || status === 422) return 'Please check the selected subjects and grades.'
  return 'Subjects and grades are unavailable right now. Please try again later.'
}
