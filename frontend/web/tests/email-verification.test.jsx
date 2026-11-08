import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { mockRegister } from '@/features/auth-register/model/mockRegister'
import { mockResend, mockVerify, getMockScenario, VERIFICATION_SCENARIOS } from '@/features/auth-verify/model/mockVerification'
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

test('mock registration completes asynchronously without a session, storage or network', async () => {
  const fetch = vi.fn(() => { throw new Error('Network forbidden') })
  const storage = { setItem: vi.fn() }
  vi.stubGlobal('fetch', fetch)
  vi.stubGlobal('localStorage', storage)
  const done = vi.fn()
  const promise = mockRegister({ email: 'student@example.com' }).then(done)
  expect(done).not.toHaveBeenCalled()
  await vi.runAllTimersAsync()
  await promise
  expect(done).toHaveBeenCalledWith({ email: 'student@example.com' })
  expect(fetch).not.toHaveBeenCalled()
  expect(storage.setItem).not.toHaveBeenCalled()
})
test('mock resend has pending, success and failure outcomes', async () => {
  const success = vi.fn()
  const pending = mockResend().then(success)
  expect(success).not.toHaveBeenCalled()
  await vi.runAllTimersAsync()
  await pending
  expect(success).toHaveBeenCalledOnce()
  const failure = expect(mockResend({ outcome: 'failed' })).rejects.toThrow('Mock resend failed')
  await vi.runAllTimersAsync()
  await failure
})
test.each(VERIFICATION_SCENARIOS)('mock verification resolves %s after loading', async scenario => {
  const result = mockVerify(scenario)
  await vi.runAllTimersAsync()
  await expect(result).resolves.toBe(scenario)
})
test.each(['', '?token=not-a-real-token', '?scenario=unknown'])('missing or unsupported mock scenario is invalid: %s', search => {
  expect(getMockScenario(search)).toBe('invalid')
})
test.each(VERIFICATION_SCENARIOS)('scenario link parses %s', scenario => {
  expect(getMockScenario(`?scenario=${scenario}`)).toBe(scenario)
})
test('development check-email screen keeps mock controls in a collapsed demo panel', () => {
  vi.stubEnv('DEV', true)
  const markup = render(<VerifyPage />)
  for (const text of ['Check your email', 'Resend Verification Email', 'Back to Login', 'Developer Demo Panel', 'no email is sent', 'scenario=success', 'scenario=expired', 'scenario=invalid', 'scenario=failed']) expect(markup).toContain(text)
  expect(markup).not.toMatch(/6-digit|inputMode="numeric"|Resend in|Verify account|<input[^>]*type="email"|<details[^>]*open/)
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
  ['expired', 'Verification Link Expired'], ['invalid', 'Invalid Verification Link'], ['failed', 'Verification Failed'],
])('result presentation supports %s', (status, title) => {
  const markup = render(<VerificationStatus status={status} />)
  expect(markup).toContain(title)
  expect(markup).toContain('this result is simulated')
  if (status === 'success') { expect(markup).toContain('Go to Dashboard'); expect(markup).toContain('href="/"') }
  else if (status === 'verifying') { expect(markup).toContain('disabled=""'); expect(markup).toContain('aria-busy="true"') }
  else expect(markup).toContain('Request a new verification email')
  if (status === 'failed') expect(markup).toContain('Try again')
})
test('result route starts with loading', () => {
  expect(render(<VerifyPage result />)).toContain('Verifying your email')
})
test('registration requests only credentials and retains terms with preview disclosure', () => {
  const markup = render(<RegisterForm />).replaceAll("&#x27;", "'")
  for (const text of ['Confirm password', 'Terms of Service', 'type="email"', 'no account is created']) expect(markup).toContain(text)
  expect(markup).not.toMatch(/verification code|Email or phone|Full name|learner|tutor-profile|onboarding-role/)
})
