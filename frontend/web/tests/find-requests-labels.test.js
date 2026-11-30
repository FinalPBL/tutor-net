import { afterEach, describe, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { ActiveFilterChips } from '@/pages/find-requests/ui/ActiveFilterChips'
import { FindRequestsPage } from '@/pages/find-requests'
import { getGroupedFilters, INITIAL_OPPORTUNITY_FILTERS, OpportunityFilters, DAY_OPTIONS } from '@/features/opportunity-filter'
import { gradeId, opportunityDto, seededClient, signIn, withClient } from './fixtures/marketplaceSession'
import { DAYS_OF_WEEK } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import { pluralize } from '@/shared/utils'

afterEach(() => vi.unstubAllGlobals())

// Six OPEN Marketplace requests (newest first), one of them for Grade 7.
const OPEN = Array.from({ length: 6 }, (_, index) => opportunityDto(index + 1, index === 2 ? { gradeId: gradeId('GRADE_7') } : {}))
function renderFindRequests(search = '') {
  vi.stubGlobal('React', React)
  signIn(['TUTOR'])
  const router = createMemoryRouter([{ path: ROUTES.findRequests, element: React.createElement(FindRequestsPage) }], { initialEntries: [ROUTES.findRequests + search] })
  const markup = renderToStaticMarkup(withClient(seededClient({ open: OPEN }), React.createElement(RouterProvider, { router })))
  router.dispose()
  return markup
}

const filters = {
  ...INITIAL_OPPORTUNITY_FILTERS,
  scheduleDays: [DAYS_OF_WEEK.MONDAY, DAYS_OF_WEEK.WEDNESDAY],
  scheduleTimes: ['Evening'],
  budgetMax: '150000',
}

const renderChips = () => renderToStaticMarkup(React.createElement(ActiveFilterChips, {
  filters, onChange: vi.fn(), onFocus: vi.fn(), onClear: vi.fn(),
}))

describe('Find Requests chips bar labels', () => {
  test('toolbar groups controls above a separate scrollable results region', () => {
    const markup = renderFindRequests()
    const toolbarStart = markup.indexOf('data-testid="find-requests-toolbar"')
    const firstResult = markup.indexOf('data-opportunity-id')
    expect(toolbarStart).toBeGreaterThanOrEqual(0)
    expect(markup.slice(toolbarStart, firstResult)).toContain('Filter requests by title, subject, grade or area')
    // The Marketplace list is newest first and has no rate to sort by (BE-024).
    expect(markup.slice(toolbarStart, firstResult)).toContain('Newest first')
    expect(markup.slice(toolbarStart, firstResult)).toContain('Request results')
    expect(markup.slice(toolbarStart, firstResult)).not.toContain('sticky top-')
    expect(markup.slice(toolbarStart, firstResult)).toContain('aria-label="Tutoring requests"')
    expect(firstResult).toBeGreaterThan(toolbarStart)
  })

  test('groups days, time and budget using sentence-case labels with remove controls', () => {
    const groups = getGroupedFilters(filters)
    expect(groups.map(group => group.label)).toEqual([
      'Budget: up to 150k ₫', 'Days: Mon, Wed', 'Time: Evening',
    ])
    const markup = renderChips()
    for (const group of groups) expect(markup).toContain(group.label)
    expect(markup.match(/<path d="M6 6l12 12M18 6L6 18"/g)).toHaveLength(3)
    expect(markup).toContain('normal-case')
    expect(markup).not.toContain('uppercase')
  })

  test('uses exactly the panel day labels', () => {
    const selectedDayLabels = filters.scheduleDays.map(id => DAY_OPTIONS.find(day => day.id === id).name)
    expect(getGroupedFilters(filters).find(group => group.key === 'days').label)
      .toBe('Days: ' + selectedDayLabels.join(', '))
  })

  test('summarizes larger grade selections as a count and keeps small selections explicit', () => {
    const base = INITIAL_OPPORTUNITY_FILTERS
    expect(getGroupedFilters({ ...base, grade: ['8'] }).find(group => group.key === 'grade').label).toBe('Grade: 8')
    expect(getGroupedFilters({ ...base, grade: ['8', '9'] }).find(group => group.key === 'grade').label).toBe('Grade: 8, 9')
    const summary = getGroupedFilters({ ...base, grade: ['1', '2', '3', '4', '5', '6', '7', '8'] }).find(group => group.key === 'grade')
    expect(summary.label).toBe('Grade: 8 selected')
    expect(summary.title).toBe('Grade: 1, 2, 3, 4, 5, 6, 7, 8')
  })

  test('labels location as a partial text match rather than a selected district', () => {
    expect(getGroupedFilters({ ...INITIAL_OPPORTUNITY_FILTERS, location: 'h' }).find(group => group.key === 'location').label)
      .toBe('Area contains: h')
  })

  test('bar has no reset and panel reset counts active groups', () => {
    const bar = renderChips()
    const panel = renderToStaticMarkup(React.createElement(OpportunityFilters, {
      mode: 'desktop', filters, onChange: vi.fn(), onClear: vi.fn(), resultCount: 1,
    }))
    expect(bar).not.toContain('Clear all')
    expect(bar).not.toContain('>Reset')
    expect(panel).toContain('>Clear all (3)</button>')
  })
})

describe('Find Requests result count', () => {
  test.each([
    [0, 'No requests'],
    [1, '1 request'],
    [6, '6 requests'],
  ])('pluralizes %i requests with the shared helper', (count, label) => {
    expect(pluralize(count, 'request', 'requests', 'No requests')).toBe(label)
  })

  test.each([
    ['?search=not-a-real-subject', 'No requests'],
    ['?grade=7', '1 request'],
    ['', pluralize(OPEN.length, 'request', 'requests', 'No requests')],
  ])('renders the correct count for %s', (search, label) => {
    expect(renderFindRequests(search)).toContain('>' + label + '</p>')
  })

  test('empty state explains how to recover and offers clear filters when active', () => {
    const markup = renderFindRequests('?grade=8&search=no-such-request')
    expect(markup).toContain('No matching requests')
    expect(markup).toContain('Try adjusting your search or filters')
    expect(markup).toContain('Clear all filters')
  })
})
