import React from 'react'
import { expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'

vi.mock('@tanstack/react-query', async () => {
  const actual = await vi.importActual('@tanstack/react-query')
  return {
    ...actual,
    useMutation: () => ({
      mutate: vi.fn(),
      isPending: false,
      error: { response: { status: 401 } },
    }),
  }
})

import { LoginForm } from '@/features/auth-login'

vi.stubGlobal('React', React)

test('failed login is announced by one assertive live region', () => {
  const markup = renderToStaticMarkup(
    <MemoryRouter>
      <LoginForm />
    </MemoryRouter>,
  )

  expect(markup).toContain('aria-live="assertive"')
  expect(markup).toContain('Incorrect email/username or password, or your email is not verified yet.')
  expect(markup.match(/role="alert"/g) ?? []).toHaveLength(0)
})
