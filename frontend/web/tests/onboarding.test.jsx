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
test('Become a Tutor says honestly that registration is not available and offers no submit', () => {
  const markup = renderToStaticMarkup(<MemoryRouter><BecomeTutorPage /></MemoryRouter>)
  // FIX-16 copy: Coming soon, and the page states that nothing is sent (BE-012).
  expect(markup).toContain('Coming soon')
  expect(markup).toContain('Applications open soon. Nothing is sent from this page and your account stays as it is.')
  expect(markup).toMatch(/<button[^>]*disabled=""[^>]*>Apply to Become a Tutor<\/button>/)
  // No application form in the page itself (the navbar search is outside <main>).
  expect(markup.slice(markup.indexOf('<main'), markup.indexOf('</main>'))).not.toMatch(/<form|<input|<textarea|<select/)
  expect(markup).not.toMatch(/Application submitted|Under review|Awaiting review|Demo Mode|Simulate|Save draft|Submit Application/i)
  expect(storage.size).toBe(0)
})
