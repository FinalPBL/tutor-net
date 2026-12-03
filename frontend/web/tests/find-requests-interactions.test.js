import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { filterOpportunities, INITIAL_OPPORTUNITY_FILTERS } from '@/features/opportunity-filter'
import { searchOpportunities } from '@/features/opportunity-search'
import { getOpportunityViewState } from '@/entities/opportunity/model/getOpportunityViewState'
import { initializeOffers, getOffers, withdrawOffer } from '@/entities/opportunity/model/offerStore'
import { OFFER_STATUS, OPPORTUNITY_STATUS } from '@/shared/constants'
import { OfferStatusBadge } from '@/shared/ui/atoms/OfferStatusBadge'
import { shouldShowCreateTutorRequestCta } from '@/pages/find-requests/ui/FindRequestsPage'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

test('learner mode exposes the create-request CTA while tutor mode does not', () => {
  expect(shouldShowCreateTutorRequestCta({ mode: 'learner', user: { roles: ['learner'] } })).toBe(true)
  expect(shouldShowCreateTutorRequestCta({ mode: 'tutor', user: { roles: ['learner', 'tutor'] } })).toBe(false)
})

const slot = { dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '19:00' }
const makeRequest = (id, overrides = {}) => ({
  id, title: 'Math Tutor · Grade 8', status: OPPORTUNITY_STATUS.OPEN,
  subjectId: 'math', gradeId: '8', location: 'Hai Chau', teachingMode: 'ONLINE',
  preferredTimes: [slot], rate: { min: 150000, max: 200000 }, ...overrides,
})

test('search trims and normalizes whitespace and matches fields without case sensitivity', () => {
  const request = makeRequest('one')
  expect(searchOpportunities([request], '  HAI   CHAU ')).toEqual([request])
  expect(searchOpportunities([request], 'grade 8')).toEqual([request])
})

test('filter groups combine with AND and values within a group with OR', () => {
  const requests = [makeRequest('match'), makeRequest('wrong-area', { location: 'Son Tra' }), makeRequest('wrong-mode', { teachingMode: 'OFFLINE' })]
  const filters = { ...INITIAL_OPPORTUNITY_FILTERS, subjects: ['math', 'english'], teachingModes: ['ONLINE'], location: 'Hai' }
  expect(filterOpportunities(requests, filters).map(item => item.id)).toEqual(['match'])
})

test('invalid min greater than max returns no requests until corrected', () => {
  const request = makeRequest('one')
  expect(filterOpportunities([request], { ...INITIAL_OPPORTUNITY_FILTERS, budgetMin: '250000', budgetMax: '100000' })).toEqual([])
  expect(filterOpportunities([request], { ...INITIAL_OPPORTUNITY_FILTERS, budgetMin: '150000', budgetMax: '200000' })).toEqual([request])
})

test('closed and matched requests never expose Apply, including with Include closed', () => {
  for (const status of [OPPORTUNITY_STATUS.CLOSED, OPPORTUNITY_STATUS.MATCHED]) {
    expect(getOpportunityViewState(makeRequest('closed', { status }), undefined).action).toMatchObject({ label: 'Closed', disabled: true })
  }
})

test('withdraw changes pending application to a visible Withdrawn state and badge', () => {
  initializeOffers([{ id: 'offer', opportunityId: 'one', status: OFFER_STATUS.PENDING }])
  withdrawOffer('one')
  expect(getOffers()[0].status).toBe(OFFER_STATUS.WITHDRAWN)
  expect(getOpportunityViewState(makeRequest('one'), getOffers()[0]).action).toEqual({ type: 'none' })
  expect(renderToStaticMarkup(React.createElement(OfferStatusBadge, { status: OFFER_STATUS.WITHDRAWN }))).toContain('Withdrawn')
  withdrawOffer('one')
  expect(getOffers()).toHaveLength(1)
})

