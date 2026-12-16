/** @vitest-environment happy-dom */
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'

const requestAssistantRecommendations = vi.hoisted(() => vi.fn())
vi.mock('@/entities/assistant/api/assistantApi', () => ({ requestAssistantRecommendations }))

import { AssistantPage } from '@/pages/assistant'

beforeEach(() => {
  requestAssistantRecommendations.mockReset()
})
afterEach(() => { cleanup(); vi.restoreAllMocks() })

function renderPage() {
  return render(<MemoryRouter><AssistantPage /></MemoryRouter>)
}

test('submits the authenticated assistant question and renders MATCHES without fixture data', async () => {
  requestAssistantRecommendations.mockResolvedValue({
    outcome: 'MATCHES',
    items: [{ tutorUserId: '22222222-2222-4222-8222-222222222222', score: 0.91 }],
    unavailableReasons: [],
    clarificationCodes: [],
  })
  renderPage()

  fireEvent.change(screen.getByLabelText('Selected opportunity ID'), { target: { value: '11111111-1111-4111-8111-111111111111' } })
  fireEvent.change(screen.getByLabelText('Question'), { target: { value: 'Find a patient maths tutor' } })
  fireEvent.click(screen.getByRole('button', { name: 'Get tutor recommendations' }))

  expect(screen.getByRole('status').textContent).toContain('Finding tutors')
  await waitFor(() => expect(screen.getByText('Recommendations ready').textContent).toBe('Recommendations ready'))
  expect(screen.getByText('22222222-2222-4222-8222-222222222222').textContent).toBe('22222222-2222-4222-8222-222222222222')
  expect(requestAssistantRecommendations).toHaveBeenCalledWith({
    mode: 'QUESTION',
    selectedOpportunityId: '11111111-1111-4111-8111-111111111111',
    question: 'Find a patient maths tutor',
  })
})

test('renders unavailable recovery and retries the same request', async () => {
  requestAssistantRecommendations
    .mockRejectedValueOnce(Object.assign(new Error('unavailable'), { response: { status: 503 } }))
    .mockResolvedValueOnce({ outcome: 'NO_MATCHES', items: [], unavailableReasons: [], clarificationCodes: [] })
  renderPage()
  fireEvent.change(screen.getByLabelText('Selected opportunity ID'), { target: { value: '11111111-1111-4111-8111-111111111111' } })
  fireEvent.change(screen.getByLabelText('Question'), { target: { value: 'Find a tutor' } })
  fireEvent.click(screen.getByRole('button', { name: 'Get tutor recommendations' }))
  await waitFor(() => expect(screen.getByRole('alert').textContent).toContain('Assistant is temporarily unavailable'))
  fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
  await waitFor(() => expect(screen.getByText('No matching tutors were found').textContent).toBe('No matching tutors were found'))
  expect(requestAssistantRecommendations).toHaveBeenCalledTimes(2)
})
