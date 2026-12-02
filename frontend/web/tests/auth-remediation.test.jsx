// Phase 5 — Frontend authentication remediation regression tests.
// Covers C-01, H-01, H-03, M-01..M-04, N-01..N-03 and L-02 at unit / static-render level.
import React from 'react'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom')
  return { ...actual, createBrowserRouter: () => null }
})
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { api, tokenStore, shouldRefreshAfterUnauthorized, isAuthEndpoint, REFRESH_PATH, REFRESH_LOCK_NAME, SESSION_ENDED_LOGIN_URL } from '@/shared/api/client'
import { LoginPage } from '@/pages/login/ui/LoginPage'
import {
  getVerificationErrorStatus, getRetryAfterSeconds, getResendErrorMessage, getLoginErrorMessage, getRegisterErrorMessage,
} from '@/shared/api/authErrors'
import { ROUTES } from '@/shared/config'
import { checkNewPassword, PASSWORD_ERRORS } from '@/features/auth-register/model/passwordPolicy'
import { logout, login, register, requestVerification, verifyEmail } from '@/entities/session'
import { getCurrentUser, INCOMPLETE_PROFILE_USER } from '@/entities/user/api/userApi'
import { resolveAccountMode } from '@/features/account-mode/model/accountMode'
import { createClientTelemetry } from '@/shared/observability/clientTelemetry'
import { routeConfig } from '@/app/router'
import { VerifyPage } from '@/pages/verify'
import { CheckEmail } from '@/features/auth-verify'

const TOKEN = 'A'.repeat(43)
let storage

function stubBrowserStorage(entries = []) {
  storage = new Map(entries)
  const local = { getItem: k => storage.get(k) ?? null, setItem: (k, v) => storage.set(k, String(v)), removeItem: k => storage.delete(k) }
  vi.stubGlobal('localStorage', local)
  vi.stubGlobal('sessionStorage', { getItem: () => null, setItem: () => {}, removeItem: () => {} })
  vi.stubGlobal('window', { location: { href: '/before' } })
}

const deferred = () => { let resolve, reject; const promise = new Promise((a, b) => { resolve = a; reject = b }); return { promise, resolve, reject } }
const http = (config, status, data = {}, headers = {}) => ({ config, response: { status, data, headers } })

let originalAdapter
let axiosPost
beforeEach(async () => {
  vi.stubGlobal('React', React)
  originalAdapter = api.defaults.adapter
  axiosPost = vi.spyOn((await import('axios')).default, 'post')
})
afterEach(() => {
  api.defaults.adapter = originalAdapter
  axiosPost.mockRestore()
  vi.unstubAllGlobals()
  vi.unstubAllEnvs()
})

const render = (element, entry) => renderToStaticMarkup(
  <QueryClientProvider client={new QueryClient()}>
    <MemoryRouter initialEntries={[entry]}>{element}</MemoryRouter>
  </QueryClientProvider>,
)

// Application source, read as text: mock authentication must not exist at all.
const SOURCES = import.meta.glob('/src/**/*.{js,jsx}', { query: '?raw', import: 'default', eager: true })

describe('mock authentication is removed from the application', () => {
  test('no mock login, demo account, mock verification or auth mock flag module remains', () => {
    const files = Object.keys(SOURCES)
    expect(files.length).toBeGreaterThan(50)
    expect(files.filter(f => /mockLogin|mockAccounts|mockVerification|useMockVerification|mockRegister|authMocks/.test(f))).toEqual([])
  })
  test.each(['Demo@123456', 'tutornet.demo', 'VITE_ENABLE_AUTH_MOCKS', 'isAuthMockEnabled', 'mock-access-token', 'Simulate resend failure', 'Open simulated verification link', 'Simulate Approved', 'registerMockAccount', 'verifyMockEmail'])(
    'no source file contains %s', needle => {
      expect(Object.entries(SOURCES).filter(([, text]) => text.includes(needle)).map(([file]) => file)).toEqual([])
    },
  )
  test('the production-like env with the removed flag set shows no demo controls', () => {
    vi.stubEnv('DEV', false)
    vi.stubEnv('PROD', true)
    vi.stubEnv('VITE_ENABLE_AUTH_MOCKS', 'true')
    const markup = render(<CheckEmail initialEmail="student@example.com" />, '/verify')
    expect(markup).not.toMatch(/Developer Demo Panel|Simulate|scenario=/)
  })
})

