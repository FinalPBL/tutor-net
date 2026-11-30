import { afterEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import {
  BUDGET_PRESETS, DAY_OPTIONS, TIME_OPTIONS, SUBJECT_OPTIONS, TEACHING_MODE_FILTERS,
  FILTER_SECTIONS,
  INITIAL_OPPORTUNITY_FILTERS, filterOpportunities, getActiveFilterCount,
  getGroupedFilters, getSectionFilterCounts, getBudgetPreset, updateBudgetRange,
  toggleBudgetPreset, OpportunityFilters,
} from '@/features/opportunity-filter'
import { GRADES } from '@/shared/constants'
import { ActiveFilterChips } from '@/pages/find-requests/ui/ActiveFilterChips'
import { FindRequestsPage } from '@/pages/find-requests'
import { ROUTES } from '@/shared/config'
import { opportunityDto, seededClient, signIn, withClient } from './fixtures/marketplaceSession'

afterEach(() => vi.unstubAllGlobals())
const filtersWith = change => ({ ...INITIAL_OPPORTUNITY_FILTERS, ...change })
const render = (Component, props) => renderToStaticMarkup(React.createElement(Component, props))
const panel = (filters, focusSection) => render(OpportunityFilters, { mode: 'desktop', filters, focusSection, onChange: vi.fn(), onClear: vi.fn(), resultCount: 2 })
const chips = filters => render(ActiveFilterChips, { filters, onChange: vi.fn(), onFocus: vi.fn() })

test('result count is in the toolbar and clear all is kept in the filter panel', () => {
  vi.stubGlobal('React', React)
  for (const query of ['?subjects=math', '', '?scheduleDays=' + DAY_OPTIONS.map(day => day.id).join(',')]) {
    const router = createMemoryRouter([{ path: ROUTES.findRequests, element: React.createElement(FindRequestsPage) }], { initialEntries: [ROUTES.findRequests + query] })
    signIn(['TUTOR'])
    const markup = renderToStaticMarkup(withClient(seededClient({ open: [opportunityDto(1), opportunityDto(2)] }), React.createElement(RouterProvider, { router })))
    const start = markup.indexOf('aria-label="Request results"')
    const row = markup.slice(start, markup.indexOf('</div>', start))
    expect(row).toContain('request')
    expect(row).not.toContain('Clear all')
    router.dispose()
  }
  expect(chips(filtersWith({ subjects: ['math'] }))).not.toContain('Clear all')
})

test('removable chips have no checks and stay within two rows; panel selections keep checks', () => {
  const filters = filtersWith({ subjects: ['math'], scheduleDays: ['WEDNESDAY', 'MONDAY'], budgetMax: '150000' })
  const markup = chips(filters)
  expect(markup).not.toContain('<path d="M5 12l4 4L19 6"')
  expect(markup).toContain('max-h-16')
  expect(markup).toContain('overflow-hidden')
  expect(markup).toContain('aria-label="Remove filter: Days: Mon, Wed"')
  expect(markup).toContain('<path d="M6 6l12 12M18 6L6 18"')
  expect(panel(filters)).toContain('aria-pressed="true"')
  expect(panel(filters)).toContain('<path d="M5 12l4 4L19 6"')
})

test('days and times are ordered by panel options regardless of click order', () => {
  const labels = getGroupedFilters(filtersWith({
    scheduleDays: ['FRIDAY', 'MONDAY', 'WEDNESDAY'],
    scheduleTimes: ['Evening', 'Morning'],
  })).map(group => group.label)
  expect(labels).toEqual(['Days: Mon, Wed, Fri', 'Time: Morning, Evening'])
})

test('groups longer than three values use two-value previews and full tooltips', () => {
  const filters = filtersWith({ scheduleDays: DAY_OPTIONS.slice(0, 6).reverse().map(day => day.id) })
  expect(getGroupedFilters(filters)[0]).toMatchObject({
    label: 'Days: Mon, Tue +4', title: 'Days: Mon, Tue, Wed, Thu, Fri, Sat',
  })
  expect(chips(filters)).toContain('title="Days: Mon, Tue, Wed, Thu, Fri, Sat"')
})

test.each([
  ['subjects', SUBJECT_OPTIONS], ['grade', GRADES], ['teachingModes', TEACHING_MODE_FILTERS],
  ['scheduleDays', DAY_OPTIONS], ['scheduleTimes', TIME_OPTIONS],
])('fully selected %s is inactive without changing panel state', (key, options) => {
  const selection = options.map(option => option.id)
  const filters = filtersWith({ [key]: selection })
  const before = JSON.stringify(filters)
  expect(getGroupedFilters(filters)).toEqual([])
  expect(getActiveFilterCount(filters)).toBe(0)
  expect(chips(filters)).toBe('')
  // A request with no schedule still passes an unrestricted schedule group.
  const requests = [{ subjectId: 'math', gradeId: '8', teachingMode: 'ONLINE', location: 'Da Nang', rate: { min: 100, max: 200 }, preferredTimes: [] }]
  expect(filterOpportunities(requests, filters)).toEqual(requests)
  expect(JSON.stringify(filters)).toBe(before)
  const section = key === 'scheduleDays' || key === 'scheduleTimes' ? 'schedule' : key === 'teachingModes' ? 'mode' : key
  expect(panel(filters, section)).toContain('aria-pressed="true"')
})

test('header count equals chip count, while section badges count active values', () => {
  const filters = filtersWith({
    subjects: ['math', 'physics'], grade: ['6', '7'],
    scheduleDays: ['MONDAY', 'WEDNESDAY'], scheduleTimes: ['Evening'],
    budgetMax: '150000', budgetPreset: 'under-150',
  })
  const groupCount = getGroupedFilters(filters).length
  expect(groupCount).toBe(5)
  expect(getActiveFilterCount(filters)).toBe(groupCount)
  expect(chips(filters).match(/aria-label="Remove filter:/g)).toHaveLength(groupCount)
  expect(panel(filters)).toContain('Filters (5)')
  expect(panel(filters)).toContain('Clear all (5)')
  expect(getSectionFilterCounts(filters)).toMatchObject({ subjects: 2, grade: 2, schedule: 3, budget: 1 })
  const budgetSection = panel(filters).split('<section id="budget"')[1].split('</section>')[0]
  expect(budgetSection).toContain('>Budget</span>')
  expect(budgetSection).toMatch(/text-primary">1<\/span>/)
  expect(getSectionFilterCounts(filtersWith({ budgetPreset: 'under-150' })).budget).toBe(0)
})

test('budget presets follow exact input ranges and toggle off consistently', () => {
  const preset = BUDGET_PRESETS[0]
  const selected = toggleBudgetPreset(filtersWith({}), preset)
  expect(getBudgetPreset(selected)).toBe(preset.id)
  expect(getActiveFilterCount(selected)).toBe(1)
  const edited = updateBudgetRange(selected, 'budgetMax', '160000')
  expect(edited.budgetPreset).toBe('')
  expect(getBudgetPreset(edited)).toBe('')
  const restored = updateBudgetRange(edited, 'budgetMax', '150000')
  expect(restored.budgetPreset).toBe(preset.id)
  expect(toggleBudgetPreset(restored, preset)).toMatchObject({ budgetMin: '', budgetMax: '', budgetPreset: '' })
  const stale = filtersWith({ budgetMax: '160000', budgetPreset: preset.id })
  const presetButton = panel(stale).split('>Under 150k</span>')[0].split('<button').at(-1)
  expect(presetButton).toContain('aria-pressed="false"')
})

test('filter header stays fixed above the only scrolling sections area', () => {
  const markup = panel(filtersWith({}))
  expect(markup).toContain('flex h-12 min-w-0 shrink-0 items-center justify-between gap-2 border-b border-stone-200 bg-white')
  expect(markup).toContain('data-testid="filter-sections-scroll"')
  expect(markup).toContain('data-testid="filter-panel-content"')
  expect(markup).toContain('flex min-h-0 min-w-0 flex-1 flex-col overflow-hidden')
  expect(markup).toContain('data-testid="filter-sections-scroll"')
  expect(markup).toContain('min-h-0 overflow-y-auto')
  expect(markup).toContain('pb-[var(--home-card-padding)]')
  expect(markup).toContain('overflow-y-auto')
  expect(markup.match(/overflow-y-auto/g)).toHaveLength(1)
  expect(markup).not.toContain('max-h-[')
})

test('filter sections follow configured priority order and expansion defaults', () => {
  const markup = panel(filtersWith({}))
  const sectionIds = FILTER_SECTIONS.map(section => `id="${section.id}"`)
  expect(sectionIds).toEqual(['id="subjects"', 'id="grade"', 'id="mode"', 'id="budget"', 'id="location"', 'id="schedule"'])
  expect(markup.indexOf('id="subjects"')).toBeLessThan(markup.indexOf('id="grade"'))
  expect(markup.indexOf('id="grade"')).toBeLessThan(markup.indexOf('id="mode"'))
  expect(markup.indexOf('id="mode"')).toBeLessThan(markup.indexOf('id="budget"'))
  expect(markup.indexOf('id="budget"')).toBeLessThan(markup.indexOf('More filters'))
  expect(markup.indexOf('More filters')).toBeLessThan(markup.indexOf('id="location"'))
  expect(markup).toContain('id="subjects"')
  expect(markup).toContain('id="grade"')
  expect(markup).toContain('id="mode"')
  expect(markup).toContain('id="budget"')
  expect(markup).toMatch(/id="location"[^>]*>.*?aria-expanded="false"/s)
  expect(markup).toMatch(/id="schedule"[^>]*>.*?aria-expanded="false"/s)
})

test('active secondary filters expand their section without moving primary sections', () => {
  const markup = panel(filtersWith({ location: 'Hai Chau' }))
  expect(markup).toMatch(/id="location"[^>]*>.*?aria-expanded="true"/s)
  expect(markup).toMatch(/id="schedule"[^>]*>.*?aria-expanded="false"/s)
  expect(markup).toContain('aria-label="1 active filters"')
})
