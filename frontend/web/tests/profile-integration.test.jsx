// Learner Profile integration: real API client calls (through the shared Axios client and its
// interceptors), contract mapping, error copy, provisioning retries, user-scoped caching and
// session isolation. The Axios adapter is the only stub: no Profile mock exists in the app.
import React from 'react'
import { Buffer } from 'node:buffer'
import { AxiosError } from 'axios'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { MutationObserver, QueryClient, QueryClientProvider } from '@tanstack/react-query'

const listeners = vi.hoisted(() => new Set())
vi.hoisted(() => {
  // Lets the client module register its cross-tab `storage` listener in the node test env.
  globalThis.window = { addEventListener: (type, fn) => { if (type === 'storage') listeners.add(fn) }, location: { href: '' } }
})

import { api, tokenStore } from '@/shared/api'
import { queryClient as appQueryClient } from '@/shared/api/queryClient'
import {
  profileApi, profileKeys, getTokenSubject, getSessionUserId, bindProfileSession, profileRetry, profileRetryDelay, profileMutationOptions, PROFILE_MUTATIONS,
  safeImageUrl, avatarRefreshDelay, isAvatarLinkFresh, getProfileErrorMessage, getFieldErrors, isProfileNotReady, getLearnerCompletion, getLearnerMissingFields, toLearnerPatch, toLearnerValues,
  toPersonalPatch, toPersonalValues, validatePersonal, toLocationOptions, formatLocation, gradeFromContract, initialsOf,
} from '@/entities/profile'
import { ProfileStatus } from '@/entities/profile/ui/ProfileStatus'
import { MyProfilePage } from '@/pages/my-profile/ui/MyProfilePage'
import { LearnerActionPage } from '@/pages/onboarding/ui/LearnerActionPage'
import { getCurrentAccount } from '@/entities/session'
import { EducationSection, formatEducationYears, toEducationPayload, toEducationValues, validateEducation } from '@/features/edit-education'

const USER_A = '11111111-1111-4111-8111-111111111111'
const USER_B = '22222222-2222-4222-8222-222222222222'
const b64url = value => Buffer.from(JSON.stringify(value)).toString('base64url')
const jwtFor = sub => `${b64url({ alg: 'RS256' })}.${b64url({ sub, roles: ['LEARNER'], aud: 'tutornet-api' })}.signature`
const LOCATION = { id: '33333333-3333-4333-8333-333333333333', province: 'Da Nang', district: 'Hai Chau' }
const profileOf = (userId, overrides = {}) => ({
  profileId: '44444444-4444-4444-8444-444444444444', userId, fullName: null, onboardingStatus: 'PENDING', bio: null, avatarUrl: null,
  location: null, educations: [], learner: null, tutor: null, createdAt: '2026-11-24T00:00:00Z', updatedAt: '2026-11-24T00:00:00Z', ...overrides,
})
const problem = (status, code, extra = {}) => ({ type: 'urn:problem', title: 'x', status, detail: 'generic', code, requestId: 'r', ...extra })
const httpError = (status, data) => {
  const response = { status, data, headers: {}, config: {}, statusText: '' }
  return new AxiosError('Request failed', 'ERR_BAD_RESPONSE', {}, null, response)
}

let storage
let calls
let respond
const originalAdapter = api.defaults.adapter
beforeEach(() => {
  vi.stubGlobal('React', React)
  storage = new Map()
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, String(value)), removeItem: key => storage.delete(key) })
  vi.stubGlobal('sessionStorage', { getItem: () => null, setItem() {}, removeItem() {} })
  calls = []
  respond = () => ({ status: 200, data: {} })
  api.defaults.adapter = async config => {
    calls.push(config)
    if (config.signal?.aborted) throw new AxiosError('canceled', 'ERR_CANCELED', config)
    const result = await respond(config)
    if (result.status >= 400) {
      const error = httpError(result.status, result.data)
      error.config = config
      throw error
    }
    return { data: result.data, status: result.status, statusText: 'OK', headers: {}, config }
  }
  appQueryClient.clear()
})
afterEach(() => {
  api.defaults.adapter = originalAdapter
  tokenStore.clear()
  appQueryClient.clear()
  vi.unstubAllGlobals()
})

