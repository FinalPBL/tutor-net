import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { ACCOUNT_MODE_KEY, getRememberedMode, rememberMode, resolveAccountMode } from '@/features/account-mode/model/accountMode'
// Default source is a real Identity session; roles come from Identity only.
const resolve = (roles, extra = {}) => resolveAccountMode({ user: { id: 'test', roles }, source: 'authenticated', ...extra })

let storage
beforeEach(() => {
  storage = new Map()
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, String(value)), removeItem: key => storage.delete(key) })
})
afterEach(() => vi.unstubAllGlobals())

test('a learner sees Become a Tutor and has no Tutor mode, whatever mode is requested', () => {
  expect(resolve(['learner'], { preferredMode: 'tutor' })).toMatchObject({ applicationLabel: 'Become a Tutor', mode: 'learner', canSwitch: false, isAuthorizedTutor: false })
})
test('FIX-12: an account with LEARNER and TUTOR opens in Learner mode without a saved preference', () => {
  expect(resolve(['learner', 'tutor']).mode).toBe('learner')
  expect(resolve(['learner']).mode).toBe('learner')
})
test('assigned tutors switch presentation without changing assigned roles', () => {
  const roles = Object.freeze(['learner', 'tutor'])
  expect(resolve(roles, { preferredMode: 'tutor' })).toMatchObject({ mode: 'tutor', canSwitch: true, isAuthorizedTutor: true, applicationLabel: null })
  expect(resolve(roles, { preferredMode: 'learner' }).mode).toBe('learner')
  expect(roles).toEqual(['learner', 'tutor'])
})
test('a TUTOR-only account always uses Tutor mode and cannot switch to a Learner mode it lacks', () => {
  expect(resolve(['tutor'])).toMatchObject({ mode: 'tutor', canSwitch: false, isAuthorizedTutor: true, applicationLabel: null })
  expect(resolve(['tutor'], { preferredMode: 'learner' }).mode).toBe('tutor')
})
test('an unknown saved mode falls back to Learner', () => {
  expect(resolve(['learner', 'tutor'], { preferredMode: 'admin' }).mode).toBe('learner')
})
test('static sample cannot establish authorization', () => {
  expect(resolve(['tutor'], { source: 'sample', preferredMode: 'tutor' })).toMatchObject({ canSwitch: false, mode: 'learner', applicationLabel: 'Become a Tutor', user: { roles: ['learner'] } })
})
test.each(['preview', 'authenticated-account', 'authenticated-demo', 'untrusted', undefined])('source %s is never a role source (removed demo identities)', source => {
  expect(resolve(['learner', 'tutor'], { source, preferredMode: 'tutor' })).toMatchObject({
    isAuthorizedTutor: false, canSwitch: false, mode: 'learner', user: { roles: ['learner'] },
  })
})
test('no tutor-application state is exposed any more (no simulated application)', () => {
  const account = resolve(['learner'])
  for (const field of ['application', 'applicationStatus', 'localApplication']) expect(account).not.toHaveProperty(field)
})

test('FIX-12: the chosen mode is remembered per account across reloads', async () => {
  expect(rememberMode('user-a', 'tutor')).toBe(true)
  expect(rememberMode('user-b', 'learner')).toBe(true)
  vi.resetModules() // a reload: module state is gone, storage stays
  const reloaded = await import('@/features/account-mode/model/accountMode')
  expect(reloaded.getRememberedMode('user-a')).toBe('tutor')
  expect(reloaded.getRememberedMode('user-b')).toBe('learner')
  expect(reloaded.getRememberedMode('user-c')).toBeNull()
})
test('a remembered Tutor mode never grants Tutor mode to an account without TUTOR', () => {
  rememberMode('user-a', 'tutor')
  expect(resolve(['learner'], { preferredMode: getRememberedMode('user-a') })).toMatchObject({ mode: 'learner', canSwitch: false })
})
test('the preference stores only account ids and mode names, never roles or tokens', () => {
  rememberMode('user-a', 'tutor')
  expect(JSON.parse(storage.get(ACCOUNT_MODE_KEY))).toEqual({ 'user-a': 'tutor' })
  expect(rememberMode('user-a', 'admin')).toBe(false)
  expect(rememberMode(null, 'tutor')).toBe(false)
  expect(JSON.parse(storage.get(ACCOUNT_MODE_KEY))).toEqual({ 'user-a': 'tutor' })
})
test('malformed stored preferences are ignored', () => {
  for (const raw of ['not json', '[1,2]', '{"user-a":"admin"}', 'null']) {
    storage.set(ACCOUNT_MODE_KEY, raw)
    expect(getRememberedMode('user-a')).toBeNull()
  }
})
test('the remembered list is capped', () => {
  for (let i = 0; i < 25; i++) rememberMode(`user-${i}`, 'learner')
  const saved = JSON.parse(storage.get(ACCOUNT_MODE_KEY))
  expect(Object.keys(saved)).toHaveLength(20)
  expect(saved).toHaveProperty('user-24')
  expect(saved).not.toHaveProperty('user-0')
})
test('unavailable storage keeps the choice in memory', () => {
  vi.stubGlobal('localStorage', { getItem() { throw new Error('Disabled') }, setItem() { throw new Error('Disabled') }, removeItem() {} })
  expect(rememberMode('user-a', 'tutor')).toBe(true)
  expect(getRememberedMode('user-a')).toBe('tutor')
})
