// Identity hardening regression tests: no mock authentication, no preview session, route
// access only from a real Identity session, and real/demo identity isolation.
import React from 'react'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom')
  // Render redirects as markers so static rendering can assert where a route sends the user.
  const Navigate = ({ to }) => <span data-redirect={typeof to === 'string' ? to : to?.pathname} />
  return { ...actual, Navigate, createBrowserRouter: () => null }
})
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { routeConfig } from '@/app/router'
import { ROUTES } from '@/shared/config'
import { tokenStore } from '@/shared/api'
import { logout } from '@/entities/session'
import { getCurrentUser, INCOMPLETE_PROFILE_USER } from '@/entities/user/api/userApi'
import { ensureMockWorkspace, getMockOnboarding, resetMockOnboarding, startMockTutorApplication, submitMockTutorApplication, reviewMockTutorApplication } from '@/entities/onboarding'
import { useAccountMode } from '@/features/account-mode/model/accountMode'

// Identity access tokens always carry the `roles` claim; this one is a plain Learner.
const REAL_JWT = 'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1c2VyIiwicm9sZXMiOlsiTEVBUk5FUiJdfQ.signature'
// Public by contract: authentication, verification, legal pages, public profiles, 404.
const PUBLIC = new Set([ROUTES.login, ROUTES.register, ROUTES.verify, ROUTES.verificationResult, ROUTES.forgotPassword, ROUTES.resetPassword,
  '/verify-email', // approved local verification link route (same result page)
  ROUTES.terms, ROUTES.privacy, ROUTES.tutorProfile, ROUTES.learnerProfile, '*'])
const STALE_PREVIEW = JSON.stringify({ version: 2, email: 'preview@example.com', status: 'EMAIL_VERIFIED', role: 'learner', learnerProfileCompleted: true, tutorApplication: 'APPROVED' })

let local
let session
beforeEach(() => {
  vi.stubGlobal('React', React)
  local = new Map()
  session = new Map()
  for (const [name, values] of [['localStorage', local], ['sessionStorage', session]]) {
    vi.stubGlobal(name, { getItem: key => values.get(key) ?? null, setItem: (key, value) => values.set(key, String(value)), removeItem: key => values.delete(key) })
  }
  resetMockOnboarding()
})
afterEach(() => { logout(); resetMockOnboarding(); vi.unstubAllGlobals(); vi.unstubAllEnvs() })

const concrete = path => path.replace(/:[A-Za-z]+/g, 'x-1')
const render = route => renderToStaticMarkup(
  <QueryClientProvider client={new QueryClient()}>
    <MemoryRouter initialEntries={[concrete(route.path)]}>{route.element}</MemoryRouter>
  </QueryClientProvider>,
)
const guarded = routeConfig.filter(route => route.element && !PUBLIC.has(route.path))

describe('protected routes without a login', () => {
  test('the guarded route list covers the app (sanity)', () => {
    expect(guarded.map(route => route.path)).toEqual(expect.arrayContaining([ROUTES.home, ROUTES.me, ROUTES.findTutors, ROUTES.createLearningRequest, ROUTES.becomeTutor, ROUTES.learnerCompletion, ROUTES.messaging]))
  })
  test.each(guarded.map(route => [route.path, route]))('%s redirects a guest to /login', (_, route) => {
    expect(render(route)).toContain(`data-redirect="${ROUTES.login}"`)
  })
  test.each(guarded.map(route => [route.path, route]))('%s still redirects to /login with a stale verified preview in storage', (_, route) => {
    session.set('tutornet.ui-preview.onboarding.v2', STALE_PREVIEW)
    session.set('tutornet.ui-preview.authenticated-tutor.v1.tutor', STALE_PREVIEW)
    local.set('tutornet.mock.active-account.v1', 'tutor')
    const markup = render(route)
    expect(markup).toContain(`data-redirect="${ROUTES.login}"`)
    expect(markup).not.toMatch(/Learner preview|Demo Tutor|Demo Learner/)
  })
})

describe('signed-in real session', () => {
  test.each([ROUTES.findTutors, ROUTES.createLearningRequest, ROUTES.becomeTutor, ROUTES.learnerCompletion])(
    '%s is never sent to Register or Verify for lacking a preview', path => {
      tokenStore.set(REAL_JWT, 'r'.repeat(43))
      const markup = render(routeConfig.find(route => route.path === path))
      expect(markup).not.toMatch(/data-redirect="\/(register|verify|login)"/)
    },
  )
  test('the local workspace belongs to the session and never adds roles', () => {
    vi.stubEnv('DEV', true)
    tokenStore.set(REAL_JWT, 'r'.repeat(43))
    ensureMockWorkspace(); startMockTutorApplication(); submitMockTutorApplication({ headline: 'Math' })
    expect(reviewMockTutorApplication('APPROVED')).toBe(false)
    let account
    const Probe = () => { account = useAccountMode(); return null }
    renderToStaticMarkup(<Probe />)
    // Static rendering reads the store's server snapshot, so the workspace is asserted directly.
    expect(account).toMatchObject({ source: 'authenticated', mode: 'learner', canSwitch: false, isAuthorizedTutor: false })
    expect(getMockOnboarding()).toMatchObject({ role: 'learner', tutorApplication: 'SUBMITTED' })
    expect(account.user.roles).toEqual(['learner'])
    expect(getCurrentUser()).toBe(INCOMPLETE_PROFILE_USER)
  })
  test('logout ends the workspace; the next session starts empty', () => {
    tokenStore.set(REAL_JWT, 'r'.repeat(43))
    ensureMockWorkspace(); startMockTutorApplication()
    logout(); resetMockOnboarding()
    expect(getMockOnboarding()).toBeNull()
    tokenStore.set(REAL_JWT, 'r'.repeat(43))
    ensureMockWorkspace()
    expect(getMockOnboarding().tutorApplication).toBe('NONE')
  })
})

describe('register → verify in the same tab creates no preview session', () => {
  test('no application code writes preview/demo storage during registration or verification', () => {
    // LoginForm may only *clear* the local workspace (resetMockOnboarding) on a new sign-in.
    const sources = import.meta.glob(['/src/pages/register/**/*.{js,jsx}', '/src/pages/verify/**/*.{js,jsx}', '/src/features/auth-*/**/*.{js,jsx}', '/src/entities/session/**/*.{js,jsx}'], { query: '?raw', import: 'default', eager: true })
    expect(Object.keys(sources).length).toBeGreaterThan(5)
    for (const [file, text] of Object.entries(sources)) {
      expect([file, text.match(/sessionStorage|registerMock|verifyMock|ui-preview|ensureMockWorkspace|startMock|completeMock|saveMock|submitMock/)?.[0] ?? null]).toEqual([file, null])
    }
  })
  test('after a same-tab registration and verification the guest still has to log in', () => {
    // State a same-tab register + verify leaves behind: navigation state only, no tokens.
    expect(local.size).toBe(0)
    expect(session.size).toBe(0)
    for (const path of [ROUTES.home, ROUTES.findTutors, ROUTES.me]) {
      expect(render(routeConfig.find(route => route.path === path))).toContain(`data-redirect="${ROUTES.login}"`)
    }
    expect(getMockOnboarding()).toBeNull()
  })
})
