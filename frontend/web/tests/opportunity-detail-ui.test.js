import { afterEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { OfferStatusBlock } from '@/features/send-offer'
import { getOpportunityViewState } from '@/entities/opportunity'
import { OFFER_STATUS, OPPORTUNITY_STATUS } from '@/shared/constants'
import { ProfileMatchCard } from '@/pages/opportunity-detail/ui/ProfileMatchCard'
import { RequestSkeleton } from '@/shared/ui'
import { getGroupedFilters, INITIAL_OPPORTUNITY_FILTERS } from '@/features/opportunity-filter'

afterEach(() => vi.unstubAllGlobals())

test.each([OFFER_STATUS.PENDING, OFFER_STATUS.ACCEPTED])('%s displays full sent summary without a duplicate badge', status => {
  vi.stubGlobal('React', React)
  const offer = { status, rate: { min: 150000, max: 150000, currency: 'VND', unit: 'session' }, message: 'I can teach every Monday evening.', appliedAgo: 'Applied 2d ago' }
  const viewState = getOpportunityViewState({ status: OPPORTUNITY_STATUS.OPEN }, offer)
  const markup = renderToStaticMarkup(React.createElement(OfferStatusBlock, { viewState, offer, showBadge: false }))
  expect(markup).toContain('150k ₫ / session')
  expect(markup).toContain(offer.message)
  expect(markup).toContain(offer.appliedAgo.replace(/^Applied\s+/i, ''))
  expect(markup).not.toContain('role="status"')
  expect(markup).toContain(status === OFFER_STATUS.ACCEPTED ? '>Message</button>' : 'Withdraw')
})

test('match card shows six checks or warnings and one summary', () => {
  vi.stubGlobal('React', React)
  const markup = renderToStaticMarkup(React.createElement(ProfileMatchCard, { opportunity: {}, tutorProfile: {} }))
  expect(markup).toContain('0 of 6 match')
  expect(markup.match(/aria-label="Mismatch"/g)).toHaveLength(6)
})

test('detail loading state provides an accessible skeleton', () => {
  vi.stubGlobal('React', React)
  const markup = renderToStaticMarkup(React.createElement(RequestSkeleton, { variant: 'detail' }))
  expect(markup).toContain('aria-label="Loading request"')
  expect(markup).toContain('animate-pulse')
})

test('budget chips use sentence-case bounds for preset and custom values', () => {
  for (const preset of ['', 'under-150']) {
    expect(getGroupedFilters({ ...INITIAL_OPPORTUNITY_FILTERS, budgetPreset: preset, budgetMax: '150000' })[0].label).toBe('Budget: up to 150k ₫')
  }
  expect(getGroupedFilters({ ...INITIAL_OPPORTUNITY_FILTERS, budgetMin: '150500' })[0].label).toBe('Budget: from 150.5k ₫')
})

test('detail route renders the poster, offer badge and post status once', async () => {
  vi.stubGlobal('React', React)
  const { createMemoryRouter, RouterProvider } = await import('react-router-dom')
  const { OpportunityDetailPage } = await import('@/pages/opportunity-detail')
  const { getFeedPosts } = await import('@/entities/post')
  const post = getFeedPosts().find(item => item.request?.id === 'opportunity-feed-1')
  const router = createMemoryRouter([{
    path: '/opportunity/:opportunityId',
    loader: () => post,
    element: React.createElement(OpportunityDetailPage),
  }], { initialEntries: ['/opportunity/opportunity-feed-1?search=Math&sort=rate'] })
  await vi.waitFor(() => expect(router.state.initialized).toBe(true))
  const markup = renderToStaticMarkup(React.createElement(RouterProvider, { router }))
  expect(markup.match(/Mai Tran/g)).toHaveLength(1)
  expect(markup.match(/data-opportunity-body/g)).toHaveLength(1)
  expect(markup.match(/>Accepted</g)).toHaveLength(1)
  expect(markup.match(/MATCHED/g)).toHaveLength(1)
  expect(markup).not.toContain('Your listed rate')
  expect(markup).toContain('I can help with exam preparation.')
  router.dispose()
})