describe('verification routes (C-01)', () => {
  test('verification routes are not wrapped in the onboarding preview guard', () => {
    for (const path of [ROUTES.verify, ROUTES.verificationResult]) {
      const route = routeConfig.find(r => r.path === path)
      expect(route.element.type).toBe(VerifyPage)
    }
  })
  test('protected routes keep their guards', () => {
    for (const path of [ROUTES.myRequests, ROUTES.messaging, ROUTES.notifications, ROUTES.upgrade, ROUTES.me]) {
      expect(routeConfig.find(r => r.path === path).element.type.name).toBe('Protected')
    }
  })
  test('a verification link opened in a fresh context (no preview state, no router state) starts verifying', () => {
    stubBrowserStorage()
    const markup = render(<VerifyPage result />, { pathname: '/verify/result', hash: `#token=${TOKEN}` })
    expect(markup).toContain('Verifying your email')
    expect(markup).not.toContain('Create your TutorNET account')
  })
  test.each([
    ['missing token', { pathname: '/verify/result' }],
    ['empty token', { pathname: '/verify/result', hash: '#token=' }],
    ['malformed token', { pathname: '/verify/result', hash: '#token=abc' }],
    ['over-long token', { pathname: '/verify/result', hash: `#token=${TOKEN}B` }],
    ['removed mock scenario link', { pathname: '/verify/result', search: '?scenario=success' }],
  ])('%s shows the generic invalid state without a request', (_, entry) => {
    stubBrowserStorage()
    const adapter = vi.fn()
    api.defaults.adapter = adapter
    const markup = render(<VerifyPage result />, entry)
    expect(markup).toContain('Invalid Verification Link')
    expect(markup).toContain('Request a new verification email')
    expect(markup).not.toMatch(/simulated|Email verified successfully/)
    expect(adapter).not.toHaveBeenCalled()
  })
})

describe('verification error contract (H-03)', () => {
  test.each([
    [http({}, 400, { code: 'INVALID_TOKEN', detail: 'The authentication request could not be completed.' }), 'invalid'],
    [http({}, 400, { code: 'INVALID_TOKEN', detail: 'token expired' }), 'invalid'],
    [http({}, 400, { code: 'VALIDATION_ERROR' }), 'invalid'],
    [http({}, 429, { code: 'AUTH_RATE_LIMITED' }, { 'retry-after': '30' }), 'failed'],
    [http({}, 503, { code: 'MAIL_UNAVAILABLE' }), 'failed'],
    [http({}, 500, {}), 'failed'],
    [{ message: 'Network Error' }, 'failed'],
  ])('maps %o to %s and never infers "expired" from detail', (error, expected) => {
    expect(getVerificationErrorStatus(error)).toBe(expected)
  })
  test('verifyEmail posts the token to the confirm endpoint', async () => {
    stubBrowserStorage()
    const adapter = vi.fn(async config => ({ config, status: 204, data: '', headers: {} }))
    api.defaults.adapter = adapter
    await verifyEmail(TOKEN)
    expect(adapter.mock.calls[0][0].url).toBe('/api/v1/auth/verification/confirm')
    expect(JSON.parse(adapter.mock.calls[0][0].data)).toEqual({ token: TOKEN })
  })
})

