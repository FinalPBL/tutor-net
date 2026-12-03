// Regression tests for the Learner Profile review findings: one navigation guard for several
// open forms, paged locations (`hasNext`) and role-related 403 messages. The Axios adapter is
// the only stub (same approach as profile-integration.test.jsx).
import React from 'react'
import { AxiosError } from 'axios'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'

vi.hoisted(() => {
  globalThis.window = { addEventListener() {}, location: { href: '' } }
})

import { api } from '@/shared/api'
import { createUnsavedRegistry } from '@/shared/model/unsavedRegistry'
import { profileApi, getForbiddenSection, getProfileErrorMessage, profileRetry, toLocationOptions } from '@/entities/profile'

const httpError = (status, data) => new AxiosError('Request failed', 'ERR_BAD_RESPONSE', {}, null, { status, data, headers: {}, config: {}, statusText: '' })
const location = n => ({ id: `loc-${n}`, province: `Province ${Math.floor(n / 10)}`, district: `District ${n}` })
const range = (from, to) => Array.from({ length: Math.max(0, to - from) }, (_, index) => location(from + index))

describe('one navigation guard for several open forms', () => {
  const allow = () => ({ current: false })

  test('two open forms: a clean form registered later never hides a dirty one', () => {
    const registry = createUnsavedRegistry()
    registry.set('personal', { dirty: true, allow: allow() })
    registry.set('education', { dirty: false, allow: allow() })
    expect(registry.leaderId()).toBe('personal')
    expect(registry.isBlocking()).toBe(true)
    expect(registry.firstBlockingId()).toBe('personal')
  })

  test('saving one form keeps the other one guarded; saving both releases navigation', () => {
    const registry = createUnsavedRegistry()
    registry.set('personal', { dirty: true, allow: allow() })
    registry.set('education', { dirty: true, allow: allow() })
    registry.set('education', { dirty: false, allow: allow() })
    expect(registry.isBlocking()).toBe(true)
    expect(registry.firstBlockingId()).toBe('personal')
    registry.set('personal', { dirty: false, allow: allow() })
    expect(registry.isBlocking()).toBe(false)
    expect(registry.firstBlockingId()).toBeNull()
  })

  test('cancelling (unmounting) one form leaves the other form and its guard in place', () => {
    const registry = createUnsavedRegistry()
    registry.set('personal', { dirty: false, allow: allow() })
    registry.set('education', { dirty: true, allow: allow() })
    registry.remove('personal')
    expect(registry.leaderId()).toBe('education')
    expect(registry.firstBlockingId()).toBe('education')
    registry.remove('education')
    expect(registry.leaderId()).toBeNull()
    expect(registry.isBlocking()).toBe(false)
  })

  test('an allowed navigation (after a successful save that redirects) is not blocked', () => {
    const registry = createUnsavedRegistry()
    const allowed = { current: false }
    registry.set('learner', { dirty: true, allow: allowed })
    expect(registry.isBlocking()).toBe(true)
    allowed.current = true
    expect(registry.isBlocking()).toBe(false)
  })

  test('the blocked navigation is shared and changes notify subscribers only on change', () => {
    const registry = createUnsavedRegistry()
    const listener = vi.fn()
    registry.subscribe(listener)
    const entry = { dirty: true, allow: allow() }
    registry.set('a', entry)
    registry.set('a', entry)
    expect(listener).toHaveBeenCalledTimes(1)
    const blocked = { state: 'blocked', proceed() {}, reset() {} }
    registry.setBlocked(blocked)
    registry.setBlocked(blocked)
    expect(registry.getBlocked()).toBe(blocked)
    expect(listener).toHaveBeenCalledTimes(2)
  })
})

