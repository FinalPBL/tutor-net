import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { getAcceptedOffer, getApplications, OpportunityCardBody } from '@/entities/opportunity'
import { getPostsForFeed } from '@/features/feed'
import { OfferSummary } from '@/features/send-offer'
import { MessagingPage } from '@/pages/messaging'
import { rememberMessagingView, resetMessagingView } from '@/pages/messaging/model/messagingViewState'
import { getConversations, openOpportunityConversation } from '@/entities/conversation'
import { resetConversations } from '@/entities/conversation/model/conversationStore'
import { NETWORK_PEOPLE } from '@/entities/user'

beforeEach(() => { vi.stubGlobal('React', React); resetConversations(); resetMessagingView() })
afterEach(() => vi.unstubAllGlobals())
const render = element => renderToStaticMarkup(element)
const post = () => getPostsForFeed().find(item => item.request?.id === 'opportunity-feed-1')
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
test('matched messaging emphasizes accepted price and preserves history', () => {
  const before = getConversations()[0]
  rememberMessagingView({ activeId: before.id, folder: 'focused', search: '', drafts: {} })
  const markup = render(<MemoryRouter><MessagingPage /></MemoryRouter>)
  expect(markup).toContain('Accepted offer: 150k ₫ / session')
  expect(markup).not.toContain('150k–200k ₫ / session')
  expect(getConversations()[0]).toBe(before)
})
test('opening a request conversation is repeatable and preserves participant, context and messages', () => {
  const before = getConversations()[0]
  expect(openOpportunityConversation(post(), NETWORK_PEOPLE)).toBe(before.id)
  expect(openOpportunityConversation(post(), NETWORK_PEOPLE)).toBe(before.id)
  expect(getConversations()).toHaveLength(3)
  expect(getConversations()[0]).toBe(before)
  const other = { ...post(), request: { ...post().request, id: 'another-request' } }
  const id = openOpportunityConversation(other, NETWORK_PEOPLE)
  expect(id).not.toBe(before.id)
  expect(openOpportunityConversation(other, NETWORK_PEOPLE)).toBe(id)
  expect(getConversations()[0]).toMatchObject({ participantId: 'mai-tran', opportunityId: 'another-request', relationship: { status: 'MATCHED' } })
})
test('matched thread without a relevant accepted offer uses a neutral fallback', () => {
  const id = openOpportunityConversation({ ...post(), author: { ...post().author, id: 'lan-pham' } }, NETWORK_PEOPLE)
  rememberMessagingView({ activeId: id, folder: 'focused', search: '', drafts: {} })
  const markup = render(<MemoryRouter><MessagingPage /></MemoryRouter>)
  expect(markup).toContain('Accepted offer unavailable')
  expect(markup).not.toContain('150k–200k ₫ / session')
  expect(markup).not.toContain('Accepted offer: 150k')
})
