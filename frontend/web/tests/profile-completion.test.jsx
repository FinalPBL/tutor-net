import { QueryClientProvider } from '@tanstack/react-query'
// Profile completion UI: one source of truth (learner.missingFields / visibility, verified live
// on 2026-11-25), shown the same way on every screen; onboardingStatus is never presented as
// profile completion; no percentage.
import React from 'react'
import { Buffer } from 'node:buffer'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { tokenStore } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import { getLearnerCompletion, profileKeys, LearnerCompletionDetails } from '@/entities/profile'
import { MyProfilePage } from '@/pages/my-profile/ui/MyProfilePage'
import { LearnerActionPage } from '@/pages/onboarding/ui/LearnerActionPage'
import { LearnerDashboardActions } from '@/features/learner-dashboard/ui/LearnerDashboardActions'
import { ProfileSidebar } from '@/widgets/profile-sidebar/ui/ProfileSidebar'

const USER = '55555555-5555-4555-8555-555555555555'
const b64 = value => Buffer.from(JSON.stringify(value)).toString('base64url')
const token = `${b64({ alg: 'RS256' })}.${b64({ sub: USER, roles: ['LEARNER'] })}.s`
const base = { profileId: 'p', userId: USER, fullName: null, onboardingStatus: 'PENDING', bio: null, avatarUrl: null, location: null, educations: [], learner: null, tutor: null, createdAt: 'x', updatedAt: 'x' }

// The four states observed live, plus the edge cases the UI must not misread.
const STATES = {
  provisioned: base,
  nameOnly: { ...base, fullName: 'Name Only', onboardingStatus: 'COMPLETED' },
  gradeOnly: { ...base, learner: { currentGrade: 'Grade 9', visibility: 'HIDDEN', missingFields: ['fullName'] } },
  complete: { ...base, fullName: 'Done Learner', onboardingStatus: 'COMPLETED', learner: { currentGrade: 'Grade 9', visibility: 'PUBLIC', missingFields: [] } },
  gradeCleared: { ...base, fullName: 'Cleared Learner', onboardingStatus: 'COMPLETED', learner: { currentGrade: null, visibility: 'HIDDEN', missingFields: ['currentGrade'] } },
  completeHidden: { ...base, fullName: 'Hidden Learner', onboardingStatus: 'COMPLETED', learner: { currentGrade: 'Grade 9', visibility: 'HIDDEN', missingFields: [] } },
  unknownField: { ...base, fullName: 'Future Learner', onboardingStatus: 'COMPLETED', learner: { currentGrade: 'Grade 9', visibility: 'HIDDEN', missingFields: ['schoolName'] } },
}

beforeEach(() => {
  vi.stubGlobal('React', React)
  const store = new Map()
  vi.stubGlobal('localStorage', { getItem: k => store.get(k) ?? null, setItem: (k, v) => store.set(k, String(v)), removeItem: k => store.delete(k) })
  vi.stubGlobal('sessionStorage', { getItem: () => null, setItem() {}, removeItem() {} })
  tokenStore.set(token, 'r')
  queryClient.clear()
})
afterEach(() => { tokenStore.clear(); queryClient.clear(); vi.unstubAllGlobals() })
const render = (element, profileAction) => renderToStaticMarkup(<QueryClientProvider client={queryClient}><MemoryRouter initialEntries={[{ pathname: "/me", state: { profileAction } }]}>{element}</MemoryRouter></QueryClientProvider>)
const withProfile = profile => queryClient.setQueryData(profileKeys.me(USER), profile)

