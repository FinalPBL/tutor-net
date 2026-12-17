/** @vitest-environment happy-dom */
import React from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MemoryRouter } from 'react-router-dom'

const listGrades = vi.hoisted(() => vi.fn())
const listSubjects = vi.hoisted(() => vi.fn())
const searchTutors = vi.hoisted(() => vi.fn())
vi.mock('@/entities/skill/api/catalogApi', () => ({ listGrades, listSubjects }))
vi.mock('@/features/opportunity-search/api/searchApi', () => ({ searchTutors }))
vi.mock('@/features/account-mode/model/accountMode', () => ({ useAccountMode: () => ({ user: { id: 'learner-1' } }) }))
vi.mock('@/entities/profile', async importOriginal => {
  const actual = await importOriginal()
  return { ...actual, useMyProfile: () => ({ profile: {
    fullName: 'Learner One',
    learner: { currentGrade: 'Grade 8', visibility: 'PUBLIC', missingFields: [] },
  } }) }
})

import { LearnerActionPage } from '@/pages/onboarding/ui/LearnerActionPage'

const SUBJECT_ID = '4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'
const GRADE_ID = '9c8d2a0e-46b5-4e9e-8f6b-2b8742a5dc2f'
const tutor = { id: 'tutor-1', profile: { fullName: 'Tutor One', bio: 'Math tutor', modes: ['ONLINE'], rates: [{ amount: 150000, currency: 'VND', billingUnit: 'HOUR' }] }, skills: { capabilities: [{ subjectId: SUBJECT_ID }] }, reputation: { averageRating: 4.5, reviewCount: 12 } }

let client
function renderPage() {
  return render(<QueryClientProvider client={client}><MemoryRouter><LearnerActionPage action="find-tutors" /></MemoryRouter></QueryClientProvider>)
}

beforeEach(() => {
  vi.stubGlobal('React', React)
  client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  listSubjects.mockReset().mockResolvedValue([{ id: SUBJECT_ID, name: 'Mathematics' }])
  listGrades.mockReset().mockResolvedValue([{ id: GRADE_ID, name: 'Grade 8' }])
  searchTutors.mockReset().mockResolvedValue({ items: [tutor], page: 0, size: 20, hasNext: false })
})
afterEach(() => { cleanup(); client.clear(); vi.unstubAllGlobals() })

describe('learner tutor search page', () => {
  it('loads contract-backed tutor cards and sends selected catalog UUIDs plus the next page', async () => {
    searchTutors.mockImplementation(async filters => ({ items: [tutor], page: filters.page, size: 20, hasNext: true }))
    renderPage()

    expect(screen.getByText('Loading tutors…')).not.toBeNull()
    await screen.findByText('Tutor One')
    expect(searchTutors).toHaveBeenCalledWith({ page: 0, size: 20 })
    expect(screen.getByRole('option', { name: 'Mathematics' })).not.toBeNull()
    expect(screen.getByText('150000 VND / hour')).not.toBeNull()

    fireEvent.change(screen.getByLabelText('Subject'), { target: { value: SUBJECT_ID } })
    fireEvent.change(screen.getByLabelText('Grade'), { target: { value: GRADE_ID } })
    await waitFor(() => expect(searchTutors).toHaveBeenLastCalledWith({ subjectId: [SUBJECT_ID], gradeId: [GRADE_ID], page: 0, size: 20 }))
    await screen.findByText('Tutor One')

    fireEvent.click(screen.getByRole('button', { name: 'Next' }))
    await waitFor(() => expect(searchTutors).toHaveBeenLastCalledWith({ subjectId: [SUBJECT_ID], gradeId: [GRADE_ID], page: 1, size: 20 }))
    expect(await screen.findByText('Page 2')).not.toBeNull()
  })

  it('renders a successful empty result without substituting sample tutors', async () => {
    searchTutors.mockResolvedValue({ items: [], page: 0, size: 20, hasNext: false })
    renderPage()
    await waitFor(() => expect(screen.getByText('No tutors match these filters.')).not.toBeNull())
    expect(screen.queryByText('Tutor One')).toBeNull()
  })

  it('explains authorization errors and allows the learner to retry', async () => {
    searchTutors.mockRejectedValueOnce(Object.assign(new Error('forbidden'), { response: { status: 403 } }))
      .mockResolvedValueOnce({ items: [tutor], page: 0, size: 20, hasNext: false })
    renderPage()
    expect(await screen.findByRole('alert')).toHaveProperty('textContent', expect.stringContaining('not permitted'))
    fireEvent.click(screen.getByRole('button', { name: 'Retry tutor search' }))
    expect(await screen.findByText('Tutor One')).not.toBeNull()
    expect(searchTutors).toHaveBeenCalledTimes(2)
  })
})
