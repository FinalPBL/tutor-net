import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { getProfileMatch, OpportunityCardBody } from '@/entities/opportunity'
import {
  getVisibleRequests, rankRequests, INITIAL_OPPORTUNITY_FILTERS,
  parseFilters, serializeFilters, OpportunityFilters,
} from '@/features/opportunity-filter'
import { Chip, TextField, OpportunityTitle } from '@/shared/ui'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { OFFER_STATUS, OPPORTUNITY_STATUS } from '@/shared/constants'
import { MemoryRouter } from 'react-router-dom'
import { YourApplications } from '@/widgets/home-sidebar/ui/YourApplications'
import { RecommendedOpportunities } from '@/widgets/home-sidebar/ui/RecommendedOpportunities'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

const rate = { min: 150000, max: 200000, currency: 'VND', unit: 'session' }
const slot = { dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '19:00' }
const request = (id, overrides = {}) => ({
  id, title: 'Math Tutor · Grade 8', status: OPPORTUNITY_STATUS.OPEN, subjectId: 'math',
  gradeId: '8', location: 'Da Nang', teachingMode: 'ONLINE', preferredTimes: [slot],
  applicantCount: 5, rate, ...overrides,
})
const profile = { subjects: ['math'], grades: ['8'], teachingModes: ['ONLINE'], preferredTimes: [slot], listedRate: rate }
const post = (id, overrides) => ({ id: 'post-' + id, request: request(id, overrides) })
const posts = [
  post('accepted', { status: OPPORTUNITY_STATUS.MATCHED }), post('poor', { subjectId: 'english', gradeId: '12' }),
  post('pending'), post('best'), post('rejected'), post('closed', { status: OPPORTUNITY_STATUS.CLOSED }),
  post('matched', { status: OPPORTUNITY_STATUS.MATCHED }),
]
const applications = [
  { opportunityId: 'accepted', status: OFFER_STATUS.ACCEPTED },
  { opportunityId: 'pending', status: OFFER_STATUS.PENDING },
  { opportunityId: 'rejected', status: OFFER_STATUS.REJECTED },
]
const ids = items => items.map(item => item.request.id)

test('Best match ranks unapplied open requests by getProfileMatch, then pending, then others', () => {
  const before = JSON.stringify(posts)
  expect(getProfileMatch(posts[3].request, profile).matchedCount).toBeGreaterThan(getProfileMatch(posts[1].request, profile).matchedCount)
  expect(ids(rankRequests(posts, applications, profile))).toEqual(['best', 'poor', 'pending', 'accepted', 'rejected', 'closed', 'matched'])
  expect(JSON.stringify(posts)).toBe(before)
})

test('equal match scores preserve source order', () => {
  expect(ids(rankRequests([post('first'), post('second')], [], profile))).toEqual(['first', 'second'])
})

test('defaults show own applications, but hide closed or matched requests without an offer', () => {
  expect(ids(getVisibleRequests(posts, applications))).toEqual(['accepted', 'poor', 'pending', 'best', 'rejected'])
})

test('Show my applications off hides every offer status', () => {
  expect(ids(getVisibleRequests(posts, applications, { showMyApplications: false }))).toEqual(['poor', 'best'])
})

test('Include closed only exposes otherwise hidden closed/matched requests', () => {
  expect(ids(getVisibleRequests(posts, applications, { includeClosed: true }))).toEqual(ids(posts))
  expect(ids(getVisibleRequests(posts, applications, { includeClosed: true, showMyApplications: false }))).toEqual(['poor', 'best', 'closed', 'matched'])
})

test('visibility preferences round trip through the existing URL filter state', () => {
  expect(parseFilters(new URLSearchParams())).toMatchObject({ showMyApplications: true, includeClosed: false })
  const filters = { ...INITIAL_OPPORTUNITY_FILTERS, showMyApplications: false, includeClosed: true }
  const query = serializeFilters(filters)
  expect(query.get('showMyApplications')).toBe('false')
  expect(query.get('includeClosed')).toBe('true')
  expect(parseFilters(query)).toEqual(filters)
})

test('the panel renders both switches with the requested defaults', () => {
  const markup = renderToStaticMarkup(React.createElement(OpportunityFilters, {
    filters: INITIAL_OPPORTUNITY_FILTERS, mode: 'desktop', onChange: vi.fn(), onClear: vi.fn(),
    focusSection: 'location',
  }))
  expect(markup).toMatch(/Show my applications<input[^>]+checked=""/)
  expect(markup).toMatch(/Include closed<input[^>]+role="switch"[^>]*><\/label>/)
  expect(markup).toContain(FILTER_CONTROL_TOKENS.input)
  expect(markup).toContain(FILTER_CONTROL_TOKENS.sectionTitle)
  expect(markup).toContain(FILTER_CONTROL_TOKENS.subLabel)
})

test('Chip and filter TextField consume the shared control size tokens', () => {
  const chip = renderToStaticMarkup(React.createElement(Chip, { size: 'sm' }, 'Math'))
  const input = renderToStaticMarkup(React.createElement(TextField, { size: 'filter', id: 'rate', label: 'Max' }))
  expect(chip).toContain(FILTER_CONTROL_TOKENS.chip)
  expect(chip).not.toContain('text-xs')
  expect(input).toContain(FILTER_CONTROL_TOKENS.input)
  expect(input).not.toContain('h-11')
})

test.each([0, 1, 5])('Applicants row renders only the number %i', count => {
  const markup = renderToStaticMarkup(React.createElement(OpportunityCardBody, {
    opportunity: request('test', { applicantCount: count }),
    applications: [{ opportunityId: 'test', status: OFFER_STATUS.PENDING }],
  }))
  expect(markup).toMatch(new RegExp('>Applicants [(]total[)]</dt><dd[^>]*>' + count + '</dd>'))
  expect(markup).not.toContain(' applicant')
})

test('sidebar title reserves the complete grade in a non-truncating suffix', () => {
  const title = 'A very long Mathematics tutoring opportunity with additional exam preparation · Grade 12'
  const markup = renderToStaticMarkup(React.createElement(OpportunityTitle, { title }))
  expect(markup).toMatch(/data-opportunity-grade="true" class="shrink-0 whitespace-nowrap">\u00a0·\u00a0Grade\u00a012<\/span>/)
  expect(markup).not.toContain('line-clamp')
  // Tooltip is added by ResizeObserver only if the prefix actually overflows.
  expect(markup).not.toContain(' title=')
})

test('both sidebars place titles on full-width rows above badges and actions', () => {
  const item = request('test')
  for (const element of [
    React.createElement(YourApplications, { applications: [{ id: 'offer', title: item.title, rate, status: OFFER_STATUS.PENDING }] }),
    React.createElement(RecommendedOpportunities, { opportunities: [item], applications: [{ opportunityId: item.id, status: OFFER_STATUS.PENDING }], onApply: vi.fn(), title: 'Matching your profile' }),
  ]) {
    const markup = renderToStaticMarkup(React.createElement(MemoryRouter, null, element))
    expect(markup.indexOf('data-opportunity-title')).toBeLessThan(markup.indexOf('role="status"'))
    expect(markup).toContain('data-opportunity-grade')
    const titleRow = markup.slice(markup.indexOf('data-opportunity-title'), markup.indexOf('</p>', markup.indexOf('data-opportunity-title')))
    expect(titleRow).not.toContain('role="status"')
  }
})
