// FIX-25 Weekly Schedule: a start time per chosen day, one session length, stored as Marketplace
// TimePreference windows (no contract change).
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { scheduleSessions, scheduleToWindows, sessionEnd, startTimeOptions, validateSchedule, weeklyTotals, windowsToSchedule } from '@/features/create-tutor-request/model/weeklySchedule'
import { WeeklyScheduleField } from '@/features/create-tutor-request/ui/WeeklyScheduleField'
import { describeRequest } from '@/entities/opportunity'
import { scheduleSummary } from '@/shared/utils'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

test('15-minute start times that end the same day', () => {
  const ninety = startTimeOptions(90)
  expect(ninety.slice(0, 3)).toEqual(['00:00', '00:15', '00:30'])
  expect(ninety.at(-1)).toBe('22:15') // ends 23:45
  expect(startTimeOptions(60).at(-1)).toBe('22:45')
  expect(startTimeOptions(120).at(-1)).toBe('21:45')
  expect(sessionEnd('18:15', 90)).toBe('19:45')
  expect(sessionEnd('22:30', 90)).toBeNull()
})

test('end time, sessions and weekly hours; one window per day in week order', () => {
  const schedule = { FRIDAY: '17:00', MONDAY: '18:15', WEDNESDAY: '07:30' }
  const sessions = scheduleSessions(schedule, 90)
  expect(sessions.map(session => `${session.day} ${session.start}-${session.end}`)).toEqual(['MONDAY 18:15-19:45', 'WEDNESDAY 07:30-09:00', 'FRIDAY 17:00-18:30'])
  expect(weeklyTotals(sessions, 90)).toEqual({ sessions: 3, minutes: 270 })
  const windows = scheduleToWindows(schedule, 90)
  expect(windows[0]).toEqual({ dayOfWeek: 'MONDAY', startTime: '18:15:00', endTime: '19:45:00' })
  expect(scheduleSummary(windows)).toBe('3 sessions · 4.5 h per week')
  expect(validateSchedule(schedule, 90)).toBeNull()
  expect(validateSchedule({}, 90)).toMatch(/at least one day/)
  expect(validateSchedule({ MONDAY: '23:00' }, 60)).toMatch(/Mon/)
})

test('old schedules: fit when one start per day and one supported length, otherwise kept as they are', () => {
  expect(windowsToSchedule([{ dayOfWeek: 'MONDAY', startTime: '09:00:00', endTime: '11:00:00' }])).toEqual({ schedule: { MONDAY: '09:00' }, duration: 120, fits: true })
  expect(windowsToSchedule([{ dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '11:00' }, { dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '20:00' }]).fits).toBe(false)
  expect(windowsToSchedule([{ dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '10:00' }, { dayOfWeek: 'TUESDAY', startTime: '09:00', endTime: '10:30' }]).fits).toBe(false)
  expect(windowsToSchedule([]).fits).toBe(false)
})

test('the field shows a start per day, the end time and the weekly totals', () => {
  const markup = renderToStaticMarkup(<WeeklyScheduleField id="s" schedule={{ MONDAY: '18:00', THURSDAY: '19:15' }} duration={90} onChange={() => {}} />)
  expect(markup).toContain('data-schedule-day="MONDAY"')
  expect(markup).toMatch(/data-schedule-end="true">19:30</)
  expect(markup).toMatch(/data-schedule-end="true">20:45</)
  expect(markup).toContain('2 sessions · 3 h per week')
  expect(markup).toContain('>90 minutes<')
})

test('request card and detail show the schedule with weekly totals', () => {
  const view = describeRequest({ timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '19:30' }, { dayOfWeek: 'WEDNESDAY', startTime: '18:00', endTime: '19:30' }] })
  expect(view.schedule).toBe('Mon, Wed · 18:00–19:30 (2 sessions · 3 h per week)')
})

test('sessionsPerWeek follows the schedule on create and on a changed schedule; kept otherwise', async () => {
  const { toCreateOpportunityRequest, toUpdateOpportunityRequest } = await import('@/entities/opportunity')
  const { opportunityScheduleBody, toOpportunityFormValues, OPPORTUNITY_FORM_INITIAL } = await import('@/features/create-tutor-request')
  const base = { ...OPPORTUNITY_FORM_INITIAL, subjectId: 's', gradeId: 'g', title: 'T', description: 'D' }
  const created = toCreateOpportunityRequest({ ...base, schedule: { MONDAY: '18:00', THURSDAY: '19:15' } }, opportunityScheduleBody({ ...base, schedule: { MONDAY: '18:00', THURSDAY: '19:15' } }))
  expect(created).toMatchObject({ sessionsPerWeek: 2, timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '18:00:00', endTime: '19:30:00' }, { dayOfWeek: 'THURSDAY', startTime: '19:15:00', endTime: '20:45:00' }] })

  const stored = { subjectId: 's', gradeId: 'g', title: 'T', description: 'D', teachingMode: 'ONLINE', sessionsPerWeek: 5,
    timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '19:30' }] }
  const { values, windowsFit } = toOpportunityFormValues(stored)
  const edit = next => toUpdateOpportunityRequest(next, stored, opportunityScheduleBody(next, { opportunity: stored, initialValues: values, keepWindows: !windowsFit && !Object.keys(next.schedule).length }))
  expect(edit({ ...values, title: 'New' }).sessionsPerWeek).toBe(5) // schedule untouched: stored count kept
  expect(edit({ ...values, schedule: { ...values.schedule, FRIDAY: '17:00' } }).sessionsPerWeek).toBe(2)
  expect(edit({ ...values, sessionDuration: 60 }).sessionsPerWeek).toBe(1) // times changed: recounted

  const legacy = { ...stored, timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '09:00', endTime: '11:00' }, { dayOfWeek: 'MONDAY', startTime: '18:00', endTime: '20:00' }] }
  const old = toOpportunityFormValues(legacy)
  const kept = toUpdateOpportunityRequest(old.values, legacy, opportunityScheduleBody(old.values, { opportunity: legacy, initialValues: old.values, keepWindows: true }))
  expect(kept).toMatchObject({ sessionsPerWeek: 5, timePreferences: [{ startTime: '09:00:00' }, { startTime: '18:00:00' }] })
})
