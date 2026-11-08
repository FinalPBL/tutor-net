import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import * as onboarding from '@/entities/onboarding'

let storage
beforeEach(() => {
  storage = new Map()
  vi.stubGlobal('sessionStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) })
  onboarding.resetMockOnboarding()
})
afterEach(() => { onboarding.resetMockOnboarding(); vi.unstubAllGlobals() })

test('verified learners can enter Dashboard without selecting a role or completing a profile', () => {
  expect(onboarding.verifyMockEmail()).toBe(false)
  expect(onboarding.completeMockLearnerProfile()).toBe(false)
  expect(onboarding.startMockTutorApplication()).toBe(false)
  expect(onboarding.registerMockAccount('student@example.com')).toBe(true)
  expect(onboarding.getMockOnboarding()).toMatchObject({ status: 'REGISTERED_UNVERIFIED', role: 'learner', learnerProfileCompleted: false })
  expect(onboarding.completeMockLearnerProfile()).toBe(false)
  expect(onboarding.verifyMockEmail()).toBe(true)
  expect(onboarding.getMockOnboarding()).toMatchObject({ status: 'EMAIL_VERIFIED', role: 'learner', learnerProfileCompleted: false })
  expect([...storage.keys()]).toEqual([onboarding.MOCK_ONBOARDING_KEY])
})
test('profile completion and tutor application are independent and never switch the Learner role', () => {
  onboarding.registerMockAccount('student@example.com'); onboarding.verifyMockEmail()
  expect(onboarding.submitMockTutorApplication()).toBe(false)
  expect(onboarding.startMockTutorApplication()).toBe(true)
  expect(onboarding.getMockOnboarding()).toMatchObject({ role: 'learner', tutorApplication: 'DRAFT', learnerProfileCompleted: false })
  expect(onboarding.submitMockTutorApplication()).toBe(true)
  expect(onboarding.submitMockTutorApplication()).toBe(false)
  expect(onboarding.getMockOnboarding()).toMatchObject({ role: 'learner', tutorApplication: 'SUBMITTED', learnerProfileCompleted: false })
  expect(onboarding.completeMockLearnerProfile()).toBe(true)
  expect(onboarding.getMockOnboarding()).toMatchObject({ role: 'learner', learnerProfileCompleted: true })
})
test('new registration clears optional profile and application progress', () => {
  onboarding.registerMockAccount('student@example.com'); onboarding.verifyMockEmail()
  onboarding.completeMockLearnerProfile(); onboarding.startMockTutorApplication(); onboarding.submitMockTutorApplication()
  onboarding.registerMockAccount('new@example.com')
  expect(onboarding.getMockOnboarding()).toMatchObject({ status: 'REGISTERED_UNVERIFIED', role: 'learner', learnerProfileCompleted: false, tutorApplication: 'NONE' })
})
test('refresh rehydrates all preview flags', async () => {
  onboarding.registerMockAccount('student@example.com'); onboarding.verifyMockEmail()
  onboarding.completeMockLearnerProfile(); onboarding.startMockTutorApplication()
  vi.resetModules()
  const refreshed = await import('@/entities/onboarding')
  expect(refreshed.getMockOnboarding()).toEqual(onboarding.getMockOnboarding())
})
test.each([
  ['REGISTERED_UNVERIFIED', null, 'REGISTERED_UNVERIFIED'],
  ['EMAIL_VERIFIED', null, 'EMAIL_VERIFIED'],
  ['ROLE_SELECTED', 'tutor', 'EMAIL_VERIFIED'],
  ['PROFILE_COMPLETED', 'tutor', 'EMAIL_VERIFIED'],
  ['PROFILE_COMPLETED', 'learner', 'EMAIL_VERIFIED'],
])('migrates legacy %s/%s to default Learner without stale redirects', async (status, role, expected) => {
  storage.set('tutornet.ui-preview.onboarding.v1', JSON.stringify({ version: 1, email: 'student@example.com', status, role }))
  vi.resetModules()
  const refreshed = await import('@/entities/onboarding')
  expect(refreshed.getMockOnboarding()).toMatchObject({ version: 2, status: expected, role: 'learner', learnerProfileCompleted: false, tutorApplication: 'NONE' })
  expect(storage.has('tutornet.ui-preview.onboarding.v1')).toBe(false)
  expect(storage.has(onboarding.MOCK_ONBOARDING_KEY)).toBe(true)
})
test.each(['bad JSON', JSON.stringify({ version: 2, email: 'student@example.com', status: 'EMAIL_VERIFIED', role: 'tutor', learnerProfileCompleted: true, tutorApplication: 'SUBMITTED' }), JSON.stringify({ version: 2, email: 'student@example.com', status: 'REGISTERED_UNVERIFIED', role: 'learner', learnerProfileCompleted: true, tutorApplication: 'NONE' })])('ignores malformed preview storage: %s', async value => {
  storage.set(onboarding.MOCK_ONBOARDING_KEY, value)
  vi.resetModules()
  expect((await import('@/entities/onboarding')).getMockOnboarding()).toBeNull()
})
test('unavailable storage falls back to memory', () => {
  vi.stubGlobal('sessionStorage', { setItem() { throw new Error('Disabled') }, removeItem() { throw new Error('Disabled') } })
  expect(onboarding.registerMockAccount('student@example.com')).toBe(true)
  expect(onboarding.getMockOnboarding().status).toBe('REGISTERED_UNVERIFIED')
})

test('personal and learner data share persisted preview state without retaining photos', async () => {
  onboarding.registerMockAccount('student@example.com'); onboarding.verifyMockEmail()
  expect(onboarding.saveMockPersonalProfile({ fullName: '', phone: 'bad' })).toBe(false)
  expect(onboarding.saveMockPersonalProfile({ fullName: 'Demo Learner', phone: '+84 901234567', location: 'Da Nang', bio: 'Learning mathematics' })).toBe(true)
  onboarding.completeMockLearnerProfile({ grade: '9', location: 'hai-chau', interestedSubjects: ['math'], learningGoal: 'Improve algebra', photo: { name: 'private.png' } })
  expect(onboarding.getMockProfileUser().name).toBe('Demo Learner')
  expect(onboarding.getMockOnboarding().learnerProfile.interestedSubjects).toEqual(['math'])
  expect(storage.get(onboarding.MOCK_ONBOARDING_KEY)).not.toContain('private.png')
  vi.resetModules()
  const refreshed = await import('@/entities/onboarding')
  expect(refreshed.getMockOnboarding()).toEqual(onboarding.getMockOnboarding())
})
test('saved tutor draft survives refresh with text only and is not submitted', async () => {
  onboarding.registerMockAccount('student@example.com'); onboarding.verifyMockEmail(); onboarding.startMockTutorApplication()
  onboarding.saveMockTutorDraft({ fullName: 'Demo Learner', headline: 'Math tutor', photo: { name: 'identity.png' }, education: 'University', subjects: ['math'] })
  expect(onboarding.getMockOnboarding().tutorApplication).toBe('DRAFT')
  expect(storage.get(onboarding.MOCK_ONBOARDING_KEY)).not.toContain('identity.png')
  vi.resetModules()
  expect((await import('@/entities/onboarding')).getMockOnboarding().tutorDraft).toMatchObject({ headline: 'Math tutor', education: 'University', subjects: ['math'] })
})
test('review demo supports rejection and resubmission, preserves Learner and never changes auth role', () => {
  vi.stubEnv('DEV', true)
  onboarding.registerMockAccount('student@example.com'); onboarding.verifyMockEmail(); onboarding.startMockTutorApplication()
  expect(onboarding.reviewMockTutorApplication('APPROVED')).toBe(false)
  onboarding.submitMockTutorApplication({ headline: 'Math tutor' })
  const submittedAt = onboarding.getMockOnboarding().submittedAt
  expect(Number.isFinite(Date.parse(submittedAt))).toBe(true)
  expect(onboarding.submitMockTutorApplication()).toBe(false)
  expect(onboarding.reviewMockTutorApplication('REJECTED')).toBe(true)
  expect(onboarding.getMockOnboarding().rejectionReason).toContain('teaching experience')
  expect(onboarding.reopenMockTutorApplication()).toBe(true)
  expect(onboarding.getMockOnboarding().tutorDraft.headline).toBe('Math tutor')
  onboarding.submitMockTutorApplication(); onboarding.reviewMockTutorApplication('APPROVED')
  expect(onboarding.getMockOnboarding().role).toBe('learner')
  expect(onboarding.getMockProfileUser().roles).toEqual(['learner', 'tutor'])
  expect(onboarding.getMockLearnerUser().roles).toEqual(['learner'])
  vi.unstubAllEnvs()
})
test('production cannot trigger review simulations', () => {
  vi.stubEnv('DEV', false)
  onboarding.registerMockAccount('student@example.com'); onboarding.verifyMockEmail(); onboarding.startMockTutorApplication(); onboarding.submitMockTutorApplication()
  expect(onboarding.reviewMockTutorApplication('APPROVED')).toBe(false)
  expect(onboarding.getMockProfileUser().roles).toEqual(['learner'])
  vi.unstubAllEnvs()
})
test('a different demo registration cannot inherit saved profile or application', () => {
  onboarding.registerMockAccount('first@example.com'); onboarding.verifyMockEmail()
  const firstId = onboarding.getMockProfileUser().id
  onboarding.saveMockPersonalProfile({ fullName: 'First Person', phone: '0901234567' })
  onboarding.startMockTutorApplication(); onboarding.saveMockTutorDraft({ headline: 'First draft' })
  onboarding.registerMockAccount('second@example.com'); onboarding.verifyMockEmail()
  expect(onboarding.getMockProfileUser().id).not.toBe(firstId)
  expect(onboarding.getMockOnboarding().personalProfile.fullName).toBe('Learner preview')
  expect(onboarding.getMockOnboarding().tutorDraft.headline).toBe('')
  expect(onboarding.getMockOnboarding().tutorApplication).toBe('NONE')
})

test('authenticated tutor sandbox persists independently and leaves auth storage untouched', async () => {
  onboarding.registerMockAccount('anonymous@example.com'); onboarding.verifyMockEmail()
  const anonymous = storage.get(onboarding.MOCK_ONBOARDING_KEY)
  const auth = new Map([['access_token', 'original-token'], ['refresh_token', 'original-refresh']])
  vi.stubGlobal('localStorage', { getItem: key => auth.get(key) ?? null, setItem: () => { throw new Error('Auth write forbidden') }, removeItem: () => { throw new Error('Auth removal forbidden') } })
  expect(onboarding.startAuthenticatedTutorDemo()).toBe(true)
  expect(onboarding.saveMockTutorDraft({ headline: 'Saved signed-in demo' })).toBe(true)
  expect(storage.get(onboarding.MOCK_ONBOARDING_KEY)).toBe(anonymous)
  vi.resetModules()
  const refreshed = await import('@/entities/onboarding')
  expect(refreshed.getMockOnboarding()).toMatchObject({ role: 'learner', tutorApplication: 'DRAFT', tutorDraft: { headline: 'Saved signed-in demo' } })
  expect(refreshed.startAuthenticatedTutorDemo()).toBe(false)
  expect(refreshed.submitMockTutorApplication()).toBe(true)
  expect(auth.get('access_token')).toBe('original-token')
  expect(auth.get('refresh_token')).toBe('original-refresh')
})
