import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { addOffer, getOffers, initializeOffers } from '@/entities/opportunity/model/offerStore'
import { SendOfferForm } from '@/features/send-offer'
import { focusOfferForm } from '@/features/send-offer/model/focusOfferForm'
import { normalizeProposedRateInput, validateOffer } from '@/features/send-offer/model/validateOffer'
import { OFFER_STATUS, OPPORTUNITY_STATUS } from '@/shared/constants'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

const opportunity = { id: 'flow-test', title: 'Math tutor', status: OPPORTUNITY_STATUS.OPEN, rate: { min: 150000, max: 200000, currency: 'VND', unit: 'session' } }

test('Apply scrolls to the form and focuses its first field', () => {
  const input = { focus: vi.fn() }
  const element = { scrollIntoView: vi.fn(), querySelector: vi.fn(() => input) }
  focusOfferForm(element)
  expect(element.scrollIntoView).toHaveBeenCalledWith({ behavior: 'smooth', block: 'center' })
  expect(element.querySelector).toHaveBeenCalledWith('input, textarea, button')
  expect(input.focus).toHaveBeenCalledWith({ preventScroll: true })
})

test('offer validation requires positive numeric rate and a nonblank message up to 500 characters', () => {
  expect(validateOffer({ proposedRate: '', message: 'hello' }).proposedRate).toBeTruthy()
  expect(validateOffer({ proposedRate: 'abc', message: 'hello' }).proposedRate).toBeTruthy()
  expect(validateOffer({ proposedRate: '0', message: 'hello' }).proposedRate).toBeTruthy()
  expect(validateOffer({ proposedRate: '1', message: '   ' }).message).toBeTruthy()
  expect(validateOffer({ proposedRate: '1', message: 'a'.repeat(501) }).message).toContain('500')
  expect(validateOffer({ proposedRate: '150000', message: 'Hello' })).toEqual({})
})

test('rate input formatting does not turn negative or malformed values into a positive rate', () => {
  expect(normalizeProposedRateInput('150,000')).toBe('150000')
  expect(normalizeProposedRateInput('-150000')).toBe('')
  expect(normalizeProposedRateInput('150000.50')).toBe('')
  expect(normalizeProposedRateInput('abc')).toBe('')
})

test('send button stays disabled until required fields are valid and shows formatted VND', () => {
  const emptyMarkup = renderToStaticMarkup(React.createElement(SendOfferForm, { opportunity, onSubmitted: vi.fn() }))
  expect(emptyMarkup).toMatch(/Send offer<\/button>/)
  expect(emptyMarkup).toMatch(/<button[^>]*disabled=""[^>]*>Send offer/)
  expect(emptyMarkup).toContain('150,000')
  expect(emptyMarkup).toContain('Poster&#x27;s budget:')
})

test('mock store accepts one application only and rejects closed or matched requests', () => {
  initializeOffers([])
  const first = addOffer(opportunity, { message: 'Hello', rate: opportunity.rate })
  expect(first).toHaveLength(1)
  expect(first[0].status).toBe(OFFER_STATUS.PENDING)
  expect(addOffer(opportunity, { message: 'Duplicate', rate: opportunity.rate })).toBe(first)
  expect(addOffer({ ...opportunity, id: 'closed', status: OPPORTUNITY_STATUS.CLOSED }, {})).toBe(first)
  expect(addOffer({ ...opportunity, id: 'matched', status: OPPORTUNITY_STATUS.MATCHED }, {})).toBe(first)
  expect(getOffers()).toHaveLength(1)
})

