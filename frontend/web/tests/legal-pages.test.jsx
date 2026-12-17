/** @vitest-environment happy-dom */
import React from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { routeConfig } from '@/app/router'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

function renderRoute(path) {
  const router = createMemoryRouter(routeConfig, { initialEntries: [path] })
  return render(<RouterProvider router={router} />)
}

describe('Terms and Privacy routes', () => {
  it('renders Terms content instead of the generic placeholder', async () => {
    renderRoute(ROUTES.terms)
    expect(await screen.findByRole('heading', { name: 'Terms of Service' })).not.toBeNull()
    expect(screen.queryByText('This area is coming soon.')).toBeNull()
    expect(screen.getByText(/discover tutors, share learning requests/)).not.toBeNull()
  })

  it('renders Privacy content instead of the generic placeholder', async () => {
    renderRoute(ROUTES.privacy)
    expect(await screen.findByRole('heading', { name: 'Privacy Policy' })).not.toBeNull()
    expect(screen.queryByText('This area is coming soon.')).toBeNull()
    expect(screen.getByText(/profile management, tutor search, learning requests, the social feed, messaging/)).not.toBeNull()
  })
})
