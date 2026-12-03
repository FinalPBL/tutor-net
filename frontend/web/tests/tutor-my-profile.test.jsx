import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'

// Tutor My Profile renders the Profile Service response (GET /profiles/me, tutor section); no local
// draft is read. Network hooks are replaced at the entity boundary.
const state = vi.hoisted(() => ({ profile: null }))
vi.mock('@/entities/profile', async () => {
  const actual = await vi.importActual('@/entities/profile')
  return {
    ...actual,
    useMyProfile: () => ({ profile: state.profile, userId: 'tutor-1', isPending: !state.profile, isError: false }),
    useCurrentAccount: () => ({ data: { userId: 'tutor-1', email: 'tutor@example.test' }, isPending: false }),
    useAvatarImage: () => ({ src: null, onError() {}, onLoad() {} }),
    useEducations: () => ({ data: [], isSuccess: true, isPending: false, isError: false }),
  }
})
vi.mock('@/features/account-mode/model/accountMode', () => ({ useAccountMode: () => ({ mode: 'tutor', user: { roles: ['TUTOR'] } }) }))

import { TutorMyProfile } from '@/pages/my-profile/ui/TutorMyProfile'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => { vi.unstubAllGlobals() })

const account = { mode: 'tutor', source: 'authenticated', user: { name: 'Account', initials: 'AC', roles: ['TUTOR'] } }
function render(profile) {
  state.profile = profile
  const client = new QueryClient({ defaultOptions: { queries: { enabled: false, retry: false } } })
  return renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter><TutorMyProfile account={account} /></MemoryRouter></QueryClientProvider>)
}

const PROFILE = {
  userId: 'tutor-1', fullName: 'Tutor One', bio: 'Patient teaching.', avatarUrl: null,
  location: { id: 'l-1', province: 'Da Nang', district: 'Hai Chau' }, educations: [],
  tutor: {
    experienceYears: 4, teachingMode: 'BOTH', verificationStatus: 'PENDING', visibility: 'PUBLIC', missingFields: [],
    experiences: [{ id: 'e-1', title: 'Math tutor', organization: 'Center A', startDate: '2022-01-01', endDate: null, description: null }],
    certificates: [{ id: 'c-1', certificateName: 'IELTS 8.0', issuer: 'British Council', verificationStatus: 'VERIFIED', fileUrl: '/api/v1/tutors/tutor-1/certificates/c-1/file' }],
    rates: [{ id: 'r-1', billingUnit: 'HOUR', amount: 200000 }],
    teachingAreas: [{ id: 'l-1', province: 'Da Nang', district: 'Hai Chau' }], currency: 'VND',
  },
}

test('Tutor profile shows the Profile Service tutor section and editing actions', () => {
  const markup = render(PROFILE)
  for (const value of ['aria-label="Profile side panel"', 'Personal information', 'Tutor One', 'tutor@example.test', 'Patient teaching.', 'Teaching information', '4 years', 'Hybrid', 'Hai Chau, Da Nang',
    'Teaching capabilities', 'Rates', '200,000 VND / hour', 'Experience', 'Math tutor', 'Center A', 'Jan 2022 – Present', 'Certificates', 'IELTS 8.0', 'British Council', 'Verified',
    'Verification pending', 'Visible to learners', 'Edit Profile', 'Add experience', 'Add certificate', 'View public profile', 'Change Password', 'Account settings']) expect(markup).toContain(value)
  // Only a REJECTED profile can be sent for review again; BE-013 fields are not offered.
  expect(markup).not.toContain('Request verification again')
  for (const value of ['Tutor Availability', 'Achievements', 'Learner Profile', 'undefined']) expect(markup).not.toContain(value)
})

test('without a tutor extension only the creation form is offered', () => {
  const markup = render({ ...PROFILE, tutor: null })
  expect(markup).toContain('Create tutor profile')
  expect(markup).toContain('Create your tutor profile first.')
  expect(markup).toContain('Create your tutor profile to start verification.')
  expect(markup).not.toContain('Add experience')
  expect(markup).not.toContain('View public profile')
})

test('a rejected profile offers a new verification request', () => {
  const markup = render({ ...PROFILE, tutor: { ...PROFILE.tutor, verificationStatus: 'REJECTED', visibility: 'HIDDEN', missingFields: ['fullName'] } })
  expect(markup).toContain('Verification rejected')
  expect(markup).toContain('Request verification again')
  expect(markup).toContain('To show it, add: full name.')
})
