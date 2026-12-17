/** @vitest-environment happy-dom */
import React from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { cleanup, render, screen } from '@testing-library/react'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { ROUTES } from '@/shared/config'
import { routeConfig } from '@/app/router'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

function renderRoute(path) {
  const router = createMemoryRouter(routeConfig, { initialEntries: [path] })
  return render(<QueryClientProvider client={new QueryClient()}><RouterProvider router={router} /></QueryClientProvider>)
}

describe('Terms and Privacy routes', () => {
  it('renders Terms content instead of the generic placeholder', async () => {
    renderRoute(ROUTES.terms)
    expect(await screen.findByRole('heading', { name: 'Terms of Service' })).not.toBeNull()
    expect(screen.getByText('Bản nháp — nội dung pháp lý chính thức sẽ được cập nhật / Draft — official legal text pending')).not.toBeNull()
    expect(screen.queryByText('This area is coming soon.')).toBeNull()
    expect(screen.getByText(/academic demonstration of learner and tutor features/)).not.toBeNull()
  })

  it('renders Privacy content instead of the generic placeholder', async () => {
    renderRoute(ROUTES.privacy)
    expect(await screen.findByRole('heading', { name: 'Privacy Policy' })).not.toBeNull()
    expect(screen.getByText('Bản nháp — nội dung pháp lý chính thức sẽ được cập nhật / Draft — official legal text pending')).not.toBeNull()
    expect(screen.queryByText('This area is coming soon.')).toBeNull()
    expect(screen.getByText(/does not describe data retention, deletion, or sharing practices/)).not.toBeNull()
  })

  it('links to both legal routes from registration', async () => {
    renderRoute(ROUTES.register)
    const termsLink = await screen.findByRole('link', { name: 'Terms of Service' })
    expect(termsLink.getAttribute('href')).toBe(ROUTES.terms)
    expect(screen.getByRole('link', { name: 'Privacy Policy' }).getAttribute('href')).toBe(ROUTES.privacy)
    const consent = screen.getByRole('checkbox')
    expect(consent.parentElement.textContent).toContain('I understand these are draft pages, not final legal terms.')
    expect(consent.parentElement.textContent).not.toContain('I agree')
  })
})