describe('Profile API through the shared client', () => {
  test('GET /profiles/me carries the Identity bearer token and an abort signal', async () => {
    tokenStore.set(jwtFor(USER_A), 'r'.repeat(43))
    respond = () => ({ status: 200, data: profileOf(USER_A) })
    const signal = new AbortController().signal
    expect(await profileApi.getMyProfile({ signal })).toMatchObject({ userId: USER_A })
    expect(calls[0]).toMatchObject({ method: 'get', url: '/api/v1/profiles/me', signal })
    expect(calls[0].headers.Authorization).toBe(`Bearer ${jwtFor(USER_A)}`)
    expect(calls[0].baseURL).toBe(api.defaults.baseURL)
  })
  test('PATCH /profiles/me sends JSON Merge Patch', async () => {
    tokenStore.set(jwtFor(USER_A), 'r')
    respond = config => ({ status: 200, data: { ...profileOf(USER_A), ...JSON.parse(config.data) } })
    await profileApi.updateMyProfile({ fullName: 'Learner A', bio: null })
    expect(calls[0]).toMatchObject({ method: 'patch', url: '/api/v1/profiles/me' })
    expect(calls[0].headers['Content-Type']).toBe('application/merge-patch+json')
    expect(JSON.parse(calls[0].data)).toEqual({ fullName: 'Learner A', bio: null })
  })
  test('locations, avatar and educations use the contract paths', async () => {
    tokenStore.set(jwtFor(USER_A), 'r')
    respond = config => ({ status: 200, data: config.url.endsWith('/educations') ? [] : {} })
    const file = new Blob([new Uint8Array([137, 80, 78, 71])], { type: 'image/png' })
    await profileApi.getLocations()
    await profileApi.uploadAvatar(file)
    await profileApi.deleteAvatar()
    await profileApi.listEducations()
    await profileApi.createEducation({ institutionName: 'DUT' })
    await profileApi.updateEducation('ed/1', { degree: null })
    await profileApi.deleteEducation('ed-1')
    expect(calls.map(c => `${c.method.toUpperCase()} ${c.url}`)).toEqual([
      'GET /api/v1/locations', 'PUT /api/v1/profiles/me/avatar', 'DELETE /api/v1/profiles/me/avatar', 'GET /api/v1/profiles/me/educations',
      'POST /api/v1/profiles/me/educations', 'PATCH /api/v1/profiles/me/educations/ed%2F1', 'DELETE /api/v1/profiles/me/educations/ed-1',
    ])
    expect(calls[0].params).toEqual({ page: 0, size: 100 })
    expect(calls.find(c => c.url.endsWith('/educations')).params).toEqual({ page: 0, size: 100 })
    expect(calls[1].data).toBeInstanceOf(FormData)
    expect(calls[1].data.get('file')).toBeInstanceOf(Blob)
    expect(calls[5].headers['Content-Type']).toBe('application/merge-patch+json')
  })
  test('education collections traverse every raw-array page and keep caller signal', async () => {
    tokenStore.set(jwtFor(USER_A), 'r')
    const rows = Array.from({ length: 2 }, (_, index) => ({ id: `education-${index}` }))
    respond = config => {
      const page = config.params.page
      if (page === 0) return { status: 200, data: rows }
      if (page === 1) return { status: 200, data: [rows[1], { id: 'education-2' }] }
      return { status: 200, data: [{ id: 'education-3' }] }
    }
    const signal = new AbortController().signal
    await expect(profileApi.listEducations({ signal, pageSize: 2 })).resolves.toEqual([
      rows[0], rows[1], { id: 'education-2' }, { id: 'education-3' },
    ])
    expect(calls.map(call => call.params)).toEqual([
      { page: 0, size: 2 }, { page: 1, size: 2 }, { page: 2, size: 2 },
    ])
    expect(calls.every(call => call.signal === signal)).toBe(true)
  })
  test('signed avatar links are fetched only from a Profile avatar API path', async () => {
    tokenStore.set(jwtFor(USER_A), 'r')
    respond = () => ({ status: 200, data: { url: 'http://localhost:59100/signed', expiresAt: '2026-11-24T00:05:00Z' } })
    expect(await profileApi.getAvatarLink(`/api/v1/profiles/${USER_A}/avatar`)).toMatchObject({ url: 'http://localhost:59100/signed' })
    for (const bad of ['https://evil.example/avatar', '/api/v1/profiles/me/avatar/../../auth', `//evil.example/api/v1/profiles/${USER_A}/avatar`, null]) {
      await expect(profileApi.getAvatarLink(bad)).rejects.toThrow('Unexpected avatar path')
    }
    expect(calls).toHaveLength(1)
    expect(safeImageUrl('http://localhost:59100/signed')).toBe('http://localhost:59100/signed')
    for (const bad of ['javascript:alert(1)', 'data:image/png;base64,AAAA', '/relative', undefined]) expect(safeImageUrl(bad)).toBeNull()
  })
})