describe('resend verification (M-01, 429)', () => {
  test('without registration state the screen asks for an email and shows no mock controls', () => {
    stubBrowserStorage()
    const markup = render(<VerifyPage />, { pathname: '/verify' })
    expect(markup).toMatch(/<input[^>]*type="email"/)
    expect(markup).toContain('Enter your email address to receive a new verification link.')
    expect(markup).not.toMatch(/Developer Demo Panel|Simulate|scenario=/)
  })
  test('with registration email the address is shown and no input is needed', () => {
    stubBrowserStorage()
    const markup = render(<VerifyPage />, { pathname: '/verify', state: { email: 'student@example.com' } })
    expect(markup).toContain('student@example.com')
    expect(markup).not.toMatch(/<input[^>]*type="email"/)
  })
  test('requestVerification calls the real endpoint with the trimmed email', async () => {
    stubBrowserStorage()
    const adapter = vi.fn(async config => ({ config, status: 202, data: '', headers: {} }))
    api.defaults.adapter = adapter
    await requestVerification('  student@example.com ')
    expect(adapter.mock.calls[0][0].url).toBe('/api/v1/auth/verification/request')
    expect(JSON.parse(adapter.mock.calls[0][0].data)).toEqual({ email: 'student@example.com' })
  })
  test.each([
    [{ 'retry-after': '37' }, 37],
    [{ 'Retry-After': '5' }, 5],
    [{ get: name => (name === 'retry-after' ? '12' : undefined) }, 12],
    [{ 'retry-after': '999999' }, 3600],
    [{ 'retry-after': '-4' }, null],
    [{ 'retry-after': 'soon' }, null],
    [{}, null],
  ])('Retry-After %o -> %s seconds', (headers, expected) => {
    expect(getRetryAfterSeconds({ response: { status: 429, headers } })).toBe(expected)
  })
  test('Retry-After as an HTTP date', () => {
    const now = Date.parse('2026-11-24T10:00:00Z')
    expect(getRetryAfterSeconds({ response: { headers: { 'retry-after': 'Tue, 24 Nov 2026 10:00:45 GMT' } } }, now)).toBe(45)
  })
  test('429 copy uses Retry-After and other failures stay generic (no account enumeration)', () => {
    expect(getResendErrorMessage(http({}, 429, { code: 'AUTH_RATE_LIMITED' }, { 'retry-after': '42' }))).toContain('42 seconds')
    expect(getResendErrorMessage(http({}, 500))).toBe("We couldn't resend your verification email. Please try again.")
    expect(getResendErrorMessage(http({}, 404))).not.toMatch(/not found|no account|does not exist/i)
  })
})

describe('error contract for login and registration (N-03)', () => {
  test('login 401 is generic and does not reveal verification state', () => {
    const message = getLoginErrorMessage(http({}, 401, { code: 'AUTHENTICATION_FAILED', detail: 'The authentication request could not be completed.' }))
    expect(message).toBe('Incorrect email/username or password, or your email is not verified yet.')
    expect(message).not.toContain('could not be completed')
  })
  test('login 429 and network failures', () => {
    expect(getLoginErrorMessage(http({}, 429, { code: 'AUTH_RATE_LIMITED' }, { 'retry-after': '9' }))).toContain('9 seconds')
    expect(getLoginErrorMessage({ message: 'Network Error' })).toContain('Unable to reach TutorNET')
  })
  test('registration maps structured codes', () => {
    expect(getRegisterErrorMessage(http({}, 409, { code: 'EMAIL_EXISTS' }))).not.toMatch(/already (exists|registered)/i)
    expect(getRegisterErrorMessage(http({}, 400, { code: 'INVALID_INPUT' }))).toBe('Email or password does not meet the requirements.')
    expect(getRegisterErrorMessage(http({}, 503, { code: 'MAIL_UNAVAILABLE' }))).toContain('verification email')
    expect(getRegisterErrorMessage(http({}, 500))).not.toMatch(/preview/i)
  })
})

