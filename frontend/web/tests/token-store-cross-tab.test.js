import { afterEach, describe, expect, test, vi } from 'vitest'

afterEach(() => {
  vi.resetModules()
  vi.unstubAllGlobals()
})

describe('tokenStore cross-tab fencing', () => {
  test('storage logout advances the epoch and notifies Firebase session owners', async () => {
    const listeners = {}
    const storage = new Map([['access_token', 'old-access'], ['refresh_token', 'old-refresh']])
    vi.stubGlobal('window', { addEventListener: (type, listener) => { listeners[type] = listener } })
    vi.stubGlobal('localStorage', {
      getItem: key => storage.get(key) ?? null,
      setItem: (key, value) => storage.set(key, String(value)),
      removeItem: key => storage.delete(key),
    })

    const { tokenStore } = await import('@/shared/api/client')
    const changes = []
    tokenStore.subscribe(cause => changes.push(cause))
    const epoch = tokenStore.epoch

    listeners.storage({ key: 'access_token' })

    expect(tokenStore.epoch).toBe(epoch + 1)
    expect(changes).toEqual(['storage'])
  })
})