describe('contract mapping', () => {
  test('learner completion follows Profile missingFields; no learner extension means incomplete', () => {
    expect(getLearnerCompletion(null)).toMatchObject({ complete: false, done: 0, total: 2 })
    expect(getLearnerCompletion(profileOf(USER_A))).toMatchObject({ complete: false, done: 0, missing: ['fullName', 'currentGrade'] })
    expect(getLearnerCompletion(profileOf(USER_A, { fullName: 'A' }))).toMatchObject({ complete: false, done: 1, missing: ['currentGrade'], summary: '1 of 2 required details' })
    expect(getLearnerCompletion(profileOf(USER_A, { learner: { currentGrade: 'Grade 9', visibility: 'HIDDEN', missingFields: ['fullName'] } }))).toMatchObject({ complete: false, done: 1 })
    expect(getLearnerCompletion(profileOf(USER_A, { fullName: 'A', learner: { currentGrade: 'Grade 9', visibility: 'PUBLIC', missingFields: [] } }))).toMatchObject({ complete: true, done: 2, status: 'Complete — visible to tutors' })
    // The Backend's list wins over local inference.
    expect(getLearnerMissingFields(profileOf(USER_A, { fullName: '', learner: { currentGrade: null, missingFields: [] } }))).toEqual([])
  })
  test('personal and learner forms map to the contract fields only', () => {
    expect(toPersonalPatch({ fullName: '  Learner A ', phone: '0901', locationId: '', bio: '  ' })).toEqual({ fullName: 'Learner A', bio: null, locationId: null })
    expect(toPersonalPatch({ fullName: 'A', locationId: LOCATION.id, bio: 'Hi' })).toEqual({ fullName: 'A', bio: 'Hi', locationId: LOCATION.id })
    expect(toPersonalValues(profileOf(USER_A, { fullName: 'A', bio: 'Hi', location: LOCATION }))).toEqual({ fullName: 'A', phone: '', locationId: LOCATION.id, bio: 'Hi' })
    expect(toLearnerPatch({ grade: '9', location: LOCATION.id, interestedSubjects: ['math'], learningGoal: 'x', photo: null })).toEqual({ locationId: LOCATION.id, learner: { currentGrade: 'Grade 9' } })
    expect(toLearnerValues(profileOf(USER_A, { location: LOCATION, learner: { currentGrade: 'University' } }))).toEqual({ grade: 'university', location: LOCATION.id, interestedSubjects: [], learningGoal: '' })
    expect(gradeFromContract('Unknown text')).toBe('')
    expect(validatePersonal({ fullName: ' ', bio: '' })).toMatch(/full name/)
    // Contract: 1–150 code points (was a 100-character UI limit).
    expect(validatePersonal({ fullName: 'x'.repeat(150), bio: '' })).toBe('')
    expect(validatePersonal({ fullName: 'x'.repeat(151), bio: '' })).toMatch(/Full name can be at most 150/)
    expect(validatePersonal({ fullName: 'A', bio: 'b'.repeat(501) })).toMatch(/500/)
    expect(validatePersonal({ fullName: 'A', bio: '' })).toBe('')
  })
  test('locations and names are formatted for the existing UI', () => {
    expect(toLocationOptions({ items: [LOCATION, { id: 'x', province: 'Only Province', district: null }] })).toEqual([{ id: LOCATION.id, name: 'Hai Chau, Da Nang' }, { id: 'x', name: 'Only Province' }])
    expect(formatLocation(null)).toBe('')
    expect(initialsOf('nguyen van an')).toBe('NV')
  })
})

