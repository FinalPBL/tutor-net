// @vitest-environment happy-dom
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { cleanup, fireEvent, render, screen, waitFor } from '@testing-library/react'
import { MemoryRouter } from 'react-router-dom'
import { api } from '@/shared/api'
import { changeSubscriptionPlan, getCurrentSubscription } from '@/entities/subscription/api/subscriptionApi'
import { SubscriptionPage } from '@/pages/subscription/ui/SubscriptionPage'

const CURRENT = {
  id: '11111111-1111-4111-8111-111111111111',
  userId: '22222222-2222-4222-8222-222222222222',
  plan: 'PLUS',
  status: 'ACTIVE',
  quotaLimit: 20,
  quotaConsumed: 7,
  startedAt: '2026-12-01T00:00:00Z',
  expiresAt: null,
}

beforeEach(() => { vi.restoreAllMocks(); vi.stubGlobal('React', React) })
afterEach(() => { cleanup(); vi.unstubAllGlobals(); vi.restoreAllMocks() })

function deferred() {
  let resolve
  const promise = new Promise(resolvePromise => { resolve = resolvePromise })
  return { promise, resolve }
}

test('reads the current actor subscription through the shared authenticated API client', async () => {
  const get = vi.spyOn(api, 'get').mockResolvedValue({ data: CURRENT })

  await expect(getCurrentSubscription()).resolves.toEqual(CURRENT)
  expect(get).toHaveBeenCalledWith('/api/v1/subscriptions/me', { signal: undefined })
})

test('changes only the selected plan through the contract endpoint', async () => {
  const put = vi.spyOn(api, 'put').mockResolvedValue({ data: { ...CURRENT, plan: 'PRO' } })

  await expect(changeSubscriptionPlan('PRO')).resolves.toEqual({ ...CURRENT, plan: 'PRO' })
  expect(put).toHaveBeenCalledWith('/api/v1/subscriptions/me/plan', { plan: 'PRO' }, { signal: undefined })
})

test('shows loading, current quota and applies a selected contract plan', async () => {
  const pending = deferred()
  const get = vi.spyOn(api, 'get').mockReturnValueOnce(pending.promise)
  const put = vi.spyOn(api, 'put').mockResolvedValue({ data: { ...CURRENT, plan: 'PRO' } })
  render(<MemoryRouter><SubscriptionPage /></MemoryRouter>)

  expect(screen.getByRole('status').textContent).toContain('Loading subscription')
  await waitFor(() => expect(get).toHaveBeenCalledWith('/api/v1/subscriptions/me', { signal: expect.any(AbortSignal) }))
  pending.resolve({ data: CURRENT })
  expect(await screen.findByText('7 of 20 used')).toBeTruthy()

  fireEvent.change(screen.getByLabelText('Subscription plan'), { target: { value: 'PRO' } })
  fireEvent.click(screen.getByRole('button', { name: 'Save plan' }))
  await waitFor(() => expect(put).toHaveBeenCalledWith('/api/v1/subscriptions/me/plan', { plan: 'PRO' }, { signal: undefined }))
  expect(await screen.findByText('Subscription plan updated.')).toBeTruthy()
  expect(screen.getByText('PRO', { selector: 'strong' })).toBeTruthy()
})

test('shows an error and retry action when the current subscription cannot load', async () => {
  const pending = deferred()
  const get = vi.spyOn(api, 'get')
    .mockRejectedValueOnce(new Error('Unavailable'))
    .mockReturnValueOnce(pending.promise)
  render(<MemoryRouter><SubscriptionPage /></MemoryRouter>)

  expect(await screen.findByRole('alert')).toBeTruthy()
  fireEvent.click(screen.getByRole('button', { name: 'Retry' }))
  expect(screen.getByRole('status').textContent).toContain('Loading subscription')
  await waitFor(() => expect(get).toHaveBeenCalledTimes(2))
  pending.resolve({ data: CURRENT })
  expect(await screen.findByText('7 of 20 used')).toBeTruthy()
})
