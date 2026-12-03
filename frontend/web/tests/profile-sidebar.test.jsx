import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { marketplaceKeys, useMyOffers } from '@/entities/opportunity'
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
  return { ...actual, useSessionUserId: () => 'user-1', useMyProfile: () => ({ profile: state.profile }), useAvatarImage: () => ({ src: null, onError() {}, onLoad() {} }) }
})

import { HomeActivity } from '@/widgets/profile-sidebar/ui/HomeActivity'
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

function renderSidebar(user, client = new QueryClient({ defaultOptions: { queries: { retry: false } } })) {
  return renderToStaticMarkup(
    <QueryClientProvider client={client}><MemoryRouter>
      <ProfileSidebar user={user} requestCount={2} />
    </MemoryRouter></QueryClientProvider>,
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
  expect(markup).not.toContain('Complete learner profile')
  expect(markup).toContain('Create Request')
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
  expect(markup).not.toContain('Your listed rate') // context widgets belong to the right rail
  expect(markup).toContain('View My Profile')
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
  expect(markup).not.toContain('Your listed rate')
  expect(markup).not.toContain('>Verified<')
})

// FE-DATA-01 coverage follows the summary that remains in the right rail.
function CachedActivity() {
  const offers = useMyOffers()
  return <HomeActivity offers={offers} />
}
function renderActivity(client) {
  return renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter><CachedActivity /></MemoryRouter></QueryClientProvider>)
}
test('FE-DATA-01: right summary reads the user-scoped My Applications cache', () => {
  const client = new QueryClient()
  client.setQueryData(marketplaceKeys.myOffers('user-1'), Array.from({ length: 7 }, (_, id) => ({ id, status: 'PENDING' })))
  client.setQueryData(marketplaceKeys.myOffers('another-user'), [{ id: 'other' }])
  const markup = renderActivity(client)
  expect(markup).toContain('>7</dd>')
  expect(markup).not.toContain('>1</dd>')
})
test('right summary distinguishes loading, unavailable and a real empty result', () => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false } } })
  expect(renderActivity(client)).toContain('Loading application summary…')
  client.setQueryData(marketplaceKeys.myOffers('user-1'), [])
  expect(renderActivity(client)).toContain('>0</dd>')
  client.getQueryCache().find({ queryKey: marketplaceKeys.myOffers('user-1') }).setState({ status: 'error', fetchStatus: 'idle', error: new Error('Unavailable') })
  const unavailable = renderActivity(client)
  expect(unavailable).toContain('Application summary unavailable.')
  expect(unavailable).not.toContain('>0</dd>')
})
test('Learner Workspace offers completion only when incomplete and no duplicate page navigation', () => {
  state.mode = 'learner'
  state.profile = { fullName: 'Learner', learner: { missingFields: ['currentGrade'] } }
  const markup = renderSidebar(learner)
  expect(markup).toContain('Complete learner profile')
  expect(markup).toContain('Create Request')
  for (const label of ['My Applications', 'My Teaching', 'My Requests', 'My Learning', 'My Network', 'Find Requests', 'Saved Posts']) expect(markup).not.toContain(label)
})

test('Profile and Workspace share one natural-height card, with footer outside it', () => {
  state.mode = 'tutor'
  state.profile = { fullName: 'Tutor', tutor: { verificationStatus: 'VERIFIED' } }
  const markup = renderSidebar(tutor)
  expect((markup.match(/<section/g) ?? []).length).toBe(1)
  expect(markup).toMatch(/Personal workspace[\s\S]*<\/section><\/div><footer/)
  expect(markup).toContain('border-t border-stone-200')
  expect(markup).not.toContain('rounded-lg font-semibold transition-colors disabled:cursor-not-allowed')
})