describe('errors and provisioning', () => {
  test.each([
    [409, problem(409, 'PROFILE_NOT_READY'), /still being set up/],
    [422, problem(422, 'VALIDATION_FAILED', { fieldErrors: [{ field: 'fullName', code: 'VALIDATION_FAILED', message: 'Blank' }, { field: 'locationId', code: 'VALIDATION_FAILED', message: 'x' }] }), /Full name, Location/],
    [413, problem(413, 'FILE_TOO_LARGE'), /5 MB/],
    [415, problem(415, 'UNSUPPORTED_MEDIA_TYPE'), /not supported/],
    [403, problem(403, 'FORBIDDEN'), /not allowed/],
    [404, problem(404, 'RESOURCE_NOT_FOUND'), /no longer exists/],
    [503, problem(503, 'STORAGE_UNAVAILABLE'), /Photo storage/],
    [503, problem(503, 'DEPENDENCY_UNAVAILABLE'), /temporarily unavailable/],
    [401, problem(401, 'UNAUTHORIZED'), /sign in again/],
    [500, problem(500, 'INTERNAL_ERROR'), /Something went wrong/],
  ])('%i %s maps by code', (status, data, message) => {
    expect(getProfileErrorMessage(httpError(status, data))).toMatch(message)
  })
  test('network failures and field errors', () => {
    expect(getProfileErrorMessage(new AxiosError('Network Error', 'ERR_NETWORK'))).toMatch(/Unable to reach TutorNET/)
    expect(getFieldErrors(httpError(422, problem(422, 'VALIDATION_FAILED', { errors: [{ field: 'file', code: 'x', message: 'y' }] })))).toEqual([{ field: 'file', code: 'x', message: 'y' }])
    expect(isProfileNotReady(httpError(409, problem(409, 'INVALID_STATE')))).toBe(false)
  })
  test('PROFILE_NOT_READY is retried while provisioning; client errors are not', () => {
    const notReady = httpError(409, problem(409, 'PROFILE_NOT_READY'))
    expect(profileRetry(0, notReady)).toBe(true)
    expect(profileRetry(19, notReady)).toBe(true)
    expect(profileRetry(20, notReady)).toBe(false)
    expect(profileRetryDelay(3, notReady)).toBe(1500)
    expect(profileRetry(0, httpError(422, problem(422, 'VALIDATION_FAILED')))).toBe(false)
    expect(profileRetry(0, httpError(403, problem(403, 'FORBIDDEN')))).toBe(false)
    expect(profileRetry(0, httpError(503, problem(503, 'DEPENDENCY_UNAVAILABLE')))).toBe(true)
    expect(profileRetry(1, httpError(503, problem(503, 'DEPENDENCY_UNAVAILABLE')))).toBe(false)
    expect(profileRetry(0, new AxiosError('canceled', 'ERR_CANCELED'))).toBe(false)
  })
  test('a profile that is still provisioning becomes available after retries', async () => {
    tokenStore.set(jwtFor(USER_A), 'r')
    let attempts = 0
    respond = () => (++attempts < 3 ? { status: 409, data: problem(409, 'PROFILE_NOT_READY') } : { status: 200, data: profileOf(USER_A) })
    const client = new QueryClient()
    const data = await client.fetchQuery({ queryKey: profileKeys.me(USER_A), queryFn: ({ signal }) => profileApi.getMyProfile({ signal }), retry: profileRetry, retryDelay: 1 })
    expect(data.userId).toBe(USER_A)
    expect(attempts).toBe(3)
  })
})

