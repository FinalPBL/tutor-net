/** @vitest-environment happy-dom */
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router-dom'
import { api } from '@/shared/api/client'
import { useSessionUserId } from '@/entities/profile/model/profileQueries'
import { TutorReviewsSection } from '@/entities/review'
import { TutorProfilePage } from '@/pages/tutor-profile'

vi.mock('@/entities/profile/model/profileQueries', () => ({ useSessionUserId: vi.fn() }))
vi.mock('@/features/tutor-profile-setup', () => ({ TutorProfileForm: () => <p>Setup form</p> }))

const tutorId = '11111111-1111-4111-8111-111111111111'
const relationship = '22222222-2222-4222-8222-222222222222'
const entry = { id: 'one', rating: 4, comment: 'Clear examples', status: 'VISIBLE', createdAt: '2026-12-14T12:00:00Z' }
const summary = (averageRating = null, reviewCount = 0) => ({ data: { tutorUserId: tutorId, averageRating, reviewCount } })
const list = (data = [], page = 0, next = false) => ({
  data, headers: { 'x-page': String(page), 'x-size': '20', 'x-has-next': String(next) },
})
let client

beforeEach(() => {
  vi.stubGlobal('React', React)
  client = new QueryClient()
  useSessionUserId.mockReturnValue('learner')
  vi.spyOn(api, 'get').mockImplementation(async url => url.endsWith('/reputation') ? summary() : list())
  vi.spyOn(api, 'post').mockRejectedValue(new Error('Unexpected submission'))
})

afterEach(() => {
  cleanup()
  client.clear()
  vi.unstubAllGlobals()
  vi.restoreAllMocks()
})

function show(content = <TutorReviewsSection tutorId={tutorId} learningRelationshipId={relationship} />) {
  return render(<QueryClientProvider client={client}><MemoryRouter>{content}</MemoryRouter></QueryClientProvider>)
}

test('keeps setup intact without tutor context and skips invalid IDs', () => {
  show(<><TutorProfilePage /><TutorReviewsSection tutorId="invalid" learningRelationshipId={relationship} /></>)
  expect(screen.getByText('Setup form')).toBeTruthy()
  expect(screen.queryByRole('region')).toBeNull()
  expect(api.get).not.toHaveBeenCalled()
})

test('requires a signed-in account before fetching', () => {
  useSessionUserId.mockReturnValue(null)
  show()
  expect(screen.getByText(/Sign in/)).toBeTruthy()
  expect(api.get).not.toHaveBeenCalled()
  expect(screen.queryByRole('form')).toBeNull()
})

test('mounts read-only reviews on the profile and handles loading and no ratings', async () => {
  show(<TutorProfilePage tutorId={tutorId} />)
  expect(screen.getByText('Loading reviews…')).toBeTruthy()
  expect(await screen.findByText('No reviews yet.')).toBeTruthy()
  expect(screen.getByText('Not yet rated')).toBeTruthy()
  expect(screen.getByText('0 reviews')).toBeTruthy()
  expect(screen.queryByRole('form')).toBeNull()
  expect(screen.queryByRole('navigation')).toBeNull()
})

test('uses server pagination in both directions and protects hidden content', async () => {
  api.get.mockImplementation(async (url, options) => {
    if (url.endsWith('/reputation')) return summary(4.25, 21)
    return options.params.page ? list([{ ...entry, status: 'HIDDEN', comment: 'private' }], 1) : list([entry], 0, true)
  })
  show(<TutorReviewsSection tutorId={tutorId} learningRelationshipId="invalid" />)
  expect(await screen.findByText('Clear examples')).toBeTruthy()
  expect(screen.getByText('4.25 / 5')).toBeTruthy()
  expect(screen.getByText('21 reviews')).toBeTruthy()
  expect(screen.queryByRole('form')).toBeNull()
  expect(screen.getByText('Previous').disabled).toBe(true)
  fireEvent.click(screen.getByText('Next'))
  expect(await screen.findByText('Review hidden')).toBeTruthy()
  expect(screen.queryByText('private')).toBeNull()
  expect(screen.getByText('Page 2')).toBeTruthy()
  expect(screen.getByText('Next').disabled).toBe(true)
  fireEvent.click(screen.getByText('Previous'))
  expect(await screen.findByText('Clear examples')).toBeTruthy()
})

