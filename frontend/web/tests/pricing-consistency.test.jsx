import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { getAcceptedOffer, getApplications, OpportunityCardBody } from '@/entities/opportunity'
import { OfferSummary } from '@/features/send-offer'
import { getFeedPosts } from '@/entities/post'

beforeEach(() => { vi.stubGlobal('React', React) })
afterEach(() => vi.unstubAllGlobals())
const render = element => renderToStaticMarkup(element)
const post = () => getFeedPosts().find(item => item.request?.id === 'opportunity-feed-1')
test('accepted price comes from the matching accepted application, never the request budget', () => {
  const offer = getApplications()[0]
  expect(getAcceptedOffer(offer.opportunityId, [offer])).toBe(offer)
  expect(offer.rate.min).toBe(150000)
  expect(post().request.rate.max).toBe(200000)
  for (const status of ['PENDING', 'REJECTED', 'WITHDRAWN']) {
    expect(getAcceptedOffer(offer.opportunityId, [{ ...offer, status }])).toBeUndefined()
  }
  expect(getAcceptedOffer('different-request', [offer])).toBeUndefined()
  expect(getAcceptedOffer(offer.opportunityId, [{ ...offer, rate: undefined }])).toBeUndefined()
})
test('detail labels budget and accepted offer while application summaries label the tutor rate', () => {
  const offer = getApplications()[0]
  const markup = render(<OpportunityCardBody opportunity={post().request} offer={offer} headingAs="h1" />)
  expect(markup).toContain('Parent’s budget:')
  expect(markup).toContain('150k–200k ₫ / session')
  expect(markup).toContain('Accepted offer')
  expect(render(<OfferSummary offer={offer} />)).toContain('Accepted offer')
  expect(render(<OfferSummary offer={{ ...offer, status: 'PENDING' }} />)).toContain('Your offer')
  expect(render(<OfferSummary offer={offer} showAcceptedLabel={false} />)).toContain('Your offer')
})