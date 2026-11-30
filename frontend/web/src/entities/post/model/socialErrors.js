import { getHttpStatus } from '@/shared/api'

// Social Content errors (RFC 9457 problems; field errors on 400 VALIDATION_ERROR).
export function getSocialErrorMessage(error, action) {
  if (!error) return ''
  const unchanged = { post: ' Your post was not published.', comment: ' Your comment was not posted.', like: '', delete: '', load: '' }[action] ?? ''
  if (error.status && !error.response) return `The image could not be uploaded.${unchanged}`
  if (!error.response) return `Unable to reach TutorNET. Check your connection and try again.${unchanged}`
  const status = getHttpStatus(error)
  if (status === 401) return `Your session has ended. Please sign in again.${unchanged}`
  if (status === 403) return action === 'delete' ? 'You can only delete your own posts.' : `Your account can’t do this.${unchanged}`
  if (status === 404) return 'This post no longer exists.'
  if (status === 409) return 'This post can’t be changed right now.'
  if (status === 400 || status === 422) return action === 'post' ? 'Please check your post: the text is required and the image must be a JPEG, PNG or WebP up to 10 MB. Your post was not published.' : `Please check your text.${unchanged}`
  if (status === 429) return 'Too many attempts. Please wait a moment and try again.'
  return `Something went wrong. Please try again.${unchanged}`
}
