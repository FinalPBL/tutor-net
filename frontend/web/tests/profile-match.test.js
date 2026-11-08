import { describe, expect, test } from 'vitest'
import { getProfileMatch } from '@/entities/opportunity'
import { DAYS_OF_WEEK, TEACHING_MODES } from '@/shared/constants'
import { getFeedPosts } from '@/entities/post'
import { getCurrentUser } from '@/entities/user'

const rate = (min = 150000, max = 200000) => ({ min, max, currency: 'VND', unit: 'session' })
const slot = { dayOfWeek: DAYS_OF_WEEK.MONDAY, startTime: '18:00', endTime: '19:30' }
const request = { subjectId: 'math', gradeId: '8', location: 'Da Nang', teachingMode: TEACHING_MODES.OFFLINE, preferredTimes: [slot], rate: rate() }
const profile = { subjects: ['math'], grades: ['8'], teachingAreas: ['Da Nang'], teachingModes: [TEACHING_MODES.ONLINE, TEACHING_MODES.OFFLINE], preferredTimes: [{ ...slot, startTime: '17:00', endTime: '21:00' }], listedRate: rate() }
const row = (result, key) => result.rows.find(item => item.key === key)

describe('getProfileMatch', () => {
  test('compares all six criteria and does not mutate input', () => {
    const before = JSON.stringify({ request, profile })
    expect(getProfileMatch(request, profile)).toMatchObject({ matchedCount: 6, totalCount: 6, summary: '6/6 criteria matched' })
    expect(JSON.stringify({ request, profile })).toBe(before)
  })

  test.each([
    ['subject', { subjects: ['english'] }],
    ['grade', { grades: ['9'] }],
    ['area', { teachingAreas: ['Son Tra'] }],
    ['mode', { teachingModes: [TEACHING_MODES.ONLINE] }],
    ['schedule', { preferredTimes: [{ ...slot, endTime: '19:00' }] }],
    ['rate', { listedRate: rate(220000, 250000) }],
  ])('warns about a mismatched %s', (key, change) => {
    const result = getProfileMatch(request, { ...profile, ...change })
    expect(row(result, key).matches).toBe(false)
    expect(row(result, key).note).toBeTruthy()
    expect(result.summary).toBe('5/6 criteria matched')
  })

  test('online requests do not require a travel area', () => {
    expect(row(getProfileMatch({ ...request, teachingMode: TEACHING_MODES.ONLINE }, { ...profile, teachingAreas: [] }), 'area').matches).toBe(true)
  })

  test('hybrid requires both modes, while a hybrid tutor supports either mode', () => {
    const hybrid = { ...request, teachingMode: TEACHING_MODES.HYBRID }
    expect(row(getProfileMatch(hybrid, profile), 'mode').matches).toBe(true)
    expect(row(getProfileMatch(hybrid, { ...profile, teachingModes: [TEACHING_MODES.ONLINE] }), 'mode').matches).toBe(false)
    expect(row(getProfileMatch(request, { ...profile, teachingModes: [TEACHING_MODES.HYBRID] }), 'mode').matches).toBe(true)
  })

  test('every requested slot must fit the same day and full time range', () => {
    const extra = { ...slot, dayOfWeek: DAYS_OF_WEEK.FRIDAY }
    expect(row(getProfileMatch({ ...request, preferredTimes: [slot, extra] }, profile), 'schedule').matches).toBe(false)
    expect(row(getProfileMatch(request, { ...profile, preferredTimes: [{ ...slot, dayOfWeek: DAYS_OF_WEEK.TUESDAY }] }), 'schedule').matches).toBe(false)
    expect(row(getProfileMatch(request, { ...profile, preferredTimes: [{ ...slot, dayOfWeek: DAYS_OF_WEEK.TUESDAY }] }), 'schedule').note).toContain('Mon · 18:00–19:30')
  })

  test('real mock profile and request score five of six because Tuesday is outside availability', () => {
    const mockRequest = getFeedPosts().find(post => post.request?.id === 'opportunity-feed-6').request
    const result = getProfileMatch(mockRequest, getCurrentUser())
    expect(result.summary).toBe('5/6 criteria matched')
    expect(row(result, 'schedule')).toMatchObject({ matches: false, note: 'No availability overlap for Tue · 18:00–19:30' })
  })

  test('compares overlapping rates inclusively and rejects incompatible currencies or units', () => {
    expect(row(getProfileMatch(request, { ...profile, listedRate: rate(200000, 250000) }), 'rate').matches).toBe(true)
    for (const change of [{ currency: 'USD' }, { unit: 'hour' }]) {
      expect(row(getProfileMatch(request, { ...profile, listedRate: { ...rate(), ...change } }), 'rate').matches).toBe(false)
    }
  })

  test('missing data warns instead of assuming a match', () => {
    const result = getProfileMatch(undefined)
    expect(result.matchedCount).toBe(0)
    expect(result.rows.every(item => item.note && !item.matches)).toBe(true)
  })
})