describe('user-scoped cache and session isolation', () => {
  test('the cache key user comes from the access token subject (not trusted for authorization)', () => {
    expect(getTokenSubject(jwtFor(USER_A))).toBe(USER_A)
    for (const bad of [null, '', 'abc', 'a.!!!.c', `${b64url({})}.${b64url({ sub: 42 })}.s`]) expect(getTokenSubject(bad)).toBeNull()
    expect(getSessionUserId()).toBeNull()
    tokenStore.set(jwtFor(USER_B), 'r')
    expect(getSessionUserId()).toBe(USER_B)
    expect(profileKeys.me(USER_B)).toEqual(['profile', USER_B, 'me'])
  })
  test('sign-in, sign-out and re-login remove cached profiles and cancel in-flight Profile queries', async () => {
    const client = new QueryClient()
    const unbind = bindProfileSession(client)
    try {
      tokenStore.set(jwtFor(USER_A), 'r')
      client.setQueryData(profileKeys.me(USER_A), profileOf(USER_A, { fullName: 'Learner A' }))
      client.setQueryData(['unrelated'], 1)
      let signal
      const pending = client.fetchQuery({ queryKey: profileKeys.educations(USER_A), queryFn: ctx => { signal = ctx.signal; return new Promise(() => {}) } })
      pending.catch(() => {})
      tokenStore.clear()
      expect(signal.aborted).toBe(true)
      expect(client.getQueryData(profileKeys.me(USER_A))).toBeUndefined()
      expect(client.getQueryData(['unrelated'])).toBe(1)
      client.setQueryData(profileKeys.me(USER_A), profileOf(USER_A))
      tokenStore.set(jwtFor(USER_B), 'r')
      expect(client.getQueryCache().findAll({ queryKey: ['profile'] })).toHaveLength(0)
    } finally { unbind() }
  })
  test('another tab: a token refresh for the same user keeps the cache, an account switch clears it', () => {
    const client = new QueryClient()
    const unbind = bindProfileSession(client)
    try {
      tokenStore.set(jwtFor(USER_A), 'r')
      client.setQueryData(profileKeys.me(USER_A), profileOf(USER_A))
      const storageEvent = () => listeners.forEach(listener => listener({ key: 'access_token' }))
      expect(listeners.size).toBeGreaterThan(0)
      storage.set('access_token', `${jwtFor(USER_A)}x`) // rotated token, same subject
      storageEvent()
      expect(client.getQueryData(profileKeys.me(USER_A))).toBeDefined()
      storage.set('access_token', jwtFor(USER_B))
      storageEvent()
      expect(client.getQueryData(profileKeys.me(USER_A))).toBeUndefined()
    } finally { unbind() }
  })
  test('a mutation started by account A never writes into the cache after a session change', async () => {
    const client = new QueryClient()
    const unbind = bindProfileSession(client)
    try {
      tokenStore.set(jwtFor(USER_A), 'r')
      let release
      respond = () => new Promise(resolve => { release = () => resolve({ status: 200, data: profileOf(USER_A, { fullName: 'Learner A' }) }) })
      const observer = new MutationObserver(client, profileMutationOptions(...PROFILE_MUTATIONS.updateProfile, client))
      const running = observer.mutate({ fullName: 'Learner A' }).catch(error => error)
      await vi.waitFor(() => expect(calls).toHaveLength(1))
      const signal = calls[0].signal
      tokenStore.set(jwtFor(USER_B), 'r')
      expect(signal.aborted).toBe(true)
      release()
      await running
      expect(client.getQueryData(profileKeys.me(USER_A))).toBeUndefined()
      expect(client.getQueryData(profileKeys.me(USER_B))).toBeUndefined()
    } finally { unbind() }
  })
  test('a successful update of the current account replaces its cached profile', async () => {
    const client = new QueryClient()
    tokenStore.set(jwtFor(USER_A), 'r')
    respond = () => ({ status: 200, data: profileOf(USER_A, { fullName: 'Learner A' }) })
    const observer = new MutationObserver(client, profileMutationOptions(...PROFILE_MUTATIONS.updateProfile, client))
    await observer.mutate({ fullName: 'Learner A' })
    expect(client.getQueryData(profileKeys.me(USER_A))).toMatchObject({ fullName: 'Learner A' })
  })
  test('mutations require a signed-in session', async () => {
    const observer = new MutationObserver(new QueryClient(), profileMutationOptions(...PROFILE_MUTATIONS.deleteAvatar))
    await expect(observer.mutate()).rejects.toThrow('Not signed in')
    expect(calls).toHaveLength(0)
  })
})

