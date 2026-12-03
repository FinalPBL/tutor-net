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
  expect(markup).toContain('0/6 criteria matched')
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
  expect(markup).toContain('Back to requests')
  expect(markup).toContain('<path d="M19 12H5m7-7-7 7 7 7"')
  expect(markup).not.toContain('Request stats')
  expect(markup).toContain('Your application was accepted')
  expect(markup).toContain('Message Parent')
  expect(markup.indexOf('Your application was accepted')).toBeLessThan(markup.indexOf('data-post-header'))
  router.dispose()
})

test.each([
  [{ origin: 'notifications' }, 'Back to notifications'],
  [{ origin: 'messaging' }, 'Back to messaging'],
  [{ requestsReturnTo: '/find-requests?search=Math' }, 'Back to requests'],
  [{ applicationsReturnTo: '/my-applications?status=ACCEPTED' }, 'Back to applications'],
  [{ origin: 'home' }, 'Back to home'],
  [null, 'Back to requests'],
  [{ origin: 'https://example.com' }, 'Back to requests'],
])('detail restores safe source context after router remount: %j', async (state, label) => {
  vi.stubGlobal('React', React)
  const { createMemoryRouter, RouterProvider } = await import('react-router-dom')
  const { OpportunityDetailPage } = await import('@/pages/opportunity-detail')
  const { getPostsForFeed } = await import('@/features/feed')
  const post = getPostsForFeed().find(item => item.request?.id === 'opportunity-feed-1')
  // New router from serializable history state models restored navigation context.
  const entry = JSON.parse(JSON.stringify({ pathname: '/opportunity/opportunity-feed-1', state }))
  const router = createMemoryRouter([{ path: '/opportunity/:id', loader: () => post, element: React.createElement(OpportunityDetailPage) }], { initialEntries: [entry] })
  await vi.waitFor(() => expect(router.state.initialized).toBe(true))
  const markup = renderToStaticMarkup(React.createElement(RouterProvider, { router }))
  expect(markup).toContain(label)
  expect(markup).toContain('Parent’s budget:')
  expect(markup).toContain('150k–200k ₫ / session')
  expect(markup.match(/150k ₫ \/ session/g)).toHaveLength(1)
  const summary = markup.slice(markup.indexOf('aria-label="Accepted application"'))
  expect(summary).toContain('Your application was accepted')
  expect(summary).toContain('Sent')
  expect(summary).toContain('I can help with exam preparation.')
  expect(summary).not.toContain('Your offer</dt>')
  router.dispose()
})

test('offer summary can hide duplicate rate while preserving sent date and message; missing rate has explicit fallback', async () => {
  vi.stubGlobal('React', React)
  const { OfferSummary } = await import('@/features/send-offer')
  const offer = { status: OFFER_STATUS.ACCEPTED, appliedAgo: 'Applied 2d ago', message: 'Keep this application message.' }
  const markup = renderToStaticMarkup(React.createElement(OfferSummary, { offer, showRate: false }))
  expect(markup).toContain('2d ago')
  expect(markup).toContain(offer.message)
  expect(markup).not.toContain('Accepted offer')
  expect(renderToStaticMarkup(React.createElement(OfferSummary, { offer }))).toContain('Offer rate unavailable')
})


test.each(['opportunity-feed-3', 'opportunity-feed-6', 'opportunity-feed-7'])('other states keep their existing detail layout: %s', async id => {
  vi.stubGlobal('React', React)
  const { createMemoryRouter, RouterProvider } = await import('react-router-dom')
  const { OpportunityDetailPage } = await import('@/pages/opportunity-detail')
  const { getPostsForFeed } = await import('@/features/feed')
  const post = getPostsForFeed().find(item => item.request?.id === id)
  expect(post).toBeTruthy()
  const router = createMemoryRouter([{ path: '/detail', loader: () => post, element: React.createElement(OpportunityDetailPage) }], { initialEntries: ['/detail'] })
  await vi.waitFor(() => expect(router.state.initialized).toBe(true))
  const markup = renderToStaticMarkup(React.createElement(RouterProvider, { router }))
  expect(markup).not.toContain('Your application was accepted')
  expect(markup).toContain('Request stats')
  expect(markup).toContain('Parent’s budget:')
  expect(markup).toContain('data-opportunity-body')
  router.dispose()
})