test('retries a failed request without losing the successful response', async () => {
  api.get.mockRejectedValueOnce({ response: { status: 503 } })
  show()
  expect((await screen.findByRole('alert')).textContent).toMatch(/temporarily unavailable/)
  fireEvent.click(screen.getByText('Try again'))
  expect(await screen.findByText('Not yet rated')).toBeTruthy()
  expect(screen.getByText('No reviews yet.')).toBeTruthy()
  expect(api.get).toHaveBeenCalledTimes(3)
})

test('posts once from the profile and refreshes both the first page and average', async () => {
  const pending = Promise.withResolvers()
  api.post.mockReturnValueOnce(pending.promise)
  show(<TutorProfilePage tutorId={tutorId} learningRelationshipId={relationship} />)
  await screen.findByText('No reviews yet.')
  expect(screen.getByText('Submit review').disabled).toBe(true)
  expect(screen.getAllByRole('radio')).toHaveLength(5)
  fireEvent.click(screen.getByLabelText('4 stars'))
  const comment = screen.getByLabelText('Comment (optional)')
  expect(comment.maxLength).toBe(10000)
  fireEvent.change(comment, { target: { value: entry.comment } })
  const form = screen.getByRole('form')
  fireEvent.submit(form)
  fireEvent.submit(form)
  expect((await screen.findByText('Submitting…')).disabled).toBe(true)
  expect(api.post).toHaveBeenCalledTimes(1)
  expect(api.post).toHaveBeenCalledWith('/api/v1/reviews', {
    learningRelationshipId: relationship, rating: 4, comment: entry.comment,
  })
  api.get.mockImplementation(async url => url.endsWith('/reputation') ? summary(4, 1) : list([entry]))
  pending.resolve({ data: entry })
  expect(await screen.findByText('Thank you for your review.')).toBeTruthy()
  expect(await screen.findByText('Clear examples')).toBeTruthy()
  expect(screen.getByText('1 review')).toBeTruthy()
  expect(screen.queryByRole('form')).toBeNull()
  expect(api.get).toHaveBeenCalledTimes(4)
})

test.each([[403, /completed session/], [409, /already reviewed/], [503, /temporarily unavailable/]])(
  'handles submission error %i without leaking details or retrying automatically', async (status, message) => {
    api.post.mockRejectedValueOnce({ response: { status, data: { detail: 'sensitive' } } })
    show()
    fireEvent.click(screen.getByLabelText('1 star'))
    fireEvent.click(screen.getByText('Submit review'))
    const alert = await screen.findByRole('alert')
    expect(alert.textContent).toMatch(message)
    expect(alert.textContent).not.toContain('sensitive')
    expect(api.post).toHaveBeenCalledTimes(1)
    if (status === 409) expect(screen.queryByRole('form')).toBeNull()
    else await waitFor(() => expect(screen.getByText('Submit review').disabled).toBe(false))
  },
)

test('discards drafts and reloads when the authenticated learner changes', async () => {
  const page = () => <QueryClientProvider client={client}>
    <TutorReviewsSection tutorId={tutorId} learningRelationshipId={relationship} />
  </QueryClientProvider>
  const view = render(page())
  await screen.findByText('No reviews yet.')
  fireEvent.click(screen.getByLabelText('5 stars'))
  fireEvent.change(screen.getByLabelText('Comment (optional)'), { target: { value: 'Private draft' } })
  useSessionUserId.mockReturnValue('another-learner')
  view.rerender(page())
  expect(screen.getByText('Submit review').disabled).toBe(true)
  expect(screen.getByLabelText('Comment (optional)').value).toBe('')
  await waitFor(() => expect(api.get).toHaveBeenCalledTimes(4))
})

test('preserves the draft for a manual retry after a transient error', async () => {
  api.post.mockRejectedValueOnce({ response: { status: 503 } }).mockResolvedValueOnce({ data: entry })
  show()
  fireEvent.click(screen.getByLabelText('4 stars'))
  fireEvent.change(screen.getByLabelText('Comment (optional)'), { target: { value: entry.comment } })
  fireEvent.click(screen.getByText('Submit review'))
  await screen.findByRole('alert')
  expect(screen.getByLabelText('Comment (optional)').value).toBe(entry.comment)
  fireEvent.click(screen.getByText('Submit review'))
  expect(await screen.findByText('Thank you for your review.')).toBeTruthy()
  expect(api.post).toHaveBeenCalledTimes(2)
  expect(api.post.mock.calls[0]).toEqual(api.post.mock.calls[1])
})
