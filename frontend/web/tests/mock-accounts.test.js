import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { getMockAccount, getMockAccounts, getActiveMockAccountId } from '@/features/auth-login/model/mockAccounts'
import { mockLogin } from '@/features/auth-login/model/mockLogin'
import { getCurrentUser } from '@/entities/user'
import { getMockOnboarding, resetMockOnboarding, startMockTutorApplication, submitMockTutorApplication, reviewMockTutorApplication, reopenMockTutorApplication } from '@/entities/onboarding'
import { logout } from '@/entities/session'
import { resolveAccountMode } from '@/features/account-mode/model/accountMode'

let local
let session

beforeEach(() => {
  local = new Map()
  session = new Map()
  vi.stubGlobal('localStorage', { getItem: key => local.get(key) ?? null, setItem: (key, value) => local.set(key, value), removeItem: key => local.delete(key) })
  vi.stubGlobal('sessionStorage', { getItem: key => session.get(key) ?? null, setItem: (key, value) => session.set(key, value), removeItem: key => session.delete(key) })
  resetMockOnboarding()
  vi.useFakeTimers()
})

afterEach(() => {
  logout()
  resetMockOnboarding()
  vi.useRealTimers()
  vi.unstubAllGlobals()
})

async function login(identifier) {
  const result = mockLogin({ identifier, password: 'Demo@123456' })
  await vi.advanceTimersByTimeAsync(400)
  return result
}

test('exposes two deterministic isolated demo accounts', () => {
  expect(getMockAccounts().map(account => account.identifier)).toEqual([
    'learner@tutornet.demo',
    'tutor@tutornet.demo',
  ])
  expect(getMockAccount('learner').id).not.toBe(getMockAccount('tutor').id)
})

test('learner and tutor credentials select separate identities and onboarding states', async () => {
  await login('learner@tutornet.demo')
  expect(getActiveMockAccountId()).toBe('learner')
  expect(getCurrentUser()).toMatchObject({ id: 'demo-learner-001', name: 'Demo Learner', roles: ['learner'] })
  expect(getMockOnboarding()).toMatchObject({ email: 'learner@tutornet.demo', tutorApplication: 'NONE' })

  logout()
  await login('tutor@tutornet.demo')
  expect(getActiveMockAccountId()).toBe('tutor')
  expect(getCurrentUser()).toMatchObject({ id: 'demo-tutor-001', name: 'Demo Tutor', roles: ['learner', 'tutor'] })
  expect(getMockOnboarding()).toMatchObject({ email: 'tutor@tutornet.demo', tutorApplication: 'APPROVED' })
})

test('rejects invalid demo credentials', async () => {
  const result = mockLogin({ identifier: 'learner@tutornet.demo', password: 'wrong' })
  const assertion = expect(result).rejects.toThrow('Invalid mock credentials')
  await vi.advanceTimersByTimeAsync(400)
  await assertion
})

test('learner application stays pending until explicitly reviewed and survives logout/login', async () => {
  await login('learner@tutornet.demo')
  expect(startMockTutorApplication()).toBe(true)
  expect(submitMockTutorApplication({ fullName: 'Demo Learner', location: 'Da Nang', headline: 'Math tutor' })).toBe(true)
  expect(getMockOnboarding()).toMatchObject({ tutorApplication: 'SUBMITTED' })
  expect(getCurrentUser().roles).toEqual(['learner'])
  expect(resolveAccountMode({ user: getCurrentUser(), source: 'authenticated-account', application: 'SUBMITTED', preferredMode: 'tutor' })).toMatchObject({ canSwitch: false, mode: 'learner', isAuthorizedTutor: false })
  expect(reviewMockTutorApplication('APPROVED')).toBe(true)
  expect(getCurrentUser().roles).toEqual(['learner', 'tutor'])
  expect(getMockOnboarding()).toMatchObject({ tutorApplication: 'APPROVED' })
  expect(resolveAccountMode({ user: { id: 'demo-learner-001', roles: ['learner', 'tutor'] }, source: 'authenticated', application: 'APPROVED', preferredMode: 'tutor' })).toMatchObject({ canSwitch: true, mode: 'tutor' })

  logout()
  await login('learner@tutornet.demo')
  expect(getMockOnboarding()).toMatchObject({ tutorApplication: 'APPROVED' })
})


test('rejected learner can revise and resubmit without gaining Tutor or losing draft data', async () => {
  await login('learner@tutornet.demo')
  startMockTutorApplication()
  submitMockTutorApplication({ headline: 'Saved headline', subjects: ['math'], education: 'Saved education' })
  expect(reviewMockTutorApplication('REJECTED')).toBe(true)
  expect(getCurrentUser().roles).toEqual(['learner'])
  expect(resolveAccountMode({ user: getCurrentUser(), source: 'authenticated-account', application: 'REJECTED', preferredMode: 'tutor' })).toMatchObject({ mode: 'learner', canSwitch: false })
  expect(reopenMockTutorApplication()).toBe(true)
  expect(getMockOnboarding().tutorDraft).toMatchObject({ headline: 'Saved headline', subjects: ['math'], education: 'Saved education' })
  submitMockTutorApplication()
  expect(getMockOnboarding().tutorApplication).toBe('SUBMITTED')
  expect(getCurrentUser().roles).toEqual(['learner'])
})