describe('password policy mirrors Identity PasswordPolicy (M-03)', () => {
  const ok = value => expect(checkNewPassword(value)).toBeNull()
  const fails = (value, code) => expect(checkNewPassword(value)).toBe(code)
  test('14 / 15 / 16 code points', () => {
    fails('a'.repeat(14), PASSWORD_ERRORS.TOO_SHORT)
    ok('a'.repeat(15))
    ok('a'.repeat(16))
  })
  test('surrogate pairs count as one code point', () => {
    fails('😀'.repeat(14), PASSWORD_ERRORS.TOO_SHORT) // .length === 28, still 14 code points
    ok('😀'.repeat(15))
  })
  test('UTF-8 byte boundary at 72', () => {
    ok('a'.repeat(72))
    fails('a'.repeat(73), PASSWORD_ERRORS.TOO_LONG)
    ok('a'.repeat(70) + 'é') // 72 bytes
    fails('a'.repeat(71) + 'é', PASSWORD_ERRORS.TOO_LONG) // 73 bytes
    ok('😀'.repeat(18)) // 72 bytes
    fails('😀'.repeat(19), PASSWORD_ERRORS.TOO_LONG) // 76 bytes
  })
  test('counts and measures after NFC normalization', () => {
    // 'e' + U+0301 is 2 code points but NFC-composes to one 'é'.
    fails('é'.repeat(8), PASSWORD_ERRORS.TOO_SHORT) // 16 raw code points, 8 after NFC
    ok('é'.repeat(30)) // 90 raw bytes, 60 bytes after NFC
  })
  test('lone surrogates are malformed', () => {
    fails('\uD83D' + 'a'.repeat(15), PASSWORD_ERRORS.MALFORMED_UNICODE)
    fails('a'.repeat(15) + '\uDE00', PASSWORD_ERRORS.MALFORMED_UNICODE)
    fails('a'.repeat(15) + '\uD83D', PASSWORD_ERRORS.MALFORMED_UNICODE)
  })
  test('ISO control characters (C0, DEL, C1) are rejected', () => {
    for (const control of ['\u0000', '\u0007', '\t', '\n', '\u007F', '\u0085', '\u009F']) {
      fails('a'.repeat(15) + control, PASSWORD_ERRORS.CONTROL_CHARACTER)
    }
  })
  test('whitespace-only passwords are rejected, inner spaces are allowed', () => {
    fails(' '.repeat(20), PASSWORD_ERRORS.WHITESPACE_ONLY)
    fails('　'.repeat(20), PASSWORD_ERRORS.WHITESPACE_ONLY)
    fails(' '.repeat(20), PASSWORD_ERRORS.WHITESPACE_ONLY)
    fails('', PASSWORD_ERRORS.WHITESPACE_ONLY)
    ok('correct horse battery staple')
    ok('  leading and trailing  ')
  })
  test('null is rejected', () => {
    fails(null, PASSWORD_ERRORS.NULL)
  })
  test('register sends the password exactly as typed', async () => {
    stubBrowserStorage()
    const adapter = vi.fn(async config => ({ config, status: 201, data: {}, headers: {} }))
    api.defaults.adapter = adapter
    const password = '  é not trimmed or normalized  '
    await register({ email: ' student@example.com ', password })
    expect(JSON.parse(adapter.mock.calls[0][0].data)).toEqual({ email: 'student@example.com', password })
  })
})

