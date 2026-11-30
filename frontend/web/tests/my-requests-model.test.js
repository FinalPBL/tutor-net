import { describe, expect, it } from 'vitest'
import { Buffer } from 'node:buffer'
import { rolesFromToken, hasLearnerRole } from '@/entities/session'
import { toCatalogLookup, describeCatalogRef } from '@/entities/skill'
import { getMyOpportunitiesErrorMessage, normalizeOpportunity } from '@/entities/opportunity'
import { describeRequest, formatFee, formatLocation, matchesSearch, statusLabel } from '@/pages/my-requests/model/requestView'
import { ROLES } from '@/shared/constants'

const jwt = payload => `e30.${Buffer.from(JSON.stringify(payload)).toString('base64url')}.sig`

describe('session roles from the Identity token', () => {
  it.each([
    [['LEARNER'], [ROLES.LEARNER]],
    [['TUTOR'], [ROLES.TUTOR]],
    [['LEARNER', 'TUTOR', 'LEARNER'], [ROLES.LEARNER, ROLES.TUTOR]],
    [['ADMIN'], []],
    [['learner'], []],
    [[], []],
  ])('roles %j → %j', (claim, expected) => {
    expect(rolesFromToken(jwt({ sub: 'u', roles: claim }))).toEqual(expected)
  })

  it.each([[null], [undefined], [''], ['not-a-jwt'], ['a.%%%.c'], [jwt({ sub: 'u' })], [jwt({ sub: 'u', roles: 'LEARNER' })]])('no roles for %j', token => {
    expect(rolesFromToken(token)).toEqual([])
  })

  it('decides the Learner permission', () => {
    expect(hasLearnerRole([ROLES.LEARNER, ROLES.TUTOR])).toBe(true)
    expect(hasLearnerRole([ROLES.TUTOR])).toBe(false)
    expect(hasLearnerRole([])).toBe(false)
  })
})

const ID = '5a1e0f2c-3d4b-4c6a-8e9f-0a1b2c3d4e5f'
describe('catalog references', () => {
  const lookup = toCatalogLookup([{ id: ID, name: 'Math', status: 'INACTIVE' }, { id: 'math', name: 'Legacy', status: 'ACTIVE' }])
  it('keeps the stored name of an inactive entry and flags it', () => {
    expect(describeCatalogRef(lookup, ID, 'subject')).toEqual({ label: 'Math (no longer offered)', state: 'inactive' })
  })
  it('never guesses an unknown or missing reference', () => {
    expect(describeCatalogRef(lookup, '00000000-0000-4000-8000-000000000000', 'subject')).toEqual({ label: 'Unknown subject', state: 'unknown' })
    expect(describeCatalogRef(lookup, null, 'grade')).toEqual({ label: 'Not specified', state: 'missing' })
    expect(describeCatalogRef(undefined, ID, 'grade').state).toBe('unknown')
    expect(lookup.has('math')).toBe(false)
  })
})

describe('request view', () => {
  it.each([
    [null, null],
    [{ amount: Number.NaN, unit: 'HOUR' }, null],
    [{ amount: 0, unit: 'HOUR', negotiable: false }, '0 / hour'],
    [{ amount: 9999999999.99, unit: 'MONTH', negotiable: true }, '9,999,999,999.99 / month (negotiable)'],
    [{ amount: 150000, unit: 'WEEK', negotiable: false }, '150,000'],
  ])('fee %j → %j (never a made-up fee)', (fee, expected) => {
    expect(formatFee(fee)).toBe(expected)
  })

  it('formats location from province/district/platform only', () => {
    expect(formatLocation({ province: 'Hà Nội', district: 'Cầu Giấy', onlinePlatform: null })).toBe('Cầu Giấy, Hà Nội')
    expect(formatLocation({ province: null, district: null, onlinePlatform: 'Zoom' })).toBe('Zoom')
    expect(formatLocation({})).toBeNull()
  })

  it.each([['OPEN', 'Open'], ['CLOSED', 'Closed'], ['CANCELLED', 'Cancelled'], ['MATCHED', 'Unknown status'], [null, 'Unknown status']])('status %s → %s', (status, label) => {
    expect(statusLabel(status)).toBe(label)
  })

  it('describes and searches a normalized opportunity', () => {
    const request = normalizeOpportunity({ id: 'o', subjectId: ID, gradeId: null, title: 'Toán lớp 10', description: 'Ôn thi', teachingMode: 'ONLINE', onlinePlatform: 'Meet', status: 'OPEN', feeAmount: null, timePreferences: [], createdAt: 'bad-date' })
    const view = describeRequest(request, { subjects: toCatalogLookup([{ id: ID, name: 'Math', status: 'ACTIVE' }]) })
    expect(view).toMatchObject({ subject: { label: 'Math' }, grade: { label: 'Not specified' }, mode: 'Online', location: 'Meet', schedule: null, fee: null, created: null, status: 'Open' })
    expect(matchesSearch(request, view, '  toán ')).toBe(true)
    expect(matchesSearch(request, view, 'math')).toBe(true)
    expect(matchesSearch(request, view, 'physics')).toBe(false)
  })
})

describe('My Requests load errors (GET /opportunities/mine)', () => {
  const failure = (status, code) => ({ response: { status, data: { code } } })
  it.each([
    [{ message: 'Network Error' }, 'Unable to reach TutorNET. Check your connection and try again.'],
    [failure(401, 'UNAUTHORIZED'), 'Your session has ended. Please sign in again.'],
    [failure(403, 'FORBIDDEN'), 'My Requests is available to accounts with the Learner role.'],
    [failure(429, 'RATE_LIMITED'), 'Too many attempts. Please wait a moment and try again.'],
    [failure(502, 'EDGE_UPSTREAM_UNAVAILABLE'), 'Something went wrong while loading your requests. Please try again.'],
    [failure(503, 'DEPENDENCY_UNAVAILABLE'), 'Something went wrong while loading your requests. Please try again.'],
  ])('%j → a load message', (error, message) => {
    expect(getMyOpportunitiesErrorMessage(error)).toBe(message)
  })

  it('never reuses the create wording (nothing is posted when loading)', () => {
    for (const error of [{}, failure(401), failure(403), failure(500), failure(503)]) {
      expect(getMyOpportunitiesErrorMessage(error)).not.toMatch(/post/i)
    }
    expect(getMyOpportunitiesErrorMessage(null)).toBe('')
  })
})