describe('completion model', () => {
  test.each([
    ['provisioned (learner null, no name)', 'provisioned', { complete: false, done: 0, total: 2, source: 'derived', visibility: 'HIDDEN', missing: ['fullName', 'currentGrade'] }],
    ['name only: onboardingStatus COMPLETED, learner null', 'nameOnly', { complete: false, done: 1, total: 2, source: 'derived', missing: ['currentGrade'], status: 'Incomplete — add: Current grade' }],
    ['grade only', 'gradeOnly', { complete: false, done: 1, source: 'backend', missing: ['fullName'], status: 'Incomplete — add: Full name' }],
    ['complete and PUBLIC', 'complete', { complete: true, done: 2, total: 2, visibility: 'PUBLIC', status: 'Complete — visible to tutors' }],
    ['grade cleared later', 'gradeCleared', { complete: false, done: 1, missing: ['currentGrade'] }],
    ['complete but HIDDEN (e.g. no Learner role)', 'completeHidden', { complete: true, status: 'Complete — not visible to tutors yet' }],
    ['a required field the UI does not know yet', 'unknownField', { complete: false, done: 2, total: 3, summary: '2 of 3 required details', status: 'Incomplete — add: schoolName' }],
  ])('%s', (_, key, expected) => {
    expect(getLearnerCompletion(STATES[key])).toMatchObject(expected)
  })
  test('onboardingStatus alone never makes the learner profile complete', () => {
    expect(getLearnerCompletion(STATES.nameOnly).complete).toBe(false)
    expect(getLearnerCompletion({ ...STATES.provisioned, onboardingStatus: 'COMPLETED' }).complete).toBe(false)
  })
  test('the summary is a count, never a percentage', () => {
    for (const profile of Object.values(STATES)) expect(getLearnerCompletion(profile).summary).toMatch(/^\d+ of \d+ required details$/)
  })
  test('details list every required field as added or missing', () => {
    const markup = renderToStaticMarkup(<LearnerCompletionDetails completion={getLearnerCompletion(STATES.nameOnly)} />)
    expect(markup).toContain('Full name — added')
    expect(markup).toContain('Current grade — missing')
    expect(markup).toContain('data-field="currentGrade" data-done="false"')
  })
})

describe('every screen shows the same state', () => {
  test.each(Object.keys(STATES))('%s: My Profile, sidebar and dashboard agree; no onboarding badge or percentage', key => {
    withProfile(STATES[key])
    const completion = getLearnerCompletion(STATES[key])
    const screens = { me: render(<MyProfilePage />), sidebar: render(<ProfileSidebar user={{ id: 'u', name: 'U', initials: 'U' }} />), dashboard: render(<LearnerDashboardActions />) }
    for (const [name, markup] of Object.entries(screens)) {
      expect([name, markup.includes(completion.status)]).toEqual([name, name !== 'sidebar' || !completion.complete])
      expect([name, markup.includes(completion.summary)]).toEqual([name, name !== 'sidebar' || !completion.complete])
      expect([name, /Profile completed|Profile pending|% complete/.test(markup)]).toEqual([name, false])
      if (!completion.complete) expect([name, markup.includes('Complete — ')]).toEqual([name, false])
    }
    expect(screens.me.includes('Edit Learner Profile')).toBe(completion.complete)
  })
  test('learner actions: only a missing name sends the user to My Profile', () => {
    withProfile(STATES.nameOnly)
    expect(render(<LearnerActionPage action="find-tutors" />)).toContain('href="/learn/complete-profile?next=find-tutors"')
    withProfile(STATES.gradeOnly)
    const markup = render(<LearnerActionPage action="find-tutors" />)
    expect(markup).toContain('href="/me"')
    expect(markup).toContain('Add your full name')
    withProfile(STATES.complete)
    expect(render(<LearnerActionPage action="find-tutors" />)).toContain('Find Tutors')
  })
})

test('Learner Workspace actions open the existing editor and account settings', () => {
  withProfile(STATES.complete)
  expect(render(<MyProfilePage />, 'edit')).toContain('id="profile-name"')
  expect(render(<MyProfilePage />, 'settings')).toContain('Sign-in methods')
})

test('Learner visibility stays in the shared header and follows the Profile response', () => {
  for (const [profile, label] of [[STATES.complete, 'Visible'], [STATES.completeHidden, 'Hidden']]) {
    withProfile(profile)
    const markup = render(<MyProfilePage />)
    expect(markup).toContain(`>${label}</span>`)
    expect(markup.indexOf('Public profile:')).toBeLessThan(markup.indexOf('</section>'))
    expect(markup).not.toContain('aria-label="Profile side panel"')
    expect(markup).toContain('aria-label="Account options"')
  }
})
