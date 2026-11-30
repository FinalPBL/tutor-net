import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { VerifyPage } from '@/pages/verify'
import { VerificationStatus } from '@/features/auth-verify/ui/VerificationStatus'
import { RegisterForm } from '@/features/auth-register'

beforeEach(() => { vi.stubGlobal('React', React); vi.useFakeTimers() })
afterEach(() => { vi.useRealTimers(); vi.unstubAllGlobals(); vi.unstubAllEnvs() })
const render = (element, state) => renderToStaticMarkup(
  <QueryClientProvider client={new QueryClient()}>
    <MemoryRouter initialEntries={[{ pathname: '/verify', state }]}>{element}</MemoryRouter>
  </QueryClientProvider>,
)

test.each([
  ['development with the removed mock flag set', { DEV: true, PROD: false, VITE_ENABLE_AUTH_MOCKS: 'true' }],
  ['development', { DEV: true, PROD: false }],
])('%s: check-email screen has no demo panel or simulated links', (_, env) => {
  for (const [key, value] of Object.entries(env)) vi.stubEnv(key, value)
  const markup = render(<VerifyPage />, { email: 'student@example.com' })
  expect(markup).toContain('Resend Verification Email')
  expect(markup).not.toMatch(/Developer Demo Panel|Simulate|simulated|scenario=|<details/)
})
test('navigation email is shown safely', () => {
  const markup = render(<VerifyPage />, { email: 'student@example.com' })
  expect(markup.match(/student@example.com/g)).toHaveLength(1)
  expect(markup).not.toContain('verification-email')
  expect(render(<VerifyPage />, { email: { unexpected: true } })).not.toContain('[object Object]')
})
test('production check-email screen omits all developer controls and email input', () => {
  vi.stubEnv('DEV', false)
  const markup = render(<VerifyPage />, { email: 'student@example.com' })
  for (const text of ['Check your email', 'Resend Verification Email', 'Back to Login', 'Inbox', 'Spam/Junk']) expect(markup).toContain(text)
  expect(markup.match(/student@example.com/g)).toHaveLength(1)
  expect(markup).not.toMatch(/Developer Demo Panel|Simulate|simulated|scenario=|<input|<details/)
})
test.each([
  ['verifying', 'Verifying your email'], ['success', 'Email verified successfully'],
  ['invalid', 'Invalid Verification Link'], ['failed', 'Verification Failed'],
])('real result presentation supports %s without simulation copy', (status, title) => {
  const markup = render(<VerificationStatus status={status} />)
  expect(markup).toContain(title)
  expect(markup).not.toMatch(/simulated|Go to Dashboard/)
  if (status === 'success') { expect(markup).toContain('Continue to Sign in'); expect(markup).toContain('href="/login"') }
  else if (status === 'verifying') { expect(markup).toContain('disabled=""'); expect(markup).toContain('aria-busy="true"') }
  else expect(markup).toContain('Request a new verification email')
  if (status === 'failed') expect(markup).toContain('Try again')
})
test('a mock scenario link is treated as a missing token', () => {
  vi.stubEnv('DEV', true)
  vi.stubEnv('VITE_ENABLE_AUTH_MOCKS', 'true')
  const markup = renderToStaticMarkup(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={['/verify/result?scenario=success']}><VerifyPage result /></MemoryRouter>
    </QueryClientProvider>,
  )
  expect(markup).toContain('Invalid Verification Link')
  expect(markup).not.toMatch(/Email verified successfully|simulated/)
})
test('real result presentation has no simulation copy and sends verified users to Sign in', () => {
  const success = render(<VerificationStatus status="success" />)
  expect(success).not.toContain('simulated')
  expect(success).toContain('Continue to Sign in')
  expect(success).toContain('href="/login"')
  const invalid = render(<VerificationStatus status="invalid" />)
  expect(invalid).not.toContain('simulated')
  expect(invalid).toMatch(/invalid, incomplete, expired or has already been used/)
  expect(invalid).toContain('Request a new verification email')
})
test('result route without a token shows the invalid-link state and does not start verifying', () => {
  const markup = render(<VerifyPage result />)
  expect(markup).toContain('Invalid Verification Link')
  expect(markup).not.toContain('Verifying your email')
})
test('registration requests only credentials and retains terms without preview disclosure', () => {
  const markup = render(<RegisterForm />).replaceAll("&#x27;", "'")
  for (const text of ['Confirm password', 'Terms of Service', 'type="email"', 'At least 15 characters']) expect(markup).toContain(text)
  expect(markup).not.toMatch(/no account is created|no email is sent|UI preview|preview account/)
  expect(markup).not.toMatch(/verification code|Email or phone|Full name|learner|tutor-profile|onboarding-role/)
})

test('email change link asks guests to sign in and reopen instead of verifying registration', () => {
  const markup = renderToStaticMarkup(
    <QueryClientProvider client={new QueryClient()}>
      <MemoryRouter initialEntries={['/verify-email#token=' + 'A'.repeat(43) + '&purpose=CHANGE_EMAIL']}>
        <VerifyPage result />
      </MemoryRouter>
    </QueryClientProvider>,
  )
  expect(markup).toContain('Sign in to confirm your email change')
  expect(markup).not.toContain('Request a new verification email')
})

test('email change success and errors use the account change instructions', () => {
  expect(render(<VerificationStatus emailChange status="success" />)).toContain('Email changed successfully')
  const invalid = render(<VerificationStatus emailChange status="invalid" />)
  expect(invalid).toContain('Request a new email change from your account')
  expect(invalid).not.toContain('Request a new verification email')
})
