// @vitest-environment happy-dom
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { describe, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'

const { getOpportunity } = vi.hoisted(() => ({ getOpportunity: vi.fn() }))
const { isLoggedIn } = vi.hoisted(() => ({ isLoggedIn: vi.fn() }))
const { useLocation, useRouteError, useRevalidator } = vi.hoisted(() => ({
  useLocation: vi.fn(),
  useRouteError: vi.fn(),
  useRevalidator: vi.fn(),
}))

vi.mock('@/entities/opportunity', async importOriginal => ({ ...(await importOriginal()), getOpportunity }))
vi.mock('@/entities/session', async importOriginal => ({ ...(await importOriginal()), isLoggedIn }))
vi.mock('react-router-dom', async importOriginal => {
  const actual = await importOriginal()
  return { ...actual, useLocation, useRouteError, useRevalidator }
})

import { loadOpportunityRoute } from '@/app/router'
import { OpportunityRouteErrorPage } from '@/pages/router-errors'
import { getSafeReturnTo } from '@/pages/login/model/getSafeReturnTo'

const opportunityId = '4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31'

describe('opportunity route loader', () => {
  test('redirects unauthenticated navigation before requesting the opportunity', async () => {
    isLoggedIn.mockReturnValue(false)

    const redirectResponse = await loadOpportunityRoute({ params: { opportunityId } }).catch(error => error)
    expect(redirectResponse).toMatchObject({ status: 302 })
    expect(redirectResponse.headers.get('Location')).toBe(`/login?returnTo=${encodeURIComponent(`/opportunity/${opportunityId}`)}`)
    expect(getOpportunity).not.toHaveBeenCalled()
  })

  test('requests an opportunity only for an authenticated navigation', async () => {
    isLoggedIn.mockReturnValue(true)
    getOpportunity.mockResolvedValue({ id: opportunityId, learnerUserId: opportunityId })

    await loadOpportunityRoute({ params: { opportunityId } })

    expect(getOpportunity).toHaveBeenCalledWith(opportunityId)
  })
})

describe('opportunity route error recovery', () => {
  test('offers login recovery for an expired authenticated request', () => {
    useRouteError.mockReturnValue({ status: 401, statusText: 'Unauthorized' })
    useRevalidator.mockReturnValue({ revalidate: vi.fn(), state: 'idle' })
    useLocation.mockReturnValue({ pathname: `/opportunity/${opportunityId}`, search: '' })

    const markup = renderToStaticMarkup(<MemoryRouter><OpportunityRouteErrorPage /></MemoryRouter>)

    expect(markup).toContain('Your session has expired')
    expect(markup).toContain(`/login?returnTo=${encodeURIComponent(`/opportunity/${opportunityId}`)}`)
    expect(markup).not.toContain('evil.example')
  })

  test('recognizes Axios response status for expired-session recovery', () => {
    useRouteError.mockReturnValue({ response: { status: 403 }, statusText: 'Forbidden' })
    useRevalidator.mockReturnValue({ revalidate: vi.fn(), state: 'idle' })
    useLocation.mockReturnValue({ pathname: `/opportunity/${opportunityId}`, search: '' })

    const markup = renderToStaticMarkup(<MemoryRouter><OpportunityRouteErrorPage /></MemoryRouter>)

    expect(markup).toContain('Your session has expired')
    expect(markup).toContain(`/login?returnTo=${encodeURIComponent(`/opportunity/${opportunityId}`)}`)
    expect(markup).not.toContain('Try again')
  })

  test('offers retry and home recovery for a network loader failure', () => {
    const revalidate = vi.fn()
    useRouteError.mockReturnValue(new Error('Network unavailable'))
    useRevalidator.mockReturnValue({ revalidate, state: 'idle' })

    const markup = renderToStaticMarkup(<MemoryRouter><OpportunityRouteErrorPage /></MemoryRouter>)

    expect(markup).toContain('Try again')
    expect(markup).toContain('/')
  })

  test('renders terminal Not Found recovery for invalid IDs and API 404s', () => {
    useRouteError.mockReturnValue({ code: 'INVALID_REQUEST_VALUE', status: 404 })
    useRevalidator.mockReturnValue({ revalidate: vi.fn(), state: 'idle' })
    const invalidMarkup = renderToStaticMarkup(<MemoryRouter><OpportunityRouteErrorPage /></MemoryRouter>)
    expect(invalidMarkup).toContain('Opportunity not found')
    expect(invalidMarkup).not.toContain('Try again')

    useRouteError.mockReturnValue({ response: { status: 404 } })
    const notFoundMarkup = renderToStaticMarkup(<MemoryRouter><OpportunityRouteErrorPage /></MemoryRouter>)
    expect(notFoundMarkup).toContain('Opportunity not found')
  })

  test('accepts only internal same-origin return paths after login', () => {
    expect(getSafeReturnTo('/opportunity/' + opportunityId)).toBe('/opportunity/' + opportunityId)
    expect(getSafeReturnTo('https://evil.example/steal')).toBe('/')
    expect(getSafeReturnTo('//evil.example/steal')).toBe('/')
  })
})
