import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import * as onboarding from '@/entities/onboarding'

// Local workspace for the tutor application draft only (BE-012). Learner/personal details
// are in the Profile Service. It exists only for a signed-in session and grants nothing.
const WORKSPACE_KEY = 'tutornet.ui-preview.authenticated-tutor.v1'
const LEGACY_PREVIEW_KEYS = ['tutornet.ui-preview.onboarding.v2', 'tutornet.ui-preview.onboarding.v1']

let storage
let auth
const signIn = () => auth.set('access_token', 'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1c2VyIn0.signature')
const signOut = () => auth.delete('access_token')

beforeEach(() => {
  storage = new Map()
  auth = new Map()
  vi.stubGlobal('sessionStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) })
  vi.stubGlobal('localStorage', { getItem: key => auth.get(key) ?? null, setItem: (key, value) => auth.set(key, value), removeItem: key => auth.delete(key) })
  onboarding.resetMockOnboarding()
})
afterEach(() => { onboarding.resetMockOnboarding(); vi.unstubAllGlobals(); vi.unstubAllEnvs() })

test('signed-out visitors have no workspace and cannot create one', () => {
  expect(onboarding.ensureMockWorkspace()).toBe(false)
  expect(onboarding.getMockOnboarding()).toBeNull()
  expect(onboarding.startMockTutorApplication()).toBe(false)
  expect(onboarding.saveMockTutorDraft({ headline: 'Someone' })).toBe(false)
  expect(storage.size).toBe(0)
})
test('removed registration/verification preview API is gone', () => {
  for (const name of ['registerMockAccount', 'verifyMockEmail', 'activateAuthenticatedMockAccount', 'startAuthenticatedTutorDemo', 'getMockProfileUser', 'getMockLearnerUser', 'MOCK_ONBOARDING_KEY',
    // Learner/personal profile now comes from the Profile Service only (no local fallback).
    'completeMockLearnerProfile', 'saveMockPersonalProfile']) {
    expect(onboarding[name]).toBeUndefined()
  }
})
test.each(LEGACY_PREVIEW_KEYS)('a stale preview session (%s) grants nothing and is cleared on reset', async key => {
  storage.set(key, JSON.stringify({ version: 2, email: 'preview@example.com', status: 'EMAIL_VERIFIED', role: 'learner', learnerProfileCompleted: true, tutorApplication: 'APPROVED' }))
  vi.resetModules()
  const refreshed = await import('@/entities/onboarding')
  expect(refreshed.getMockOnboarding()).toBeNull()
  signIn()
  expect(refreshed.getMockOnboarding()).toBeNull()
  refreshed.resetMockOnboarding()
  expect(storage.has(key)).toBe(false)
})
test('a signed-in session opens a fresh Learner workspace', () => {
  signIn()
  expect(onboarding.ensureMockWorkspace()).toBe(true)
  expect(onboarding.getMockOnboarding()).toMatchObject({ status: 'EMAIL_VERIFIED', role: 'learner', tutorApplication: 'NONE', email: '' })
  expect(onboarding.getMockOnboarding()).not.toHaveProperty('personalProfile')
  expect(onboarding.getMockOnboarding()).not.toHaveProperty('learnerProfile')
  expect([...storage.keys()]).toEqual([WORKSPACE_KEY])
  expect(onboarding.ensureMockWorkspace()).toBe(true)
  signOut()
  expect(onboarding.getMockOnboarding()).toBeNull()
})
test('the tutor application never switches the Learner role', () => {
  signIn(); onboarding.ensureMockWorkspace()
  expect(onboarding.submitMockTutorApplication()).toBe(false)
  expect(onboarding.startMockTutorApplication()).toBe(true)
  expect(onboarding.getMockOnboarding()).toMatchObject({ role: 'learner', tutorApplication: 'DRAFT' })
  expect(onboarding.submitMockTutorApplication()).toBe(true)
  expect(onboarding.submitMockTutorApplication()).toBe(false)
  expect(onboarding.getMockOnboarding()).toMatchObject({ role: 'learner', tutorApplication: 'SUBMITTED' })
})
test('refresh rehydrates the workspace of the signed-in session', async () => {
  signIn(); onboarding.ensureMockWorkspace()
  onboarding.startMockTutorApplication(); onboarding.saveMockTutorDraft({ headline: 'Math tutor' })
  vi.resetModules()
  const refreshed = await import('@/entities/onboarding')
  expect(refreshed.getMockOnboarding()).toEqual(onboarding.getMockOnboarding())
})
test.each([
  'bad JSON',
  JSON.stringify({ version: 3, email: '', status: 'EMAIL_VERIFIED', role: 'tutor', tutorApplication: 'SUBMITTED' }),
  JSON.stringify({ version: 3, email: '', status: 'REGISTERED_UNVERIFIED', role: 'learner', tutorApplication: 'NONE' }),
  JSON.stringify({ version: 3, email: '', status: 'EMAIL_VERIFIED', role: 'learner', tutorApplication: 'APPROVED' }),
  // A v2 workspace carried a local learner/personal profile: it is ignored, never migrated.
  JSON.stringify({ version: 2, email: '', status: 'EMAIL_VERIFIED', role: 'learner', learnerProfileCompleted: true, tutorApplication: 'NONE', personalProfile: { fullName: 'Local Name' } }),
])('ignores malformed, approved or legacy workspace storage: %s', async value => {
  storage.set(WORKSPACE_KEY, value)
  signIn()
  vi.resetModules()
  expect((await import('@/entities/onboarding')).getMockOnboarding()).toBeNull()
})
test('unavailable storage falls back to memory', () => {
  vi.stubGlobal('sessionStorage', { getItem() { return null }, setItem() { throw new Error('Disabled') }, removeItem() { throw new Error('Disabled') } })
  signIn()
  expect(onboarding.ensureMockWorkspace()).toBe(true)
  expect(onboarding.getMockOnboarding().status).toBe('EMAIL_VERIFIED')
})
test('saved tutor draft survives refresh with text only and is not submitted', async () => {
  signIn(); onboarding.ensureMockWorkspace(); onboarding.startMockTutorApplication()
  onboarding.saveMockTutorDraft({ fullName: 'Local Name', headline: 'Math tutor', photo: { name: 'identity.png' }, education: 'University', subjects: ['math'] })
  expect(onboarding.getMockOnboarding().tutorApplication).toBe('DRAFT')
  expect(storage.get(WORKSPACE_KEY)).not.toContain('identity.png')
  vi.resetModules()
  expect((await import('@/entities/onboarding')).getMockOnboarding().tutorDraft).toMatchObject({ headline: 'Math tutor', education: 'University', subjects: ['math'] })
})
test('review simulation supports rejection and resubmission but never approval', () => {
  vi.stubEnv('DEV', true)
  signIn(); onboarding.ensureMockWorkspace(); onboarding.startMockTutorApplication()
  onboarding.submitMockTutorApplication({ headline: 'Math tutor' })
  expect(Number.isFinite(Date.parse(onboarding.getMockOnboarding().submittedAt))).toBe(true)
  expect(onboarding.reviewMockTutorApplication('APPROVED')).toBe(false)
  expect(onboarding.getMockOnboarding().tutorApplication).toBe('SUBMITTED')
  expect(onboarding.reviewMockTutorApplication('REJECTED')).toBe(true)
  expect(onboarding.getMockOnboarding().rejectionReason).toContain('teaching experience')
  expect(onboarding.reopenMockTutorApplication()).toBe(true)
  expect(onboarding.getMockOnboarding()).toMatchObject({ role: 'learner', tutorApplication: 'DRAFT', tutorDraft: { headline: 'Math tutor' } })
})
test('production cannot trigger review simulations', () => {
  vi.stubEnv('DEV', false)
  signIn(); onboarding.ensureMockWorkspace(); onboarding.startMockTutorApplication(); onboarding.submitMockTutorApplication()
  expect(onboarding.reviewMockTutorApplication('REJECTED')).toBe(false)
  expect(onboarding.getMockOnboarding().tutorApplication).toBe('SUBMITTED')
})
test('a new session (reset on sign-in/sign-out) cannot inherit the previous workspace', () => {
  signIn(); onboarding.ensureMockWorkspace()
  onboarding.startMockTutorApplication(); onboarding.saveMockTutorDraft({ fullName: 'First Person', headline: 'First draft' })
  onboarding.resetMockOnboarding()
  expect(storage.has(WORKSPACE_KEY)).toBe(false)
  onboarding.ensureMockWorkspace()
  expect(onboarding.getMockOnboarding()).toMatchObject({ tutorApplication: 'NONE', tutorDraft: { fullName: '', headline: '' } })
})
test('workspace writes never touch authentication storage', () => {
  auth = new Map([['access_token', 'original-token'], ['refresh_token', 'original-refresh']])
  vi.stubGlobal('localStorage', { getItem: key => auth.get(key) ?? null, setItem: () => { throw new Error('Auth write forbidden') }, removeItem: () => { throw new Error('Auth removal forbidden') } })
  expect(onboarding.ensureMockWorkspace()).toBe(true)
  expect(onboarding.startMockTutorApplication()).toBe(true)
  expect(onboarding.saveMockTutorDraft({ headline: 'Saved' })).toBe(true)
  expect(onboarding.submitMockTutorApplication()).toBe(true)
  expect(auth.get('access_token')).toBe('original-token')
  expect(auth.get('refresh_token')).toBe('original-refresh')
})