describe('session security (H-01, N-01, N-02)', () => {
  test('uses the canonical Gateway-compatible refresh endpoint', () => {
    expect(REFRESH_PATH).toBe('/api/v1/auth/token/refresh')
  })
  test.each([
    '/api/v1/auth/login', '/api/v1/auth/register', '/api/v1/auth/refresh', '/api/v1/auth/token/refresh',
    '/api/v1/auth/logout', '/api/v1/auth/verification/request', '/api/v1/auth/verification/confirm',
    '/api/v1/auth/password/reset/request', '/api/v1/auth/login?x=1',
  ])('auth endpoint %s never triggers refresh', url => {
    expect(isAuthEndpoint({ url })).toBe(true)
    expect(shouldRefreshAfterUnauthorized({ response: { status: 401 }, config: { url } }, { refresh: 'r' })).toBe(false)
  })
  test.each(['/api/v1/profiles/me', '/api/v1/auth/me'])('protected endpoint %s may refresh', url => {
    expect(shouldRefreshAfterUnauthorized({ response: { status: 401 }, config: { url } }, { refresh: 'r' })).toBe(true)
  })

  test('login with a wrong password (401) does not refresh, retry, redirect or touch the stored session', async () => {
    stubBrowserStorage([['access_token', 'stale-access'], ['refresh_token', 'stale-refresh']])
    const adapter = vi.fn(async config => { throw http(config, 401, { code: 'AUTHENTICATION_FAILED' }) })
    api.defaults.adapter = adapter
    await expect(login({ identifier: 'student@example.com', password: 'wrong-password-123' })).rejects.toMatchObject({ response: { status: 401 } })
    expect(axiosPost).not.toHaveBeenCalled()
    expect(adapter).toHaveBeenCalledOnce()
    expect(adapter.mock.calls[0][0].headers.Authorization).toBeUndefined()
    expect(storage.get('refresh_token')).toBe('stale-refresh')
    expect(window.location.href).toBe('/before')
  })

  test('concurrent 401s share a single refresh and both retry with the new token', async () => {
    stubBrowserStorage([['access_token', 'old-access'], ['refresh_token', 'old-refresh']])
    tokenStore.set('old-access', 'old-refresh')
    const pending = deferred()
    axiosPost.mockReturnValue(pending.promise)
    const adapter = vi.fn(async config => {
      if (config.headers.Authorization === 'Bearer new-access') return { config, status: 200, data: { url: config.url }, headers: {} }
      throw http(config, 401)
    })
    api.defaults.adapter = adapter
    const a = api.get('/api/v1/a')
    const b = api.get('/api/v1/b')
    await vi.waitFor(() => expect(adapter).toHaveBeenCalledTimes(2))
    pending.resolve({ data: { accessToken: 'new-access', refreshToken: 'new-refresh' } })
    await expect(Promise.all([a, b])).resolves.toHaveLength(2)
    expect(axiosPost).toHaveBeenCalledOnce()
    expect(axiosPost.mock.calls[0][0]).toContain('/api/v1/auth/token/refresh')
    expect(storage.get('access_token')).toBe('new-access')
    expect(adapter).toHaveBeenCalledTimes(4)
  })

  test('logout during an in-flight refresh: no session resurrection, no redirect, server revocation reported', async () => {
    stubBrowserStorage([['access_token', 'old-access'], ['refresh_token', 'old-refresh']])
    tokenStore.set('old-access', 'old-refresh')
    const pending = deferred()
    axiosPost.mockReturnValue(pending.promise)
    const adapter = vi.fn(async config => {
      if (config.url === '/api/v1/auth/logout') return { config, status: 204, data: '', headers: {} }
      throw http(config, 401)
    })
    api.defaults.adapter = adapter
    const request = api.get('/api/v1/profiles/me')
    await vi.waitFor(() => expect(axiosPost).toHaveBeenCalledOnce())
    await expect(logout()).resolves.toEqual({ serverRevoked: true })
    expect(storage.has('access_token')).toBe(false)
    pending.resolve({ data: { accessToken: 'resurrected-access', refreshToken: 'resurrected-refresh' } })
    await expect(request).rejects.toMatchObject({ response: { status: 401 } })
    expect(storage.has('access_token')).toBe(false)
    expect(storage.has('refresh_token')).toBe(false)
    expect(window.location.href).toBe('/before')
    const logoutCall = adapter.mock.calls.find(([c]) => c.url === '/api/v1/auth/logout')[0]
    expect(JSON.parse(logoutCall.data)).toEqual({ refreshToken: 'old-refresh' })
    expect(logoutCall.headers.Authorization).toBeUndefined()
  })

  test('a refresh from the previous account cannot overwrite a newer login', async () => {
    stubBrowserStorage([['access_token', 'a-access'], ['refresh_token', 'a-refresh']])
    tokenStore.set('a-access', 'a-refresh')
    const pending = deferred()
    axiosPost.mockReturnValue(pending.promise)
    api.defaults.adapter = vi.fn(async config => { throw http(config, 401) })
    const request = api.get('/api/v1/profiles/me')
    await vi.waitFor(() => expect(axiosPost).toHaveBeenCalledOnce())
    tokenStore.set('b-access', 'b-refresh') // account B signs in
    pending.resolve({ data: { accessToken: 'a-new-access', refreshToken: 'a-new-refresh' } })
    await expect(request).rejects.toBeDefined()
    expect(storage.get('access_token')).toBe('b-access')
    expect(storage.get('refresh_token')).toBe('b-refresh')
  })

  test('a failed refresh from the previous account does not clear a newer login', async () => {
    stubBrowserStorage([['access_token', 'a-access'], ['refresh_token', 'a-refresh']])
    tokenStore.set('a-access', 'a-refresh')
    const pending = deferred()
    axiosPost.mockReturnValue(pending.promise)
    api.defaults.adapter = vi.fn(async config => { throw http(config, 401) })
    const request = api.get('/api/v1/profiles/me')
    await vi.waitFor(() => expect(axiosPost).toHaveBeenCalledOnce())
    tokenStore.set('b-access', 'b-refresh')
    pending.reject(http({}, 401, { code: 'INVALID_TOKEN' }))
    await expect(request).rejects.toBeDefined()
    expect(storage.get('access_token')).toBe('b-access')
    expect(window.location.href).toBe('/before')
  })

  test('a failed refresh of the current session clears it and redirects to login once', async () => {
    stubBrowserStorage([['access_token', 'access'], ['refresh_token', 'refresh']])
    tokenStore.set('access', 'refresh')
    axiosPost.mockRejectedValue(http({}, 401, { code: 'INVALID_TOKEN' }))
    const adapter = vi.fn(async config => { throw http(config, 401) })
    api.defaults.adapter = adapter
    await expect(api.get('/api/v1/profiles/me')).rejects.toBeDefined()
    expect(storage.has('access_token')).toBe(false)
    expect(window.location.href).toBe(SESSION_ENDED_LOGIN_URL)
    expect(adapter).toHaveBeenCalledOnce()
  })

  test('a request sent by an ended session is not replayed after a new login', async () => {
    stubBrowserStorage([['access_token', 'a-access'], ['refresh_token', 'a-refresh']])
    tokenStore.set('a-access', 'a-refresh')
    const gate = deferred()
    const adapter = vi.fn(async config => { await gate.promise; throw http(config, 401) })
    api.defaults.adapter = adapter
    const request = api.get('/api/v1/profiles/me')
    await vi.waitFor(() => expect(adapter).toHaveBeenCalledOnce())
    tokenStore.set('b-access', 'b-refresh')
    gate.resolve()
    await expect(request).rejects.toMatchObject({ response: { status: 401 } })
    expect(axiosPost).not.toHaveBeenCalled()
    expect(adapter).toHaveBeenCalledOnce()
  })

  test('logout with the Backend unavailable still clears locally and reports no server revocation', async () => {
    stubBrowserStorage([['access_token', 'access'], ['refresh_token', 'refresh']])
    api.defaults.adapter = vi.fn(async () => { throw new Error('Network Error') })
    await expect(logout()).resolves.toEqual({ serverRevoked: false })
    expect(storage.has('access_token')).toBe(false)
    expect(storage.has('refresh_token')).toBe(false)
  })

  // FIX-12 — refresh across tabs (Web Locks). `lockRequest` plays the other tab: it runs before
  // this tab gets the lock, the way a refresh in another tab would.
  const stubLocks = beforeTask => {
    const request = vi.fn(async (name, task) => { await beforeTask?.(); return task() })
    vi.stubGlobal('navigator', { locks: { request } })
    return request
  }
  test('FIX-12: refreshes take the shared cross-tab lock', async () => {
    stubBrowserStorage([['access_token', 'old-access'], ['refresh_token', 'old-refresh']])
    tokenStore.set('old-access', 'old-refresh')
    const request = stubLocks()
    axiosPost.mockResolvedValue({ data: { accessToken: 'new-access', refreshToken: 'new-refresh' } })
    api.defaults.adapter = vi.fn(async config => {
      if (config.headers.Authorization === 'Bearer new-access') return { config, status: 200, data: {}, headers: {} }
      throw http(config, 401)
    })
    await expect(api.get('/api/v1/a')).resolves.toMatchObject({ status: 200 })
    expect(request).toHaveBeenCalledOnce()
    expect(request.mock.calls[0][0]).toBe(REFRESH_LOCK_NAME)
    expect(JSON.parse(JSON.stringify(axiosPost.mock.calls[0][1]))).toEqual({ refreshToken: 'old-refresh' })
    expect(storage.get('refresh_token')).toBe('new-refresh')
  })
  test('FIX-12: tokens rotated by another tab are adopted; the consumed refresh token is never resent', async () => {
    stubBrowserStorage([['access_token', 'old-access'], ['refresh_token', 'old-refresh']])
    tokenStore.set('old-access', 'old-refresh')
    stubLocks(() => { storage.set('access_token', 'tab-b-access'); storage.set('refresh_token', 'tab-b-refresh') })
    const adapter = vi.fn(async config => {
      if (config.headers.Authorization === 'Bearer tab-b-access') return { config, status: 200, data: {}, headers: {} }
      throw http(config, 401)
    })
    api.defaults.adapter = adapter
    await expect(api.get('/api/v1/a')).resolves.toMatchObject({ status: 200 })
    expect(axiosPost).not.toHaveBeenCalled()
    expect(storage.get('refresh_token')).toBe('tab-b-refresh')
    expect(window.location.href).toBe('/before')
  })
  test('FIX-12: a session ended in another tab is not refreshed and leads to the session-ended login', async () => {
    stubBrowserStorage([['access_token', 'old-access'], ['refresh_token', 'old-refresh']])
    tokenStore.set('old-access', 'old-refresh')
    stubLocks(() => { storage.delete('access_token'); storage.delete('refresh_token') })
    api.defaults.adapter = vi.fn(async config => { throw http(config, 401) })
    await expect(api.get('/api/v1/a')).rejects.toBeDefined()
    expect(axiosPost).not.toHaveBeenCalled()
    expect(window.location.href).toBe(SESSION_ENDED_LOGIN_URL)
  })
  test('FIX-12: a local sign-in while waiting for the lock never refreshes the new account', async () => {
    stubBrowserStorage([['access_token', 'a-access'], ['refresh_token', 'a-refresh']])
    tokenStore.set('a-access', 'a-refresh')
    stubLocks(() => { tokenStore.set('b-access', 'b-refresh') })
    api.defaults.adapter = vi.fn(async config => { throw http(config, 401) })
    await expect(api.get('/api/v1/a')).rejects.toMatchObject({ response: { status: 401 } })
    expect(axiosPost).not.toHaveBeenCalled()
    expect(storage.get('refresh_token')).toBe('b-refresh')
    expect(window.location.href).toBe('/before')
  })
  test('FIX-12: the login page explains an ended session before asking to sign in', () => {
    stubBrowserStorage()
    const markup = render(<LoginPage />, SESSION_ENDED_LOGIN_URL)
    expect(markup).toContain('Your session has ended')
    expect(markup).toMatch(/role="alert"/)
    expect(render(<LoginPage />, ROUTES.login)).not.toContain('Your session has ended')
  })

  test('logout without a refresh token makes no request', async () => {
    stubBrowserStorage([['access_token', 'access']])
    const adapter = vi.fn()
    api.defaults.adapter = adapter
    await expect(logout()).resolves.toEqual({ serverRevoked: false })
    expect(adapter).not.toHaveBeenCalled()
    expect(storage.has('access_token')).toBe(false)
  })
})