describe('locations: every page is read through hasNext', () => {
  let calls
  let pages
  const originalAdapter = api.defaults.adapter
  beforeEach(() => {
    vi.stubGlobal('React', React)
    vi.stubGlobal('localStorage', { getItem: () => null, setItem() {}, removeItem() {} })
    vi.stubGlobal('sessionStorage', { getItem: () => null, setItem() {}, removeItem() {} })
    calls = []
    api.defaults.adapter = async config => {
      calls.push(config.params)
      const result = pages(config.params)
      if (result instanceof Error) throw result
      return { status: 200, statusText: 'OK', headers: {}, config, data: result }
    }
  })
  afterEach(() => { api.defaults.adapter = originalAdapter; vi.unstubAllGlobals() })

  // Simulates the Backend LocationService paging over `total` records (size 1..100).
  const backend = total => ({ page, size }) => ({ items: range(page * size, Math.min(total, (page + 1) * size)), page, size, hasNext: (page + 1) * size < total })

  test.each([
    [0, 1], [1, 1], [100, 1], [101, 2], [250, 3],
  ])('%i locations are all returned with %i request(s) of 100', async (total, requests) => {
    pages = backend(total)
    const list = await profileApi.listAllLocations()
    expect(list.items).toHaveLength(total)
    expect(list.hasNext).toBe(false)
    expect(calls).toEqual(Array.from({ length: requests }, (_, page) => ({ page, size: 100 })))
    expect(new Set(list.items.map(item => item.id)).size).toBe(total)
    expect(toLocationOptions(list)).toHaveLength(total)
  })

  test('a failure on a later page fails the whole list (no partial list is offered)', async () => {
    const ok = backend(250)
    pages = params => (params.page === 1 ? httpError(503, { code: 'DEPENDENCY_UNAVAILABLE' }) : ok(params))
    await expect(profileApi.listAllLocations()).rejects.toMatchObject({ response: { status: 503 } })
    expect(calls).toEqual([{ page: 0, size: 100 }, { page: 1, size: 100 }])
  })

  test('records repeated across pages are listed once', async () => {
    pages = ({ page }) => (page === 0 ? { items: range(0, 100), hasNext: true } : { items: [...range(95, 120), location(3)], hasNext: false })
    const list = await profileApi.listAllLocations()
    expect(list.items.map(item => item.id)).toEqual(range(0, 120).map(item => item.id))
  })

  test('an empty page that still claims hasNext ends the list (no endless requests)', async () => {
    pages = ({ page }) => (page === 0 ? { items: range(0, 100), hasNext: true } : { items: [], hasNext: true })
    const list = await profileApi.listAllLocations()
    expect(list.items).toHaveLength(100)
    expect(calls).toHaveLength(2)
  })

  test('a response that never ends stops at the page limit with a clear error', async () => {
    pages = ({ page, size }) => ({ items: range(page * size, (page + 1) * size), hasNext: true })
    const failure = await profileApi.listAllLocations({ maxPages: 3 }).catch(error => error)
    expect(failure.code).toBe(profileApi.LOCATION_PAGE_LIMIT)
    expect(calls).toHaveLength(3)
    expect(getProfileErrorMessage(failure)).toBe('The location list could not be loaded completely. Please try again later.')
    expect(profileRetry(0, failure)).toBe(false)
  })

  test('the default page limit bounds the number of requests', async () => {
    pages = ({ page, size }) => ({ items: range(page * size, (page + 1) * size), hasNext: true })
    await expect(profileApi.listAllLocations()).rejects.toMatchObject({ code: profileApi.LOCATION_PAGE_LIMIT })
    expect(calls).toHaveLength(profileApi.LOCATION_MAX_PAGES)
  })

  test('a malformed page (no items) is treated as an empty list', async () => {
    pages = () => ({})
    expect((await profileApi.listAllLocations()).items).toEqual([])
    expect(calls).toHaveLength(1)
  })
})

describe('403 when updating the learner profile', () => {
  // Shape produced by the Profile Service (ProfileService.patch / CommandParser.profile):
  // ApiException(403, "FORBIDDEN", "Role required", "learner") → ProfileExceptionHandler.
  const roleRequired = section => httpError(403, {
    type: 'urn:problem:forbidden', title: 'Forbidden', status: 403, detail: 'Role required', code: 'FORBIDDEN',
    fieldErrors: [{ field: section, code: 'FORBIDDEN', message: 'Role required' }],
  })

  test('an account without the LEARNER role is told the Learner role is required and nothing was saved', () => {
    const error = roleRequired('learner')
    expect(getForbiddenSection(error)).toBe('learner')
    expect(getProfileErrorMessage(error)).toBe('Learner details can only be saved by an account with the Learner role. Nothing was saved.')
  })

  test('the Tutor section gets the matching message', () => {
    expect(getProfileErrorMessage(roleRequired('tutor'))).toBe('Tutor details can only be saved by an account with the Tutor role. Nothing was saved.')
  })

  test('a 403 without a section field keeps the generic message (no cause is guessed)', () => {
    const generic = httpError(403, { status: 403, code: 'FORBIDDEN', detail: 'Account or role is not permitted' })
    expect(getForbiddenSection(generic)).toBeNull()
    expect(getProfileErrorMessage(generic)).toBe('Your account is not allowed to change this information.')
    const otherField = httpError(403, { status: 403, code: 'FORBIDDEN', fieldErrors: [{ field: 'fullName', message: 'x' }] })
    expect(getForbiddenSection(otherField)).toBeNull()
    expect(getProfileErrorMessage(otherField)).toBe('Your account is not allowed to change this information.')
  })

  test('a section field on another status is not treated as a role problem', () => {
    const invalid = httpError(422, { status: 422, code: 'VALIDATION_FAILED', fieldErrors: [{ field: 'learner', message: 'Must be an object' }] })
    expect(getForbiddenSection(invalid)).toBeNull()
    expect(getProfileErrorMessage(invalid)).toBe('Please check: learner.')
  })

  test('a 403 is not retried as a provisioning or server error', () => {
    expect(profileRetry(0, roleRequired('learner'))).toBe(false)
  })
})
