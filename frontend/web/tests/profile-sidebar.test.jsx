import React from 'react'
import { beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'

const state = vi.hoisted(() => ({
  mode: 'learner',
  profile: null,
}))

beforeEach(() => vi.stubGlobal('React', React))

vi.mock('@/features/account-mode/model/accountMode', () => ({
  useAccountMode: () => ({ mode: state.mode }),
}))
// Learner details come from the Profile Service (useMyProfile); no local workspace.
vi.mock('@/entities/profile', async () => {
  const actual = await vi.importActual('@/entities/profile/model/profileView')
  return { ...actual, useMyProfile: () => ({ profile: state.profile }), useAvatarImage: () => ({ src: null, onError() {}, onLoad() {} }) }
})

import { ProfileSidebar } from '@/widgets/profile-sidebar/ui/ProfileSidebar'

const learner = { id: 'user-1', name: 'Learner User', initials: 'LU', location: 'Da Nang', listedRate: undefined }
const tutor = {
  id: 'user-1',
  name: 'Tutor User',
  initials: 'TU',
  verificationStatus: 'VERIFIED',
  headline: 'Tutor Grade 6-9 · 2+ yrs exp',
  location: 'Da Nang',
  subjects: ['math'],
  rating: 4.9,
  reviewCount: 32,
  isOpenForRequests: true,
  listedRate: { min: 150000, max: 200000, currency: 'VND', unit: 'session' },
}

function renderSidebar(user) {
  return renderToStaticMarkup(
    <MemoryRouter>
      <ProfileSidebar user={user} requestCount={2} />
    </MemoryRouter>,
  )
}

test('learner mode hides tutor-only profile information', () => {
  state.mode = 'learner'
  state.profile = null
  const markup = renderSidebar(learner)

  expect(markup).toContain('Learner')
  expect(markup).not.toMatch(/Complete —|required details/) // nothing claimed before the profile loads
  expect(markup).not.toContain('Your listed rate')
  expect(markup).not.toContain('rating')
  expect(markup).not.toContain('Open for new requests')
  expect(markup).not.toContain('Math')
})

test('learner mode shows existing learner fields and completion action', () => {
  state.mode = 'learner'
  state.profile = {
    userId: 'user-1', fullName: 'Profile Learner', location: { id: 'l-1', province: 'Da Nang', district: 'Hai Chau' },
    learner: { currentGrade: 'Grade 8', visibility: 'PUBLIC', missingFields: [] },
  }
  const markup = renderSidebar(learner)

  expect(markup).toContain('Profile Learner')
  expect(markup).toContain('Grade 8')
  expect(markup).toContain('Hai Chau, Da Nang')
  expect(markup).toContain('Edit learner profile')
  expect(markup).not.toContain('Your listed rate')
})

test('tutor mode shows the Profile Service tutor section, never mock rating or subjects', () => {
  state.mode = 'tutor'
  state.profile = {
    userId: 'user-1', fullName: 'Profile Tutor', location: { id: 'l-1', province: 'Da Nang', district: 'Hai Chau' },
    tutor: { verificationStatus: 'VERIFIED', rates: [{ id: 'r-2', billingUnit: 'SESSION', amount: 150000 }, { id: 'r-1', billingUnit: 'HOUR', amount: 200000 }] },
  }
  const markup = renderSidebar(tutor)

  expect(markup).toContain('Profile Tutor')
  expect(markup).toContain('Verified')
  expect(markup).toContain('>Verified<')
  expect(markup).toContain('Hai Chau, Da Nang')
  expect(markup).toContain('200,000 VND / hour') // the hourly rate is the listed one
  expect(markup).toContain('Your listed rate')
  // Rating (Review Service) and headline/subjects have no source in the Profile contract.
  expect(markup).not.toContain('4.9')
  expect(markup).not.toContain('Open for new requests')
  expect(markup).not.toContain('Math')
})

test('tutor mode without a tutor extension invites the tutor to set it up', () => {
  state.mode = 'tutor'
  state.profile = { userId: 'user-1', fullName: 'New Tutor', location: null, tutor: null }
  const markup = renderSidebar(tutor)

  expect(markup).toContain('Set up tutor profile')
  expect(markup).toContain('Rate not added yet')
  expect(markup).not.toContain('>Verified<')
})
