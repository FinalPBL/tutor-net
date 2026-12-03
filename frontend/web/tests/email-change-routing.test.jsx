import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { verifyEmail, confirmEmailChange, isLoggedIn } from '@/entities/session'
import { VerificationResult } from '@/features/auth-verify/ui/VerificationResult'

vi.mock('@tanstack/react-query', () => ({ useQuery: vi.fn() }))
vi.mock('@/entities/session', () => ({ verifyEmail: vi.fn(), confirmEmailChange: vi.fn(), isLoggedIn: vi.fn() }))
const token = 'A'.repeat(43)

beforeEach(() => {
  vi.stubGlobal('React', React)
  vi.clearAllMocks()
  useQuery.mockReturnValue({ isPending: true })
  isLoggedIn.mockReturnValue(true)
})
afterEach(() => vi.unstubAllGlobals())

const render = suffix => renderToStaticMarkup(
  <MemoryRouter initialEntries={['/verify-email#token=' + token + suffix]}><VerificationResult /></MemoryRouter>,
)

test('signed-in email change routes the token exclusively to email-change confirmation', async () => {
  render('&purpose=CHANGE_EMAIL')
  const options = useQuery.mock.calls[0][0]
  expect(options.enabled).toBe(true)
  await options.queryFn()
  expect(confirmEmailChange).toHaveBeenCalledWith(token)
  expect(verifyEmail).not.toHaveBeenCalled()
})

test('ordinary verification continues using the public endpoint', async () => {
  render('')
  await useQuery.mock.calls[0][0].queryFn()
  expect(verifyEmail).toHaveBeenCalledWith(token)
  expect(confirmEmailChange).not.toHaveBeenCalled()
})

test('guest email change never starts a confirmation request', () => {
  isLoggedIn.mockReturnValue(false)
  expect(render('&purpose=CHANGE_EMAIL')).toContain('Sign in to confirm your email change')
  expect(useQuery.mock.calls[0][0].enabled).toBe(false)
})

test('successful email change remains successful after local session invalidation', () => {
  isLoggedIn.mockReturnValue(false)
  useQuery.mockReturnValue({ data: 'success' })
  expect(render('&purpose=CHANGE_EMAIL')).toContain('Email changed successfully')
})
