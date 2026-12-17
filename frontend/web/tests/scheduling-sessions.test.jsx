/** @vitest-environment happy-dom */
import React from 'react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'

const { get, actorId } = vi.hoisted(() => ({
  get: vi.fn(),
  actorId: { value: '11111111-1111-4111-8111-111111111111' },
}))

vi.mock('@/shared/api/client', () => ({ api: { get } }))
vi.mock('@/entities/profile/model/profileQueries', () => ({ useSessionUserId: () => actorId.value }))
vi.mock('@/widgets/app-header', () => ({ AppHeader: () => null, NAV_IDS: { SESSIONS: 'sessions' } }))

import { MySessionsPage } from '@/pages/scheduling/ui/MySessionsPage'
import { getMySessionsPage } from '@/entities/scheduling/api/schedulingApi'

const session = (id, overrides = {}) => ({
  id,
  relationshipId: '33333333-3333-4333-8333-333333333333',
  availabilityId: '44444444-4444-4444-8444-444444444444',
  learnerUserId: actorId.value,
  tutorUserId: '22222222-2222-4222-8222-222222222222',
  startsAt: '2026-12-20T03:00:00Z',
  endsAt: '2026-12-20T04:00:00Z',
  timeZone: 'Asia/Ho_Chi_Minh',
  status: 'REQUESTED',
  learnerCompleted: false,
  tutorCompleted: false,
  cancellationActorId: null,
  cancelledAt: null,
  cancellationReason: null,
  createdAt: '2026-12-18T02:00:00Z',
  updatedAt: '2026-12-18T02:00:00Z',
  ...overrides,
})

function renderPage() {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, gcTime: 0 } } })
  return { client, ...render(<QueryClientProvider client={client}><MemoryRouter><MySessionsPage /></MemoryRouter></QueryClientProvider>) }
}

beforeEach(() => { get.mockReset(); actorId.value = '11111111-1111-4111-8111-111111111111'; vi.stubGlobal('React', React) })
afterEach(() => { cleanup(); vi.unstubAllGlobals() })

describe('Scheduling session read integration', () => {
  it('reads the authenticated session page without sending an actor ID', async () => {
    const signal = new AbortController().signal
    get.mockResolvedValue({ data: [session('55555555-5555-4555-8555-555555555555')] })

    await expect(getMySessionsPage({ page: 2, size: 20, signal })).resolves.toMatchObject({
      items: [{ id: '55555555-5555-4555-8555-555555555555' }], page: 2, size: 20, hasNext: false,
    })
    expect(get).toHaveBeenCalledWith('/api/v1/sessions', { params: { page: 2, size: 20 }, signal })
  })

  it('shows actor-scoped sessions and fetches the next contract page on demand', async () => {
    const firstPage = Array.from({ length: 20 }, (_, index) => session(`55555555-5555-4555-8555-${String(index + 1).padStart(12, '0')}`))
    get.mockImplementation((_path, { params }) => Promise.resolve({
      data: params.page === 0 ? firstPage : [session('66666666-6666-4666-8666-666666666666')],
    }))

    renderPage()

    expect(await screen.findAllByText('Tutor session')).toHaveLength(20)
    expect(screen.getAllByText('Requested')).toHaveLength(20)
    expect(get).toHaveBeenCalledWith('/api/v1/sessions', expect.objectContaining({ params: { page: 0, size: 20 } }))
    fireEvent.click(screen.getByRole('button', { name: 'Load more sessions' }))
    await waitFor(() => expect(get).toHaveBeenCalledWith('/api/v1/sessions', expect.objectContaining({ params: { page: 1, size: 20 } })))
    expect(await screen.findByText('Session 21')).not.toBeNull()
  })

  it('does not show a cached prior actor session after the signed-in actor changes', async () => {
    get.mockResolvedValueOnce({ data: [session('55555555-5555-4555-8555-555555555555')] })
    const view = renderPage()
    expect(await screen.findByText('Tutor session')).not.toBeNull()

    actorId.value = '22222222-2222-4222-8222-222222222222'
    get.mockResolvedValueOnce({ data: [session('66666666-6666-4666-8666-666666666666', {
      learnerUserId: '33333333-3333-4333-8333-333333333333',
      tutorUserId: actorId.value,
    })] })
    view.rerender(<QueryClientProvider client={view.client}><MemoryRouter><MySessionsPage /></MemoryRouter></QueryClientProvider>)

    expect(await screen.findByText('Learner session')).not.toBeNull()
    expect(screen.queryByText('Tutor session')).toBeNull()
    expect(get).toHaveBeenCalledTimes(2)
  })

  it('shows an explicit empty state without substituting sample sessions', async () => {
    get.mockResolvedValue({ data: [] })
    renderPage()
    expect(await screen.findByText('No sessions yet.')).not.toBeNull()
    expect(screen.queryByText(/sample|demo session/i)).toBeNull()
  })

  it('keeps gateway failures visible and offers an explicit retry', async () => {
    get.mockRejectedValueOnce(Object.assign(new Error('offline'), { response: { status: 503, data: { detail: 'ignore server text' } } }))
      .mockResolvedValueOnce({ data: [session('55555555-5555-4555-8555-555555555555')] })
    renderPage()
    expect((await screen.findByRole('alert')).textContent).toContain('Sessions are temporarily unavailable through the API Gateway.')
    fireEvent.click(screen.getByRole('button', { name: 'Try again' }))
    expect(await screen.findByText('Tutor session')).not.toBeNull()
  })
})
