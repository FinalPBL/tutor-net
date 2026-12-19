import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { act, cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { QueryClientProvider } from '@tanstack/react-query'
import { queryClient } from '@/shared/api/queryClient'
import { ApplicantOffersPanel } from '@/features/request-applicants'

const marketplace = vi.hoisted(() => ({
  getOpportunity: vi.fn(),
  OPPORTUNITY_OFFERS_PAGE_SIZE: 20,
  getOpportunityOffersPage: vi.fn(),
  saveOpportunityOffer: vi.fn(),
  unsaveOpportunityOffer: vi.fn(),
}))

vi.mock('@/entities/opportunity/api/marketplaceApi', () => marketplace)
vi.mock('@/entities/profile/model/profileQueries', () => ({
  getSessionUserId: () => 'learner-1',
  useSessionUserId: () => 'learner-1',
}))

const opportunityId = '00000000-0000-4000-8000-000000000001'
const firstOffer = {
  id: '00000000-0000-4000-8000-000000000002',
  opportunityId,
  tutorUserId: '00000000-0000-4000-8000-000000000003',
  message: 'I can help with algebra.',
  status: 'PENDING',
  createdAt: '2026-12-18T09:00:00Z',
  updatedAt: '2026-12-18T09:00:00Z',
  savedByLearner: false,
}

beforeEach(() => {
  queryClient.clear()
  marketplace.getOpportunityOffersPage.mockReset()
  marketplace.saveOpportunityOffer.mockReset()
  marketplace.unsaveOpportunityOffer.mockReset()
})

afterEach(() => {
  cleanup()
  queryClient.clear()
})

function renderPanel() {
  return render(<QueryClientProvider client={queryClient}>
    <ApplicantOffersPanel opportunityId={opportunityId} opportunityTitle="Algebra tutoring" />
  </QueryClientProvider>)
}

test('uses server saved state by offer id and only changes it after a confirmed save', async () => {
  const savedOnSecondPage = { ...firstOffer, id: '00000000-0000-4000-8000-000000000004', message: 'I have already been saved.', savedByLearner: true }
  marketplace.getOpportunityOffersPage
    .mockResolvedValueOnce({ items: [firstOffer], page: 0, size: 1, hasNext: true })
    .mockResolvedValueOnce({ items: [savedOnSecondPage], page: 1, size: 1, hasNext: false })
  let confirmSave
  marketplace.saveOpportunityOffer.mockReturnValue(new Promise(resolve => { confirmSave = resolve }))
  marketplace.unsaveOpportunityOffer.mockResolvedValue(undefined)

  renderPanel()

  const save = await screen.findByRole('button', { name: 'Save applicant' })
  expect(save.getAttribute('aria-pressed')).toBe('false')
  fireEvent.click(save)
  await waitFor(() => expect(marketplace.saveOpportunityOffer).toHaveBeenCalledWith(opportunityId, firstOffer.id, expect.any(Object)))
  expect(screen.getByRole('button', { name: 'Save applicant' }).getAttribute('aria-pressed')).toBe('false')
  expect(screen.getByRole('button', { name: 'Save applicant' }).disabled).toBe(true)
  await act(async () => { confirmSave() })
  expect((await screen.findByRole('button', { name: 'Remove saved applicant' })).getAttribute('aria-pressed')).toBe('true')
  expect(screen.getByText('Offer status: PENDING')).toBeTruthy()

  fireEvent.click(screen.getByRole('button', { name: 'Remove saved applicant' }))
  await waitFor(() => expect(marketplace.unsaveOpportunityOffer).toHaveBeenCalledWith(opportunityId, firstOffer.id, expect.any(Object)))
  expect((await screen.findByRole('button', { name: 'Save applicant' })).getAttribute('aria-pressed')).toBe('false')
  expect(screen.getByText('Offer status: PENDING')).toBeTruthy()

  fireEvent.click(screen.getByRole('button', { name: 'Load more applicants' }))
  expect((await screen.findByText(savedOnSecondPage.message)).textContent).toBe(savedOnSecondPage.message)
  expect(screen.getAllByRole('button', { name: 'Remove saved applicant' })).toHaveLength(2)
  expect(marketplace.getOpportunityOffersPage).toHaveBeenCalledTimes(2)
})

test('keeps an applicant unsaved and shows an owner error when save is forbidden', async () => {
  marketplace.getOpportunityOffersPage.mockResolvedValue({ items: [firstOffer], page: 0, size: 20, hasNext: false })
  marketplace.saveOpportunityOffer.mockRejectedValue({ response: { status: 403, data: { code: 'FORBIDDEN' } } })

  renderPanel()
  fireEvent.click(await screen.findByRole('button', { name: 'Save applicant' }))

  expect((await screen.findByRole('alert')).textContent).toContain('You can save applicants only on your own request.')
  expect(screen.getByRole('button', { name: 'Save applicant' }).getAttribute('aria-pressed')).toBe('false')
})

test.each([
  [401, 'Your session expired. Sign in again to manage applicants.'],
  [403, 'You can view applicants only for your own request.'],
  [404, 'This request or applicant is no longer available. Refresh the applicant list.'],
  [422, 'The applicant page request was invalid. Please try again.'],
])('shows an honest applicant-list error for HTTP %i with a retry action', async (status, message) => {
  marketplace.getOpportunityOffersPage.mockRejectedValue({ response: { status, data: { code: 'REQUEST_FAILED' } } })

  renderPanel()

  expect((await screen.findByRole('alert')).textContent).toContain(message)
  expect(screen.getByRole('button', { name: 'Try again' })).toBeTruthy()
})
