import React, { createElement } from 'react'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'

const mocks = vi.hoisted(() => ({
  useAccountMode: vi.fn(),
  useSessionUserId: vi.fn(),
  useRemoteFeed: vi.fn(),
}))

vi.mock('@/features/account-mode/model/accountMode', () => ({ useAccountMode: mocks.useAccountMode }))
vi.mock('@/entities/profile', () => ({ useSessionUserId: mocks.useSessionUserId }))
vi.mock('@/entities/opportunity', () => ({
  addOffer: vi.fn(),
  getApplications: vi.fn(() => []),
  getRecommendedOpportunities: vi.fn(() => []),
  useOffers: vi.fn(() => []),
}))
vi.mock('@/features/feed', () => ({
  useFeedPosts: vi.fn(() => []),
  useRemoteFeed: mocks.useRemoteFeed,
}))
vi.mock('@/entities/user', () => ({
  getCurrentUser: vi.fn(() => ({ id: 'me', initials: 'TN' })),
  getSuggestedPeople: vi.fn(() => []),
}))
vi.mock('@/features/apply-opportunity', () => ({ ApplyOpportunityModal: () => null }))
vi.mock('@/widgets/home-sidebar/ui/PeopleYouMayKnow', () => ({ PeopleYouMayKnow: () => null }))
vi.mock('@/widgets/app-header', () => ({ AppHeader: () => null, NAV_IDS: { HOME: 'home' } }))
vi.mock('@/widgets/home-feed', () => ({ HomeFeed: () => null }))
vi.mock('@/widgets/home-layout', () => ({ HomeLayout: ({ center }) => center }))
vi.mock('@/widgets/home-sidebar', () => ({ HomeSidebar: () => null }))
vi.mock('@/widgets/profile-sidebar', () => ({ ProfileSidebar: () => null }))

import { HomePage } from '@/pages/home/ui/HomePage'

const originalReact = globalThis.React

function renderHome(account, sessionUserId) {
  mocks.useAccountMode.mockReturnValue(account)
  mocks.useSessionUserId.mockReturnValue(sessionUserId)
  mocks.useRemoteFeed.mockReturnValue({ status: 'ready', items: [], hasMore: false })
  return renderToStaticMarkup(createElement(HomePage))
}

describe('HomePage Feed viewer key', () => {
  beforeEach(() => {
    globalThis.React = React
    vi.clearAllMocks()
  })

  afterEach(() => {
    if (originalReact === undefined) delete globalThis.React
    else globalThis.React = originalReact
  })

  test('uses the authenticated Identity subject instead of the display fallback id', () => {
    renderHome({ source: 'authenticated', mode: 'LEARNER', user: { id: 'me' } }, 'actor-a')

    expect(mocks.useRemoteFeed).toHaveBeenCalledWith({ viewerId: 'actor-a' })
  })

  test('clears the viewer key after logout instead of using a sample id', () => {
    renderHome({ source: 'unauthenticated', mode: 'LEARNER', user: { id: 'u-1' } }, null)

    expect(mocks.useRemoteFeed).toHaveBeenCalledWith({ viewerId: null })
  })
})
