import { describe, expect, test } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { getApplicantCount, getOpportunityViewState } from '@/entities/opportunity'
import { DAYS_OF_WEEK, OFFER_STATUS, OPPORTUNITY_STATUS } from '@/shared/constants'
import { formatTeachingMode } from '@/shared/utils'
import { validateOffer } from '@/features/send-offer'
import { getActiveFilterCount } from '@/features/opportunity-filter/model/filterOpportunities'
import { filterOpportunities, serializeFilters } from '@/features/opportunity-filter/model/filterOpportunities'
import { getGroupedFilters } from '@/features/opportunity-filter/model/activeFilterGroups'
import { ActiveFilterChips } from '@/pages/find-requests/ui/ActiveFilterChips'

const post = status => ({ id: 'op-1', status, applicantCount: 2 })
const offer = status => ({ opportunityId: 'op-1', status })

describe('opportunity view state', () => {
  test.each(Object.values(OFFER_STATUS))('uses the offer notice for %s on every post status', status => {
    for (const postStatus of Object.values(OPPORTUNITY_STATUS)) {
      const state = getOpportunityViewState(post(postStatus), offer(status))
      expect(state.badgeStatus).toBe(status)
      expect(state.notice).toBeTruthy()
    }
  })

  test('only open requests without an offer show the form state', () => {
    expect(getOpportunityViewState(post(OPPORTUNITY_STATUS.OPEN)).notice).toBeUndefined()
    for (const status of [OPPORTUNITY_STATUS.MATCHED, OPPORTUNITY_STATUS.CLOSED]) {
      expect(getOpportunityViewState(post(status)).notice.text).toBe('This request is no longer accepting offers')
    }
  })
})

test('applicant selector stays consistent when an offer is sent or withdrawn', () => {
  expect(getApplicantCount(post(OPPORTUNITY_STATUS.OPEN), [])).toBe(1)
  expect(getApplicantCount(post(OPPORTUNITY_STATUS.OPEN), [offer(OFFER_STATUS.PENDING)])).toBe(2)
  expect(getApplicantCount(post(OPPORTUNITY_STATUS.OPEN), [offer(OFFER_STATUS.WITHDRAWN)])).toBe(1)
})

test('default grade does not count as an active filter', () => {
  expect(getActiveFilterCount({ grade: [], subjects: [], teachingModes: [], location: '', budgetMin: '', budgetMax: '', budgetPreset: '', scheduleDays: [], scheduleTimes: [] })).toBe(0)
})

test('offer validation enforces the formatted form limit', () => {
  expect(validateOffer({ proposedRate: '140000', message: '' }).message).toBeTruthy()
  expect(validateOffer({ proposedRate: '140000', message: 'a'.repeat(501) }).message).toContain('500')
  expect(formatTeachingMode('OFFLINE')).toBe('Offline')
})

const scheduledRequest = preferredTimes => ({ request: { subjectId: 'math', gradeId: '6', teachingMode: 'ONLINE', location: 'Da Nang', rate: { min: 100, max: 200 }, preferredTimes } })

test('days within a group use OR semantics', () => {
  const request = scheduledRequest([{ dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '18:00', endTime: '19:00' }])
  expect(filterOpportunities([request], { scheduleDays: [DAYS_OF_WEEK.MONDAY, DAYS_OF_WEEK.WEDNESDAY], scheduleTimes: [] }).length).toBe(1)
})

test('days and time groups use AND semantics on one preferred slot', () => {
  const request = scheduledRequest([{ dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '18:00', endTime: '19:00' }])
  expect(filterOpportunities([request], { scheduleDays: [DAYS_OF_WEEK.MONDAY], scheduleTimes: ['Morning'] }).length).toBe(0)
  expect(filterOpportunities([request], { scheduleDays: [DAYS_OF_WEEK.MONDAY], scheduleTimes: ['Evening'] }).length).toBe(1)
})

test('active filters show at most two rows and summarize overflow', () => {
  const filters = {
    subjects: ['math', 'physics'],
    grade: ['6', '7', '8', '9'],
    teachingModes: ['ONLINE'],
    location: 'Hai Chau',
    budgetMin: '150000',
    budgetMax: '200000',
    budgetPreset: '150-200',
    scheduleDays: [DAYS_OF_WEEK.MONDAY, DAYS_OF_WEEK.WEDNESDAY],
    scheduleTimes: ['Evening'],
  }
  const labels = getGroupedFilters(filters).map(group => group.label)
  expect(labels).toEqual(expect.arrayContaining(['Subject: Math, Physics', 'Grade: 4 selected', 'Mode: Online', 'Area contains: Hai Chau', 'Days: Mon, Wed', 'Time: Evening']))
  expect(labels).toHaveLength(7)
  const markup = renderToStaticMarkup(React.createElement(ActiveFilterChips, { filters, onChange: () => {}, onFocus: () => {}, onClear: () => {} }))
  expect(markup).toContain('max-h-16')
  expect(markup).toContain('overflow-hidden')
  expect(markup).not.toContain('Clear all')
  expect(markup.match(/aria-label="Remove filter:/g)).toHaveLength(6)
  expect(markup).toContain('+1 more')
})

test('filter serialization preserves URL query values', () => {
  const params = serializeFilters({ subjects: ['math'], grade: [], teachingModes: [], location: '', budgetMin: '', budgetMax: '', budgetPreset: '', scheduleDays: [], scheduleTimes: [] })
  expect(params.get('subjects')).toBe('math')
})
