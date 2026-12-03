// FIX-24: Message Tutor / Message Learner on a match. (The offer message as the tutor's first chat
// message is BLOCKED on the Backend: BE-043.)
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'

vi.mock('@/shared/config', async original => ({ ...(await original()), isChatConfigured: () => true }))
const { MessageButton } = await import('@/features/start-chat')

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())
const render = element => renderToStaticMarkup(<QueryClientProvider client={new QueryClient()}><MemoryRouter>{element}</MemoryRouter></QueryClientProvider>)

test('names the matched person on the button', () => {
  expect(render(<MessageButton peerUserId="t1" label="Message Tutor" />)).toContain('>Message Tutor<')
  expect(render(<MessageButton peerUserId="l1" label="Message Learner" />)).toContain('>Message Learner<')
  expect(render(<MessageButton peerUserId="p1" />)).toContain('>Message<')
})

test('shows nothing without the other person', () => {
  expect(render(<MessageButton peerUserId={null} label="Message Tutor" />)).toBe('')
})

// Tutoring Offer Context in Messaging (instead of BE-043): read-only Marketplace data.
const { matchedContexts, acceptedOffer } = await import('@/pages/messaging/model/offerContext')
test('offer context: only this pair, every matched request, newest first, the exact accepted offer', () => {
  const rel = (id, learner, tutor, offerId, at) => ({ id, opportunityId: `o-${id}`, learnerUserId: learner, tutorUserId: tutor, acceptedOfferId: offerId, createdAt: at })
  const relationships = [
    rel('r1', 'me', 'tutorA', 'f1', '2026-12-01T00:00:00Z'),
    rel('r2', 'me', 'tutorB', 'f2', '2026-12-02T00:00:00Z'), // another tutor
    rel('r3', 'me', 'tutorA', 'f3', '2026-12-03T00:00:00Z'),
    { ...rel('r4', 'me', 'tutorA', null, null) }, // no accepted offer: not a match
  ]
  const matches = matchedContexts(relationships, 'me', 'tutorA')
  expect(matches.map(item => item.id)).toEqual(['r3', 'r1'])
  expect(matches.every(item => item.viewerRole === 'learner')).toBe(true)
  expect(matchedContexts(relationships, 'tutorA', 'me').map(item => item.viewerRole)).toEqual(['tutor', 'tutor'])
  expect(matchedContexts(relationships, 'me', null)).toEqual([])
  const offers = [
    { id: 'f0', opportunityId: 'o-r1', message: 'pending one' },
    { id: 'f1', opportunityId: 'o-r1', message: 'accepted one' },
    { id: 'f3', opportunityId: 'o-r9', message: 'same id, other request' },
  ]
  expect(acceptedOffer(offers, matches[1])?.message).toBe('accepted one')
  expect(acceptedOffer(offers, matches[0])).toBeNull()
})

// FIX-24 refinement: the context starts collapsed (count + newest request) so the chat keeps the space.
test('offer context starts collapsed: count and newest request title, no list until opened', async () => {
  const { marketplaceKeys } = await import('@/entities/opportunity')
  const { OfferContext } = await import('@/pages/messaging/ui/OfferContext')
  const JWT = `e30.${btoa(JSON.stringify({ sub: 'me', roles: ['LEARNER'] })).replace(/=+$/, '')}.sig`
  const storage = new Map([['access_token', JWT]])
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) })
  const client = new QueryClient()
  client.setQueryData(marketplaceKeys.relationships('me'), [
    { id: 'r1', opportunityId: 'o1', learnerUserId: 'me', tutorUserId: 't1', acceptedOfferId: 'f1', createdAt: '2026-12-01T00:00:00Z' },
    { id: 'r2', opportunityId: 'o2', learnerUserId: 'me', tutorUserId: 't1', acceptedOfferId: 'f2', createdAt: '2026-12-03T00:00:00Z' },
  ])
  client.setQueryData(marketplaceKeys.opportunity('me', 'o2'), { id: 'o2', title: 'Newest physics request' })
  const markup = renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter><OfferContext me="me" peerUserId="t1" /></MemoryRouter></QueryClientProvider>)
  expect(markup).toMatch(/<details class="messaging-offer-context">/)
  expect(markup).toContain('Matched requests (2)')
  expect(markup).toContain('Newest physics request')
  expect(markup).not.toContain('data-offer-context')
})
