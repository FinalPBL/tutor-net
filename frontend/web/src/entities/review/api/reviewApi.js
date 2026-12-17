import { api } from '@/shared/api/client'
import { getHttpStatus, getProblemCode } from '@/shared/api/authErrors'

export const COMMENT_LIMIT = 10000
export const isReviewId = value => typeof value === 'string'
  && /^[0-9a-f]{8}-(?:[0-9a-f]{4}-){3}[0-9a-f]{12}$/i.test(value)

function tutorPath(tutorId) {
  if (!isReviewId(tutorId)) throw new TypeError('Invalid tutor ID')
  return `/api/v1/tutors/${tutorId}`
}

export async function getTutorReputation(tutorId, { signal } = {}) {
  const { data } = await api.get(`${tutorPath(tutorId)}/reputation`, { signal })
  return data
}

export async function getTutorReviews(tutorId, { page = 0, size = 20, signal } = {}) {
  if (!Number.isInteger(page) || page < 0 || page > 1000000 || !Number.isInteger(size) || size < 1 || size > 100) {
    throw new RangeError('Invalid review pagination')
  }
  const { data, headers } = await api.get(`${tutorPath(tutorId)}/reviews`, { params: { page, size }, signal })
  const header = name => headers.get?.(name) ?? headers[name.toLowerCase()] ?? headers[name]
  const currentPage = Number(header('X-Page'))
  const pageSize = Number(header('X-Size'))
  const next = String(header('X-Has-Next')).toLowerCase()
  if (!Array.isArray(data) || currentPage !== page || pageSize !== size || !['true', 'false'].includes(next)) {
    throw new Error('Invalid review page')
  }
  return { items: data, page: currentPage, size: pageSize, hasNext: next === 'true' }
}

export async function createReview({ learningRelationshipId, rating, comment }) {
  if (!isReviewId(learningRelationshipId) || !Number.isInteger(rating) || rating < 1 || rating > 5
    || (comment != null && (typeof comment !== 'string' || comment.length > COMMENT_LIMIT))) {
    throw new TypeError('Invalid review')
  }
  const body = { learningRelationshipId, rating }
  if (comment?.trim()) body.comment = comment.trim()
  const { data } = await api.post('/api/v1/reviews', body)
  return data
}

export const isDuplicateReview = error => getProblemCode(error) === 'REVIEW_DUPLICATE' || getHttpStatus(error) === 409

export function reviewErrorMessage(error) {
  const code = getProblemCode(error)
  const status = getHttpStatus(error)
  if (isDuplicateReview(error)) return 'You already reviewed this learning relationship.'
  if (code === 'REVIEW_UNAUTHENTICATED' || status === 401) return 'Sign in to access reviews.'
  if (code === 'REVIEW_FORBIDDEN' || status === 403) return 'Only the learner with a completed session can review this tutor.'
  if (code === 'REVIEW_DEPENDENCY_UNAVAILABLE' || status === 503) return 'Reviews are temporarily unavailable. Please try again later.'
  if (code === 'REVIEW_INVALID' || status === 400) return 'Check the rating and comment and try again.'
  return 'Unable to access reviews. Please try again.'
}
