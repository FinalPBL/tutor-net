import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { RequestHeading, RequestMetadata, RequestFooter } from '@/entities/opportunity'
import { OfferStatusBadge, PillButton } from '@/shared/ui'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())
const view = { subject: { label: 'Math' }, grade: { label: 'Grade 6' }, mode: 'Online', location: 'Da Nang', schedule: 'Mon 18:00', created: '4 Dec 2026', fee: null }

test('V2 puts subject/grade above the exact user title, status on the right and date in footer', () => {
  const title = 'Toán  · Grade 6\nKeep my punctuation!'
  const markup = renderToStaticMarkup(<><RequestHeading view={view} title={title} status="OPEN" onOpen={() => {}} /><RequestMetadata view={view} /><RequestFooter view={view} /></>)
  expect(markup).toContain(title)
  expect(markup.indexOf('Math')).toBeLessThan(markup.indexOf(title))
  expect(markup.indexOf('Grade 6')).toBeLessThan(markup.indexOf(title))
  expect(markup).toMatch(/data-status-badges="true" class="[^"]*flex-wrap[^"]*justify-end/) // UI-REG-06: badges share one row, wrap when narrow
  expect(markup).toContain('Da Nang · Online')
  expect(markup).toContain('Mon 18:00')
  expect(markup.indexOf('Posted 4 Dec 2026')).toBeGreaterThan(markup.indexOf('Mon 18:00'))
  expect(markup).not.toContain('rounded-md border')
})

test('metadata never invents fee/negotiability and preserves formatted zero or negotiable values', () => {
  const missing = renderToStaticMarkup(<RequestMetadata view={view} />)
  expect(missing).toContain('Not specified')
  expect(missing).not.toMatch(/VND|Negotiable/)
  for (const fee of ['0 VND / session', 'Negotiable', '200,000 VND / session (negotiable)']) expect(renderToStaticMarkup(<RequestMetadata view={{ ...view, fee }} />)).toContain(fee)
})

test('request and offer badges retain separate states and accessible title action', () => {
  const markup = renderToStaticMarkup(<RequestHeading view={view} title="Math" status="OPEN" onOpen={() => {}} badge={<OfferStatusBadge status="PENDING" />} />)
  expect(markup).toContain('data-request-status="OPEN"')
  expect(markup).toContain('text-emerald-700')
  expect(markup).toContain('Pending')
  expect(markup).toContain('text-amber-700')
  expect(markup).toContain('focus-visible:outline-2')
})

test('secondary actions share neutral borders, primary actions retain Burgundy tokens and 8px corners', () => {
  const outline = renderToStaticMarkup(<PillButton>View Profile</PillButton>)
  expect(outline).toContain('border-stone-300')
  expect(outline).toContain('rounded-lg')
  expect(renderToStaticMarkup(<PillButton variant="solid">View Request</PillButton>)).toContain('bg-primary')
})

// UI-REG-05: one badge when request and offer say the same thing; both, labelled, otherwise.
test('request and offer status: merged when equal in meaning, distinct otherwise', () => {
  const heading = (status, offerStatus) => renderToStaticMarkup(<RequestHeading title="Maths" status={status} offerStatus={offerStatus} />)
  const matched = heading('CLOSED', 'ACCEPTED')
  expect(matched.match(/>Matched</g)).toHaveLength(1)
  expect(matched).toContain('Your offer was accepted')
  expect(matched).not.toContain('Your offer <')
  const cancelled = heading('CANCELLED', 'REJECTED')
  expect(cancelled.match(/>Cancelled</g)).toHaveLength(1)
  expect(cancelled).toContain('The learner cancelled this request')
  // Different meanings keep both badges and say which one is the offer.
  for (const [status, offer, label] of [['OPEN', 'PENDING', 'Pending'], ['CLOSED', 'REJECTED', 'Closed']]) {
    const markup = heading(status, offer)
    expect(markup).toContain('Your offer')
    expect(markup).toContain(`>${label}<`)
    expect(markup).not.toContain('data-offer-caption')
  }
  // Request still loading: the offer badge alone.
  expect(heading(undefined, 'ACCEPTED')).toMatch(/Your offer.*>Matched</)
})