describe('pages render the real profile, never a local fallback', () => {
  const renderPage = element => renderToStaticMarkup(<QueryClientProvider client={appQueryClient}><MemoryRouter>{element}</MemoryRouter></QueryClientProvider>)
  test('loading, provisioning and error states', () => {
    expect(renderToStaticMarkup(<ProfileStatus query={{ profile: null, isPending: true }} />)).toContain('Loading your profile')
    expect(renderToStaticMarkup(<ProfileStatus query={{ profile: null, provisioning: true }} />)).toContain('Setting up your profile')
    const failed = renderToStaticMarkup(<ProfileStatus query={{ profile: null, isError: true, error: httpError(503, problem(503, 'DEPENDENCY_UNAVAILABLE')) }} />)
    expect(failed).toContain('role="alert"')
    expect(failed).toContain('Try again')
    expect(renderToStaticMarkup(<ProfileStatus query={{ profile: profileOf(USER_A) }} />)).toBe('')
  })
  test('My Profile shows the cached Profile of the signed-in account; unsupported fields are marked', () => {
    tokenStore.set(jwtFor(USER_A), 'r')
    appQueryClient.setQueryData(profileKeys.me(USER_A), profileOf(USER_A, { fullName: 'Learner A', bio: 'Algebra fan', location: LOCATION, onboardingStatus: 'COMPLETED', learner: { currentGrade: 'Grade 9', visibility: 'PUBLIC', missingFields: [] } }))
    const markup = renderPage(<MyProfilePage />)
    for (const text of ['Learner A', 'Algebra fan', 'Hai Chau, Da Nang', 'Grade 9', '2 of 2 required details', 'Complete — visible to tutors', 'Edit Profile', 'Edit Learner Profile', 'Not supported yet']) expect(markup).toContain(text)
    expect(markup).not.toMatch(/Profile completed|Profile pending|% complete/)
    expect(markup).not.toMatch(/\(mock\)|Demo Mode — your saved details|sample profile|Quang Huy/)
  })
  test('another account sees nothing of the previous account', () => {
    tokenStore.set(jwtFor(USER_A), 'r')
    appQueryClient.setQueryData(profileKeys.me(USER_A), profileOf(USER_A, { fullName: 'Learner A' }))
    tokenStore.set(jwtFor(USER_B), 'r')
    const markup = renderPage(<MyProfilePage />)
    expect(markup).not.toContain('Learner A')
    expect(markup).toContain('Loading your profile')
    expect(markup).not.toContain('Edit Profile')
  })
  test('learner actions stay gated until the Backend reports the learner profile complete', () => {
    tokenStore.set(jwtFor(USER_A), 'r')
    appQueryClient.setQueryData(profileKeys.me(USER_A), profileOf(USER_A, { fullName: 'Learner A', learner: { currentGrade: 'Grade 9', missingFields: [] } }))
    expect(renderPage(<LearnerActionPage action="find-tutors" />)).toContain('Find Tutors')
    appQueryClient.setQueryData(profileKeys.me(USER_A), profileOf(USER_A, { learner: { currentGrade: 'Grade 9', missingFields: ['fullName'] } }))
    expect(renderPage(<LearnerActionPage action="find-tutors" />)).toContain('Complete your learner profile')
  })
  test('no Learner Profile mock or local fallback remains in application code', () => {
    const sources = import.meta.glob(['/src/entities/profile/**/*.{js,jsx}'], { query: '?raw', import: 'default', eager: true })
    for (const [file, text] of Object.entries(sources)) {
      expect([file, text.match(/completeMockLearnerProfile|saveMockPersonalProfile|learnerProfileCompleted|getMockLearnerUser/)?.[0] ?? null]).toEqual([file, null])
    }
  })
})

