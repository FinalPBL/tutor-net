/** @vitest-environment happy-dom */
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { api, tokenStore } from '@/shared/api/client'
import { createReview, getTutorReputation, getTutorReviews, reviewErrorMessage } from '@/entities/review/api/reviewApi'

const tutor = '11111111-1111-4111-8111-111111111111'
const learningRelationshipId = '22222222-2222-4222-8222-222222222222'
const original = api.defaults.adapter
const send = vi.fn()

beforeEach(() => {
  tokenStore.set('test-access')
  api.defaults.adapter = send
})

afterEach(() => {
  api.defaults.adapter = original
  tokenStore.clear()
  send.mockReset()
})

test('uses the shared authenticated client and passes the abort signal', async () => {
  const data = { tutorUserId: tutor, averageRating: null, reviewCount: 0 }
  const { signal } = new AbortController()
  send.mockResolvedValue({ data, status: 200 })
  expect(await getTutorReputation(tutor, { signal })).toEqual(data)
  const [request] = send.mock.calls[0]
  expect(request).toMatchObject({ method: 'get', url: `/api/v1/tutors/${tutor}/reputation`, signal })
  expect(request.headers.Authorization).toBe('Bearer test-access')
})

test('requests page zero by default and reads all three response headers', async () => {
  const data = [{ id: 'review' }]
  send.mockResolvedValue({ data, status: 200, headers: { 'x-page': '0', 'x-size': '20', 'x-has-next': 'false' } })
  expect(await getTutorReviews(tutor)).toEqual({ items: data, page: 0, size: 20, hasNext: false })
  expect(send.mock.calls[0][0]).toMatchObject({
    method: 'get', url: `/api/v1/tutors/${tutor}/reviews`, params: { page: 0, size: 20 },
  })
})

test('supports custom pagination and refuses incomplete headers', async () => {
  const params = { page: 3, size: 8 }
  send.mockResolvedValueOnce({ data: [], status: 200, headers: { 'X-Page': '3', 'X-Size': '8', 'X-Has-Next': 'true' } })
  expect(await getTutorReviews(tutor, params)).toEqual({ ...params, items: [], hasNext: true })
  expect(send.mock.calls[0][0].params).toEqual(params)
  send.mockResolvedValueOnce({ data: [], status: 200, headers: { 'X-Page': '3', 'X-Size': '8' } })
  await expect(getTutorReviews(tutor, params)).rejects.toThrow('Invalid review page')
})

test('submits only contract fields and omits an empty comment', async () => {
  const data = { id: 'created' }
  send.mockResolvedValue({ data, status: 201 })
  const input = { learningRelationshipId, rating: 5, comment: 'Helpful' }
  expect(await createReview({ ...input, tutorUserId: tutor, status: 'VISIBLE' })).toEqual(data)
  const [request] = send.mock.calls[0]
  expect(request).toMatchObject({ method: 'post', url: '/api/v1/reviews' })
  expect(request.headers.Authorization).toBe('Bearer test-access')
  expect(JSON.parse(request.data)).toEqual(input)
  await createReview({ learningRelationshipId, rating: 1, comment: '  ' })
  expect(JSON.parse(send.mock.calls[1][0].data)).toEqual({ learningRelationshipId, rating: 1 })
})

test('guards IDs, pagination, integer stars and maximum length before sending', async () => {
  await expect(getTutorReputation('../me')).rejects.toThrow()
  await expect(getTutorReviews(tutor, { page: -1 })).rejects.toThrow()
  await expect(getTutorReviews(tutor, { size: 101 })).rejects.toThrow()
  await expect(createReview({ rating: 4 })).rejects.toThrow()
  for (const rating of [0, 1.5, 6, '5']) {
    await expect(createReview({ learningRelationshipId, rating })).rejects.toThrow()
  }
  await expect(createReview({ learningRelationshipId, rating: 3, comment: 'x'.repeat(10001) })).rejects.toThrow()
  expect(send).not.toHaveBeenCalled()
  send.mockResolvedValue({ data: {}, status: 201 })
  await createReview({ learningRelationshipId, rating: 3, comment: 'x'.repeat(10000) })
  expect(send).toHaveBeenCalledTimes(1)
})

test('maps structured problem codes without exposing service details', () => {
  const error = { response: { data: { code: 'REVIEW_DUPLICATE', detail: 'internal' } } }
  expect(reviewErrorMessage(error)).toMatch(/already reviewed/)
  expect(reviewErrorMessage(error)).not.toContain('internal')
  expect(reviewErrorMessage({ response: { status: 401 } })).toMatch(/Sign in/)
  expect(reviewErrorMessage(new Error('internal'))).toMatch(/Unable to access/)
})
