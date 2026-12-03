import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import * as onboarding from '@/entities/onboarding'
import { BecomeTutorPage } from '@/pages/become-tutor'

// FIX-12: tutor registration has no Backend yet (BE-012). The simulated application (draft,
// submit, review) is gone; only the cleanup of state left by earlier builds remains.
const LEGACY_KEYS = [
  'tutornet.ui-preview.authenticated-tutor.v1',
  'tutornet.ui-preview.authenticated-tutor.v1.learner',
  'tutornet.ui-preview.authenticated-tutor.v1.tutor',
  'tutornet.ui-preview.onboarding.v2',
  'tutornet.ui-preview.onboarding.v1',
]

let storage
beforeEach(() => {
  vi.stubGlobal('React', React)
  storage = new Map()
  vi.stubGlobal('sessionStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) })
})
afterEach(() => vi.unstubAllGlobals())

test('the simulated tutor application API is gone', () => {
  for (const name of ['TUTOR_APPLICATION', 'useMockOnboarding', 'getMockOnboarding', 'ensureMockWorkspace', 'startMockTutorApplication',
    'submitMockTutorApplication', 'saveMockTutorDraft', 'reviewMockTutorApplication', 'reopenMockTutorApplication', 'resetMockOnboarding',
    'registerMockAccount', 'verifyMockEmail', 'completeMockLearnerProfile', 'saveMockPersonalProfile']) {
    expect(onboarding[name]).toBeUndefined()
  }
})
test('a stale simulated application from an earlier build is removed', () => {
  const stale = JSON.stringify({ version: 3, email: '', status: 'EMAIL_VERIFIED', role: 'learner', tutorApplication: 'SUBMITTED' })
  for (const key of LEGACY_KEYS) storage.set(key, stale)
  storage.set('unrelated', 'kept')
  onboarding.clearLegacyOnboardingState()
  expect([...storage.keys()]).toEqual(['unrelated'])
})
test('the app runs the cleanup at start-up (Wave 0: nothing imported it before)', () => {
  const sources = import.meta.glob('/src/main.jsx', { query: '?raw', import: 'default', eager: true })
  const main = Object.values(sources)[0]
  expect(main).toContain("import { clearLegacyOnboardingState } from '@/entities/onboarding'")
  expect(main).toMatch(/^clearLegacyOnboardingState\(\)$/m)
})
test('cleanup tolerates unavailable storage', () => {
  vi.stubGlobal('sessionStorage', { removeItem() { throw new Error('Disabled') } })
  expect(() => onboarding.clearLegacyOnboardingState()).not.toThrow()
})
test('Become a Tutor: the real application (BE-012) replaces Coming soon; nothing stored locally', () => {
  const markup = renderToStaticMarkup(<MemoryRouter><BecomeTutorPage /></MemoryRouter>)
  expect(markup).not.toContain('Coming soon')
  expect(markup).toContain('id="tutor-application-title"')
  expect(markup).not.toMatch(/Demo Mode|Simulate/i)
  expect(storage.size).toBe(0)
})
