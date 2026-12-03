// BE-012 Become a Tutor: application states, the form per state, and activation by token refresh.
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'

const api = vi.hoisted(() => ({ refreshed: 0, nextToken: null }))
vi.mock('@/shared/api', async original => {
  const real = await original()
  return { ...real, refreshSession: async () => { api.refreshed++; if (api.nextToken) real.tokenStore.rotate(api.nextToken, 'r2'.repeat(22)); return {} } }
})
const { tokenStore } = await import('@/shared/api')
const { APPLICATION, applicationStatus, canEditApplication, refreshTutorAccess, switchToTutorMode, TutorApplication } = await import('@/features/tutor-application')
const { getRememberedMode } = await import('@/features/account-mode/model/accountMode')

const jwt = roles => `e30.${btoa(JSON.stringify({ sub: 'u1', roles })).replace(/=+$/, '')}.sig`
const storage = new Map()
beforeEach(() => {
  vi.stubGlobal('React', React)
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, String(value)), removeItem: key => storage.delete(key) })
  storage.clear(); api.refreshed = 0; api.nextToken = null
})
afterEach(() => vi.unstubAllGlobals())

test('status comes from tutor.verificationStatus; editable before review and after a rejection', () => {
  expect(applicationStatus({ tutor: null })).toBe(APPLICATION.NONE)
  expect(applicationStatus({ tutor: { verificationStatus: 'PENDING' } })).toBe(APPLICATION.PENDING)
  expect(['NONE', 'DRAFT', 'REJECTED', 'PENDING', 'VERIFIED'].map(canEditApplication)).toEqual([true, true, true, false, false])
})

const render = profile => renderToStaticMarkup(<MemoryRouter><TutorApplication query={{ profile, userId: 'u1', isPending: false, isError: false, isFetching: false, refetch() {} }} /></MemoryRouter>)
test('draft form with Save draft / Submit; Resubmit after a rejection; no form while under review', () => {
  const draft = render({ fullName: 'An', tutor: null })
  expect(draft).toContain('>Save draft<')
  expect(draft).toContain('>Submit for review<')
  expect(render({ fullName: 'An', tutor: { verificationStatus: 'REJECTED', experienceYears: 2, teachingMode: 'BOTH', certificates: [] } })).toContain('>Resubmit for review<')
  const pending = render({ fullName: 'An', tutor: { verificationStatus: 'PENDING' } })
  expect(pending).toContain('Application under review')
  expect(pending).not.toContain('<form')
})

// FIX-31: a new Learner (no Tutor extension, fullName null) gets the first-time form; without a
// profile the card says loading, provisioning, offline or error, never a form or an endless spinner.
test('first-time form for a new Learner; no-profile states are told apart', () => {
  const fresh = render({ fullName: null, learner: null, tutor: null, onboardingStatus: 'PENDING' })
  expect(fresh).toContain('data-application-status="NONE"')
  expect(fresh).toContain('id="tutor-application-name"')
  expect(fresh).toContain('>Save draft<')
  const state = query => renderToStaticMarkup(<MemoryRouter><TutorApplication query={{ profile: null, userId: 'u1', isPending: true, isError: false, isFetching: true, fetchStatus: 'fetching', refetch() {}, ...query }} /></MemoryRouter>)
  const notReady = { response: { status: 409, data: { code: 'PROFILE_NOT_READY' } } }
  expect(state({})).toContain('data-profile-state="loading"')
  expect(state({ provisioning: true })).toContain('data-profile-state="provisioning"')
  expect(state({ fetchStatus: 'paused', isFetching: false })).toContain('data-profile-state="offline"')
  const failed = state({ isPending: false, isError: true, provisioning: true, error: notReady })
  expect(failed).toContain('data-profile-state="error"')
  expect(failed).toContain('still being set up')
  expect(failed).toContain('>Try again<')
  for (const markup of [state({}), failed]) {
    expect(markup).not.toContain('<form')
    expect(markup).not.toContain('data-application-status')
  }
})

test('approved: the refresh brings TUTOR into the session but never switches the mode', async () => {
  tokenStore.set(jwt(['LEARNER']), 'r'.repeat(43))
  expect(switchToTutorMode('u1')).toBe(false) // no TUTOR yet
  expect(await refreshTutorAccess()).toBe('pending')
  api.nextToken = jwt(['LEARNER', 'TUTOR'])
  expect(await refreshTutorAccess()).toBe('granted')
  expect(api.refreshed).toBe(2)
  expect(getRememberedMode('u1')).toBeNull() // still Learner mode
  expect(await refreshTutorAccess()).toBe('granted')
  expect(api.refreshed).toBe(2) // no further refresh once granted
  expect(switchToTutorMode('u1')).toBe(true) // the user's own choice
  expect(getRememberedMode('u1')).toBe('tutor')
})

test('review polling is 3 s while pending; tutor access retried every 3 s', async () => {
  const { TUTOR_REVIEW_POLL_MS } = await import('@/entities/profile/model/profileQueries')
  const { TUTOR_GRANT_RETRY_MS } = await import('@/features/tutor-application')
  expect(TUTOR_REVIEW_POLL_MS).toBe(3000)
  expect(TUTOR_GRANT_RETRY_MS).toBe(3000)
})

test('approved page: activating until TUTOR arrives, then a Switch to Tutor mode button (no automatic switch)', () => {
  const approved = { fullName: 'An', tutor: { verificationStatus: 'VERIFIED' } }
  tokenStore.set(jwt(['LEARNER']), 'r'.repeat(43))
  const waiting = render(approved)
  expect(waiting).toContain('data-tutor-access="waiting"')
  expect(waiting).not.toContain('>Switch to Tutor mode<')
  tokenStore.set(jwt(['LEARNER', 'TUTOR']), 'r'.repeat(43))
  const ready = render(approved)
  expect(ready).toContain('data-tutor-access="granted"')
  expect(ready).toContain('>Switch to Tutor mode<')
  expect(getRememberedMode('u1')).toBeNull()
})
