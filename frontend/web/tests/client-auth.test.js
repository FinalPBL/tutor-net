import axios from 'axios'
import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'
import { api, tokenStore } from '@/shared/api/client'

describe('shared authentication client', () => {
  let originalAdapter
  let originalWindow

  beforeEach(() => {
    const values = new Map([['access_token', 'access'], ['refresh_token', 'refresh']])
    vi.stubGlobal('localStorage', {
      getItem: key => values.get(key) ?? null,
      setItem: (key, value) => values.set(key, String(value)),
      removeItem: key => values.delete(key),
    })
    originalAdapter = api.defaults.adapter
    originalWindow = globalThis.window
    globalThis.window = { location: { href: '/before' } }
    tokenStore.set('access', 'refresh')
  })

  afterEach(() => {
    api.defaults.adapter = originalAdapter
    globalThis.window = originalWindow
    vi.restoreAllMocks()
    vi.unstubAllGlobals()
  })

  test('refreshes through the canonical Identity endpoint with the shared API base URL', async () => {
    api.defaults.adapter = vi.fn()
      .mockRejectedValueOnce({ response: { status: 401 }, config: { url: '/protected', headers: {} } })
      .mockResolvedValueOnce({ data: { ok: true }, status: 200, config: { url: '/protected' } })
    const refresh = vi.spyOn(axios, 'post').mockResolvedValue({ data: { accessToken: 'new-access', refreshToken: 'new-refresh' } })

    await expect(api.get('/protected')).resolves.toMatchObject({ data: { ok: true } })

    expect(refresh).toHaveBeenCalledWith('/api/v1/auth/token/refresh', { refreshToken: 'refresh' }, { baseURL: api.defaults.baseURL })
    expect(tokenStore.access).toBe('new-access')
    expect(tokenStore.refresh).toBe('new-refresh')
  })

  test('serializes concurrent unauthorized requests behind one refresh', async () => {
    let releaseRefresh
    const refreshReady = new Promise(resolve => { releaseRefresh = resolve })
    api.defaults.adapter = vi.fn().mockImplementation(async config => {
      if (!config._retry) throw { response: { status: 401 }, config }
      return { data: { ok: true }, status: 200, config }
    })
    const refresh = vi.spyOn(axios, 'post').mockImplementation(() => refreshReady.then(() => ({ data: { accessToken: 'new-access', refreshToken: 'new-refresh' } })))

    const first = api.get('/first')
    const second = api.get('/second')
    const both = Promise.all([first, second])
    await vi.waitFor(() => expect(refresh).toHaveBeenCalledOnce())
    releaseRefresh()

    await expect(both).resolves.toHaveLength(2)
  })

  test('clears tokens and redirects when refresh fails', async () => {
    api.defaults.adapter = vi.fn().mockRejectedValue({ response: { status: 401 }, config: { url: '/protected', headers: {} } })
    vi.spyOn(axios, 'post').mockRejectedValue(new Error('refresh unavailable'))

    await expect(api.get('/protected')).rejects.toThrow('refresh unavailable')

    expect(tokenStore.access).toBeNull()
    expect(tokenStore.refresh).toBeNull()
    expect(window.location.href).toBe('/login')
  })
})