describe('account email, avatar expiry and educations', () => {
  const renderPage = element => renderToStaticMarkup(<QueryClientProvider client={appQueryClient}><MemoryRouter>{element}</MemoryRouter></QueryClientProvider>)
  const signedA = () => { tokenStore.set(jwtFor(USER_A), 'r'); return USER_A }
  test('the email comes from Identity GET /api/v1/users/me with the bearer token', async () => {
    signedA()
    respond = () => ({ status: 200, data: { userId: USER_A, email: 'a@example.test', roles: ['LEARNER'] } })
    expect(await getCurrentAccount()).toMatchObject({ email: 'a@example.test' })
    expect(calls[0]).toMatchObject({ method: 'get', url: '/api/v1/users/me' })
    expect(calls[0].headers.Authorization).toBe(`Bearer ${jwtFor(USER_A)}`)
  })
  test('My Profile shows the Identity email only when it belongs to the signed-in user', () => {
    signedA()
    appQueryClient.setQueryData(profileKeys.me(USER_A), profileOf(USER_A, { fullName: 'Learner A' }))
    appQueryClient.setQueryData(profileKeys.account(USER_A), { userId: USER_A, email: 'a@example.test', roles: ['LEARNER'] })
    expect(renderPage(<MyProfilePage />)).toContain('a@example.test')
    appQueryClient.setQueryData(profileKeys.account(USER_A), { userId: USER_B, email: 'b@example.test', roles: ['LEARNER'] })
    expect(renderPage(<MyProfilePage />)).not.toContain('b@example.test')
  })
  test('the account entry is cleared with the Profile cache on a session change', () => {
    const client = new QueryClient()
    const unbind = bindProfileSession(client)
    try {
      signedA()
      client.setQueryData(profileKeys.account(USER_A), { userId: USER_A, email: 'a@example.test' })
      tokenStore.clear()
      expect(client.getQueryData(profileKeys.account(USER_A))).toBeUndefined()
    } finally { unbind() }
  })
  test('avatar links refresh from the Backend expiry, never from a fixed host or TTL', () => {
    const now = Date.parse('2026-11-25T00:00:00Z')
    expect(avatarRefreshDelay({ url: 'https://cdn.example/a', expiresAt: '2026-11-25T00:05:00Z' }, now)).toBe(270_000)
    expect(avatarRefreshDelay({ url: 'https://cdn.example/a', expiresAt: '2026-11-25T00:00:10Z' }, now)).toBe(5_000)
    expect(avatarRefreshDelay({ url: 'https://cdn.example/a' }, now)).toBe(60_000)
    expect(isAvatarLinkFresh({ expiresAt: '2026-11-25T00:05:00Z' }, now)).toBe(true)
    expect(isAvatarLinkFresh({ expiresAt: '2026-11-24T23:59:00Z' }, now)).toBe(false)
    const sources = import.meta.glob(['/src/entities/profile/**/*.{js,jsx}'], { query: '?raw', import: 'default', eager: true })
    for (const [file, text] of Object.entries(sources)) expect([file, /localhost:\d|127\.0\.0\.1|59100|X-Amz-/.test(text)]).toEqual([file, false])
  })
  test('Remove photo appears only when the Profile has an avatar', () => {
    signedA()
    appQueryClient.setQueryData(profileKeys.me(USER_A), profileOf(USER_A, { fullName: 'Learner A' }))
    expect(renderPage(<MyProfilePage />)).not.toContain('Remove photo')
    appQueryClient.setQueryData(profileKeys.me(USER_A), profileOf(USER_A, { fullName: 'Learner A', avatarUrl: `/api/v1/profiles/${USER_A}/avatar` }))
    expect(renderPage(<MyProfilePage />)).toContain('Remove photo')
  })
  test('education form values map to EducationWrite and are validated like the contract', () => {
    const values = { institutionName: '  DUT ', degree: ' ', fieldOfStudy: 'CS', startYear: '2022', endYear: '', description: '' }
    expect(toEducationPayload(values)).toEqual({ institutionName: 'DUT', degree: null, fieldOfStudy: 'CS', startYear: 2022, endYear: null, description: null })
    expect(validateEducation(values)).toBe('')
    expect(validateEducation({ ...values, institutionName: ' ' })).toMatch(/school or institution/)
    expect(validateEducation({ ...values, institutionName: 'x'.repeat(256) })).toMatch(/255/)
    expect(validateEducation({ ...values, degree: 'x'.repeat(151) })).toMatch(/150/)
    expect(validateEducation({ ...values, startYear: '20.5' })).toMatch(/whole number from 1 to 9999/)
    expect(validateEducation({ ...values, startYear: '0' })).toMatch(/whole number from 1 to 9999/)
    expect(validateEducation({ ...values, startYear: '2026', endYear: '2020' })).toMatch(/before start/)
    expect(toEducationValues({ institutionName: 'DUT', degree: null, fieldOfStudy: null, startYear: 2022, endYear: 2026, description: null })).toEqual({ institutionName: 'DUT', degree: '', fieldOfStudy: '', startYear: '2022', endYear: '2026', description: '' })
    expect([formatEducationYears({ startYear: 2022, endYear: 2026 }), formatEducationYears({ startYear: 2022 }), formatEducationYears({ endYear: 2026 }), formatEducationYears({})]).toEqual(['2022 – 2026', 'From 2022', 'Until 2026', ''])
  })
  test('the Education section renders the cached list, the empty state and loading', () => {
    signedA()
    expect(renderPage(<EducationSection />)).toContain('Loading education')
    appQueryClient.setQueryData(profileKeys.educations(USER_A), [])
    expect(renderPage(<EducationSection />)).toContain('No education added yet.')
    appQueryClient.setQueryData(profileKeys.educations(USER_A), [{ id: 'e1', institutionName: 'DUT', degree: 'BSc', fieldOfStudy: 'CS', startYear: 2022, endYear: 2026, description: 'Robotics club' }])
    const markup = renderPage(<EducationSection />)
    for (const text of ['DUT', 'BSc · CS', '2022 – 2026', 'Robotics club', 'Add education', 'aria-label="Edit education: DUT"', 'aria-label="Delete education: DUT"']) expect(markup).toContain(text)
  })
  test('education mutations invalidate the list of the current user', async () => {
    const client = new QueryClient()
    signedA()
    client.setQueryData(profileKeys.educations(USER_A), [])
    respond = () => ({ status: 201, data: { id: 'e1', institutionName: 'DUT' } })
    await new MutationObserver(client, profileMutationOptions(...PROFILE_MUTATIONS.createEducation, client)).mutate({ institutionName: 'DUT' })
    expect(client.getQueryState(profileKeys.educations(USER_A)).isInvalidated).toBe(true)
  })
})

