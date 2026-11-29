// Forgot / Reset password: token handling, password boundaries (EP/BVA), error mapping, static
// presentation and API contract. Browser behaviour (fragment removal, double submit, rate
// limits, real email) is covered by the Selenium suite 06-reset against the real Identity.
import React from 'react'
import { readFileSync } from 'node:fs'
import { dirname, resolve } from 'node:path'
import { fileURLToPath } from 'node:url'
import { afterEach, describe, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { readResetToken, RESET_TOKEN_PATTERN } from '@/features/auth-password-reset'
import { checkNewPassword, PASSWORD_ERRORS } from '@/features/auth-register/model/passwordPolicy'
import { getPasswordResetConfirmMessage, getPasswordResetConfirmStatus, getPasswordResetRequestErrorMessage } from '@/shared/api'
import { api, isAuthEndpoint, shouldRefreshAfterUnauthorized } from '@/shared/api/client'
import { requestPasswordReset, confirmPasswordReset } from '@/entities/session'
import { ResetPasswordPage } from '@/pages/reset-password'
import { ForgotPasswordPage } from '@/pages/forgot-password'

globalThis.React = React
const TOKEN = 'A'.repeat(42) + '_'
const here = dirname(fileURLToPath(import.meta.url))
const rootFor = file => resolve(here, '..', file)

afterEach(() => { vi.restoreAllMocks() })

const problem = (status, code, headers = {}) => Object.assign(new Error(`HTTP ${status}`), {
  response: { status, data: { code }, headers },
})

describe('reset token from the URL fragment', () => {
  test('accepts a well-formed fragment token', () => {
    expect(readResetToken(`#token=${TOKEN}`)).toBe(TOKEN)
  })

  test.each([
    ['missing fragment', ''],
    ['query token only (not accepted)', `?token=${TOKEN}`],
    ['empty token', '#token='],
    ['42 characters (BVA low)', `#token=${'A'.repeat(42)}`],
    ['44 characters (BVA high)', `#token=${'A'.repeat(44)}`],
    ['non base64url character', `#token=${'A'.repeat(42)}+`],
    ['padding character', `#token=${'A'.repeat(42)}=`],
    ['verification token name', `#verify=${TOKEN}`],
  ])('rejects %s', (_, hash) => {
    expect(readResetToken(hash)).toBeNull()
  })

  test('pattern is exactly 43 base64url characters', () => {
    expect(RESET_TOKEN_PATTERN.test(TOKEN)).toBe(true)
    expect(RESET_TOKEN_PATTERN.test(`${TOKEN}x`)).toBe(false)
  })
})

// Password boundaries mirror Identity PasswordPolicy: 15..72 UTF-8 bytes after NFC.
describe('password policy boundaries (EP/BVA)', () => {
  test.each([
    ['14 ASCII characters', 'a'.repeat(14), PASSWORD_ERRORS.TOO_SHORT],
    ['15 ASCII characters (min)', 'a'.repeat(15), null],
    ['72 ASCII bytes (max)', 'a'.repeat(72), null],
    ['73 ASCII bytes', 'a'.repeat(73), PASSWORD_ERRORS.TOO_LONG],
    ['Vietnamese, 15 code points, under 72 bytes', 'Mật khẩu tiếng Việt an', null],
    ['accented 15 chars = 30 bytes', 'é'.repeat(15), null],
    ['71 ASCII + 1 two-byte char = 73 bytes', 'a'.repeat(71) + 'é', PASSWORD_ERRORS.TOO_LONG],
    ['36 three-byte chars = 108 bytes', 'ệ'.repeat(36), PASSWORD_ERRORS.TOO_LONG],
    ['NFD 14 composed chars (28 raw code points)', 'é'.repeat(14), PASSWORD_ERRORS.TOO_SHORT],
    ['NFD 15 composed chars count as 15 after NFC', 'é'.repeat(15), null],
    ['whitespace only', ' '.repeat(20), PASSWORD_ERRORS.WHITESPACE_ONLY],
    ['leading and trailing spaces are kept (no trim)', '  ' + 'a'.repeat(15) + '  ', null],
    ['tab control character', 'a'.repeat(14) + '\t', PASSWORD_ERRORS.CONTROL_CHARACTER],
    ['lone high surrogate', 'a'.repeat(15) + '\ud800', PASSWORD_ERRORS.MALFORMED_UNICODE],
  ])('%s', (_, value, expected) => {
    expect(checkNewPassword(value)).toBe(expected)
  })
})

describe('error mapping (structured code only)', () => {
  test.each([
    ['429 is rate-limited', problem(429, 'AUTH_RATE_LIMITED', { 'retry-after': '30' }), 'rate-limited'],
    ['INVALID_TOKEN is one generic invalid state', problem(400, 'INVALID_TOKEN'), 'invalid'],
    ['INVALID_INPUT is a password input problem', problem(400, 'INVALID_INPUT'), 'input'],
    ['no response is a network error', new Error('Network Error'), 'network'],
    ['unexpected 500 is a generic failure', problem(500, 'INTERNAL'), 'failed'],
  ])('%s', (_, error, status) => {
    expect(getPasswordResetConfirmStatus(error)).toBe(status)
  })

  test('invalid-token copy names no cause (expired, used, unknown look the same)', () => {
    const message = getPasswordResetConfirmMessage(problem(400, 'INVALID_TOKEN'), 'invalid')
    expect(message).toBe('This reset link is invalid, has expired or has already been used.')
  })

  test('forgot request copy never reveals account state', () => {
    expect(getPasswordResetRequestErrorMessage(problem(500, 'X'))).not.toMatch(/exist|registered|google|disabled/i)
    expect(getPasswordResetRequestErrorMessage(problem(429, 'AUTH_RATE_LIMITED', { 'retry-after': '12' })))
      .toBe('Too many attempts. Please wait 12 seconds and try again.')
  })
})

describe('API contract', () => {
  test('forgot request posts the trimmed email to the reset request endpoint', async () => {
    const post = vi.spyOn(api, 'post').mockResolvedValue({ status: 202, data: '' })
    await requestPasswordReset('  student@example.com ')
    expect(post).toHaveBeenCalledWith('/api/v1/auth/password/reset/request', { email: 'student@example.com' })
  })

  test('confirm posts the token and password unchanged (no trim) to the confirm endpoint', async () => {
    const post = vi.spyOn(api, 'post').mockResolvedValue({ status: 204, data: '' })
    const password = '  Mật khẩu mới 2026  '
    await confirmPasswordReset({ token: TOKEN, password })
    expect(post).toHaveBeenCalledWith('/api/v1/auth/password/reset/confirm', { token: TOKEN, password })
  })

  test('reset endpoints are unauthenticated: no bearer token, no refresh on 401', () => {
    for (const url of [
      '/api/v1/auth/password/reset/request',
      '/api/v1/auth/password/reset/confirm',
      '/api/v1/auth/password-reset-requests',
      '/api/v1/auth/password-resets/confirm',
    ]) {
      expect(isAuthEndpoint({ url })).toBe(true)
      expect(shouldRefreshAfterUnauthorized({ config: { url }, response: { status: 401 } }, { refresh: 'r' })).toBe(false)
    }
  })
})

describe('static presentation', () => {
  const page = (element, path) => renderToStaticMarkup(
    <MemoryRouter initialEntries={[path]}>{element}</MemoryRouter>,
  )

  test('valid fragment shows the form and never renders the token', () => {
    const markup = page(<ResetPasswordPage />, `/reset-password#token=${TOKEN}`)
    expect(markup).toContain('Choose a new password')
    expect(markup).toContain('id="password"')
    expect(markup).toContain('id="confirmPassword"')
    expect(markup).not.toContain(TOKEN)
  })

  test.each([
    ['no fragment', '/reset-password'],
    ['malformed fragment', '/reset-password#token=short'],
    ['query token only', `/reset-password?token=${TOKEN}`],
  ])('%s shows no form and offers a new link', (_, path) => {
    const markup = page(<ResetPasswordPage />, path)
    expect(markup).toContain('Open the link from your email')
    expect(markup).not.toContain('<form')
    expect(markup).toContain('href="/forgot-password"')
    expect(markup).not.toContain(TOKEN)
  })

  test('forgot password page renders the email form with no success copy before submit', () => {
    const markup = page(<ForgotPasswordPage />, '/forgot-password')
    expect(markup).toContain('Reset your password')
    expect(markup).toContain('id="reset-email"')
    expect(markup).toContain('Send reset link')
    expect(markup).not.toMatch(/we've sent a password reset link/)
    expect(markup).toContain('href="/login"')
  })
})

describe('storage and logging hygiene', () => {
  test.each([
    'src/features/auth-password-reset/model/resetToken.js',
    'src/features/auth-password-reset/ui/ForgotPasswordForm.jsx',
    'src/features/auth-password-reset/ui/ResetPasswordForm.jsx',
    'src/pages/reset-password/ui/ResetPasswordPage.jsx',
  ])('%s never touches storage or the console', file => {
    const source = readFileSync(rootFor(file), 'utf8')
    expect(source).not.toMatch(/localStorage|sessionStorage|console\./)
  })
})
