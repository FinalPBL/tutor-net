import { describe, expect, it } from 'vitest'
import { api, shouldRefreshAfterUnauthorized, tokenStore } from './client'

describe('shared request session fencing', () => {
  it('does not refresh an owner-cleanup request with the current account after a session switch', () => {
    const error = {
      response: { status: 401 },
      config: { url: '/api/v1/notifications/devices/11111111-1111-4111-8111-111111111111', __skipSessionRefresh: true },
    }
    expect(shouldRefreshAfterUnauthorized(error, { refresh: 'current-account-refresh-token' })).toBe(false)
  })

  it('keeps ordinary authenticated requests eligible for a same-session refresh', () => {
    const error = { response: { status: 401 }, config: { url: '/api/v1/notifications/unread-count' } }
    expect(shouldRefreshAfterUnauthorized(error, { refresh: 'refresh-token' })).toBe(true)
  })

  it('rejects a captured request before dispatch when the session epoch changed', async () => {
    const requestInterceptor = api.interceptors.request.handlers.find(Boolean).fulfilled
    await expect(requestInterceptor({
      url: '/api/v1/notifications/devices',
      headers: {},
      __expectedSessionEpoch: tokenStore.epoch - 1,
    })).rejects.toMatchObject({ name: 'StaleSessionError' })
  })
})
