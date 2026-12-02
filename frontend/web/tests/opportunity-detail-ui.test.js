import { afterEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { OfferStatusBlock } from '@/features/send-offer'
import { getOpportunityViewState } from '@/entities/opportunity'
import { OFFER_STATUS, OPPORTUNITY_STATUS } from '@/shared/constants'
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

