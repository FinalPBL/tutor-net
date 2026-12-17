/** @vitest-environment happy-dom */
import React from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'

vi.mock('@/features/account-mode/model/accountMode', () => ({
  useAccountMode: () => ({ user: { id: 'learner-1', name: 'Learner One' } }),
}))
vi.mock('@/entities/profile', async importOriginal => {
  const actual = await importOriginal()
  return {
    ...actual,
    useMyProfile: () => ({ profile: {
      fullName: 'Learner One',
      learner: { currentGrade: 'Grade 8', visibility: 'PUBLIC', missingFields: [] },
    } }),
  }
})
vi.mock('@/features/opportunity-search/model/useRemoteTutorSearch', () => ({
  useRemoteTutorSearch: () => ({ catalog: { data: null }, tutorSearch: { data: undefined } }),
}))
vi.mock('@/features/create-tutor-request', () => ({
  CreateTutorRequestModal: () => <div role="dialog" aria-label="Create tutor request form" />,
}))

import { LearnerActionPage } from '@/pages/onboarding/ui/LearnerActionPage'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

describe('learner request page availability copy', () => {
  it('describes Marketplace API availability without claiming the contract is unmapped', () => {
    render(<MemoryRouter><LearnerActionPage action="create-request" /></MemoryRouter>)

    expect(screen.getByRole('heading', { name: 'Post Learning Request' })).not.toBeNull()
    expect(screen.getByText('Request submission uses the Marketplace API and requires an available API Gateway route.')).not.toBeNull()
    expect(screen.queryByText(/published Marketplace contract is mapped/)).toBeNull()
    expect(screen.getByRole('dialog', { name: 'Create tutor request form' })).not.toBeNull()
  })
})