describe('real identity isolation (M-04)', () => {
  const realJwt = 'eyJhbGciOiJSUzI1NiJ9.eyJzdWIiOiJ1c2VyIn0.signature'
  test('a real authenticated account receives the safe incomplete profile, not the demo user', () => {
    stubBrowserStorage([['access_token', realJwt], ['refresh_token', 'r'.repeat(43)]])
    const user = getCurrentUser()
    expect(user).toBe(INCOMPLETE_PROFILE_USER)
    expect(user.name).not.toMatch(/Quang Huy|Demo/)
    expect(user.roles).toEqual(['learner'])
    expect(user.verificationStatus).not.toBe('VERIFIED')
    expect(user.rating).toBeNull()
    expect(resolveAccountMode({ user, source: 'sample' })).toMatchObject({ isAuthorizedTutor: false, canSwitch: false, mode: 'learner' })
  })
  test.each([
    ['a stale demo account selection', [['access_token', realJwt], ['tutornet.mock.active-account.v1', 'tutor']]],
    ['the former mock access token value', [['access_token', 'mock-access-token'], ['tutornet.mock.active-account.v1', 'learner']]],
  ])('%s never grants demo identity, roles or verification', (_, entries) => {
    stubBrowserStorage(entries)
    const user = getCurrentUser()
    expect(user).toBe(INCOMPLETE_PROFILE_USER)
    expect(user.roles).toEqual(['learner'])
    expect(user.name).not.toMatch(/Demo/)
  })
})

describe('telemetry redaction (L-02)', () => {
  test('tokens and passwords in auth failures are redacted', async () => {
    const sendBatch = vi.fn().mockResolvedValue(undefined)
    const telemetry = createClientTelemetry({ enabled: true, sendBatch })
    telemetry.record({
      level: 'error',
      message: 'login failed password=hunter2-hunter2 refresh_token=abc.def access_token=xyz',
      metadata: { url: `https://app.test/api/v1/auth/login?password=p&refresh_token=t`, refreshToken: 'r'.repeat(43), password: 'p' },
    })
    await telemetry.flush()
    const serialized = JSON.stringify(sendBatch.mock.calls[0][0])
    for (const secret of ['hunter2', 'abc.def', 'xyz', 'r'.repeat(43), 'refresh_token=t']) expect(serialized).not.toContain(secret)
  })
})
