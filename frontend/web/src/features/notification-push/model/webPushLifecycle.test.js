import { afterEach, describe, expect, it, vi } from 'vitest'
import { createWebPushLifecycle } from './webPushLifecycle'

function makeHarness({ permission = 'default', registerFailure = null, removeFailure = null, storageFailure = false } = {}) {
  const sessionListeners = new Set()
  const windowListeners = new Map()
  const serviceWorkerListeners = new Map()
  const messageListeners = new Set()
  const callOrder = []
  const storage = new Map()
  const session = {
    access: 'token:alice',
    epoch: 1,
    subscribe(listener) { sessionListeners.add(listener); return () => sessionListeners.delete(listener) },
    change(access) {
      this.epoch += 1
      this.access = access
      sessionListeners.forEach(listener => listener('set'))
    },
    clear() {
      this.epoch += 1
      this.access = null
      sessionListeners.forEach(listener => listener('clear'))
    },
  }
  const browser = {
    Notification: {
      permission,
      requestPermission: vi.fn(() => { callOrder.push('permission'); browser.Notification.permission = 'granted'; return Promise.resolve('granted') }),
    },
    addEventListener: vi.fn((name, listener) => windowListeners.set(name, listener)),
    removeEventListener: vi.fn(name => windowListeners.delete(name)),
  }
  const firebase = {
    supported: vi.fn(async () => { callOrder.push('supported'); return true }),
    registerWorker: vi.fn(async () => ({ scope: '/' })),
    getToken: vi.fn(async () => 'fcm-token-alice'),
    deleteToken: vi.fn(async () => true),
    listen: vi.fn(listener => { messageListeners.add(listener); return () => messageListeners.delete(listener) }),
  }
  const serviceWorker = {
    addEventListener: vi.fn((name, listener) => serviceWorkerListeners.set(name, listener)),
    removeEventListener: vi.fn(name => serviceWorkerListeners.delete(name)),
  }
  const api = {
    registerDevice: vi.fn(async () => {
      if (registerFailure) throw registerFailure
      return { id: '11111111-1111-4111-8111-111111111111' }
    }),
    removeDevice: vi.fn(async () => {
      if (removeFailure) throw removeFailure
    }),
  }
  const inbox = { refresh: vi.fn(async () => {}) }
  const lifecycle = createWebPushLifecycle({
    session,
    actorForAccess: access => access?.split(':')[1] ?? null,
    readConfig: () => ({ vapidKey: 'public-vapid-key' }),
    fingerprint: async token => token.endsWith('-rotated') ? 'rotated-fingerprint' : 'opaque-sha256-fingerprint',
    firebase,
    api,
    inbox,
    storage: {
      getItem: key => storage.get(key) ?? null,
      setItem: (key, value) => {
        if (storageFailure && key.includes(':device:')) throw new Error('storage unavailable')
        storage.set(key, value)
      },
      removeItem: key => storage.delete(key),
    },
    browser,
    serviceWorker,
  })
  return { lifecycle, session, browser, firebase, api, inbox, storage, windowListeners, serviceWorkerListeners, messageListeners, callOrder }
}

afterEach(() => vi.restoreAllMocks())

describe('Web Push lifecycle', () => {
  it('requests permission only from enable and registers the returned owner-scoped device ID', async () => {
    const h = makeHarness()
    h.lifecycle.start()
    expect(h.browser.Notification.requestPermission).not.toHaveBeenCalled()

    await h.lifecycle.enable()

    expect(h.browser.Notification.requestPermission).toHaveBeenCalledOnce()
    expect(h.api.registerDevice).toHaveBeenCalledWith('fcm-token-alice', { authorization: 'Bearer token:alice', sessionEpoch: 1 })
    expect(h.lifecycle.getSnapshot()).toMatchObject({ status: 'enabled', actorId: 'alice', deviceId: '11111111-1111-4111-8111-111111111111' })
    expect([...h.storage.values()].join('|')).not.toContain('fcm-token-alice')
    expect(h.callOrder.indexOf('permission')).toBeLessThan(h.callOrder.indexOf('supported'))
  })

  it('does not initialize messaging when permission is denied', async () => {
    const h = makeHarness({ permission: 'denied' })
    h.lifecycle.start()

    await h.lifecycle.enable()

    expect(h.firebase.getToken).not.toHaveBeenCalled()
    expect(h.api.registerDevice).not.toHaveBeenCalled()
    expect(h.lifecycle.getSnapshot().status).toBe('denied')
  })

  it('does not ask for permission or contact Firebase when deployment configuration is absent', async () => {
    const h = makeHarness()
    const disabled = createWebPushLifecycle({
      session: h.session,
      actorForAccess: access => access?.split(':')[1] ?? null,
      readConfig: () => null,
      firebase: h.firebase,
      api: h.api,
      inbox: h.inbox,
      storage: { getItem: () => null, setItem: vi.fn(), removeItem: vi.fn() },
      browser: h.browser,
      serviceWorker: h.serviceWorker,
    })
    disabled.start()
    await disabled.enable()
    expect(disabled.getSnapshot().status).toBe('unavailable')
    expect(h.browser.Notification.requestPermission).not.toHaveBeenCalled()
    expect(h.firebase.getToken).not.toHaveBeenCalled()
  })

  it('retries a failed registration on the next online event without prompting again', async () => {
    const h = makeHarness()
    h.api.registerDevice.mockRejectedValueOnce(new Error('network unavailable'))
    h.lifecycle.start()
    await h.lifecycle.enable()
    expect(h.lifecycle.getSnapshot().status).toBe('error')
    h.api.registerDevice.mockImplementation(async () => ({ id: '11111111-1111-4111-8111-111111111111' }))
    h.windowListeners.get('online')()
    await vi.waitFor(() => expect(h.lifecycle.getSnapshot().status).toBe('enabled'))
    expect(h.browser.Notification.requestPermission).toHaveBeenCalledOnce()
  })

  it('removes the previous server registration after a rotated token is safely saved', async () => {
    const h = makeHarness()
    h.api.registerDevice
      .mockResolvedValueOnce({ id: '11111111-1111-4111-8111-111111111111' })
      .mockResolvedValueOnce({ id: '22222222-2222-4222-8222-222222222222' })
    h.lifecycle.start()
    await h.lifecycle.enable()
    h.firebase.getToken.mockResolvedValue('fcm-token-alice-rotated')

    await h.lifecycle.enable()

    expect(h.api.removeDevice).toHaveBeenCalledWith(
      '11111111-1111-4111-8111-111111111111',
      { authorization: 'Bearer token:alice', allowPriorSession: false, sessionEpoch: 1 },
    )
    expect(h.lifecycle.getSnapshot()).toMatchObject({ status: 'enabled', deviceId: '22222222-2222-4222-8222-222222222222' })
    expect(JSON.parse(h.storage.get('tutornet:web-push:device:alice'))).toMatchObject({
      deviceId: '22222222-2222-4222-8222-222222222222',
      tokenHash: 'rotated-fingerprint',
    })
  })

  it('retains and retries prior-device cleanup when token rotation removal fails', async () => {
    const h = makeHarness({ removeFailure: new Error('temporary API failure') })
    h.api.registerDevice
      .mockResolvedValueOnce({ id: '11111111-1111-4111-8111-111111111111' })
      .mockResolvedValueOnce({ id: '22222222-2222-4222-8222-222222222222' })
    h.lifecycle.start()
    await h.lifecycle.enable()
    h.firebase.getToken.mockResolvedValue('fcm-token-alice-rotated')

    await h.lifecycle.enable()
    expect(JSON.parse(h.storage.get('tutornet:web-push:device:alice'))).toMatchObject({ deviceId: '22222222-2222-4222-8222-222222222222' })
    expect(JSON.parse(h.storage.get('tutornet:web-push:cleanup:alice'))).toEqual([
      { actorId: 'alice', deviceId: '11111111-1111-4111-8111-111111111111', tokenHash: 'opaque-sha256-fingerprint' },
    ])

    h.api.removeDevice.mockImplementation(async () => {})
    h.windowListeners.get('online')()
    await vi.waitFor(() => expect(h.api.removeDevice).toHaveBeenCalledTimes(2))

    expect(h.api.removeDevice).toHaveBeenLastCalledWith(
      '11111111-1111-4111-8111-111111111111',
      { authorization: 'Bearer token:alice', allowPriorSession: false, sessionEpoch: 1 },
    )
    expect(JSON.parse(h.storage.get('tutornet:web-push:device:alice'))).toMatchObject({ deviceId: '22222222-2222-4222-8222-222222222222' })
    expect(h.storage.has('tutornet:web-push:cleanup:alice')).toBe(false)
  })

  it('cleans up token state and leaves no listeners after initial device registration fails', async () => {
    const h = makeHarness({ registerFailure: new Error('notification API unavailable') })
    h.lifecycle.start()
    await h.lifecycle.enable()

    expect(h.lifecycle.getSnapshot().status).toBe('error')
    expect(h.firebase.deleteToken).toHaveBeenCalledOnce()
    expect(h.firebase.listen).not.toHaveBeenCalled()
    expect(h.serviceWorkerListeners.size).toBe(0)
    expect([...h.storage.keys()].some(key => key.includes(':device:'))).toBe(false)
  })

  it('owner-deletes a successful server registration if the local device receipt cannot be stored', async () => {
    const h = makeHarness({ storageFailure: true })
    h.lifecycle.start()
    await h.lifecycle.enable()

    expect(h.api.removeDevice).toHaveBeenCalledWith(
      '11111111-1111-4111-8111-111111111111',
      { authorization: 'Bearer token:alice', allowPriorSession: true },
    )
    expect(h.firebase.listen).not.toHaveBeenCalled()
    expect(h.firebase.deleteToken).toHaveBeenCalledOnce()
    expect(h.lifecycle.getSnapshot().status).toBe('error')
  })

  it('retries owner cleanup in memory when local storage is unavailable', async () => {
    const h = makeHarness({ storageFailure: true, removeFailure: new Error('offline') })
    h.lifecycle.start()
    await h.lifecycle.enable()
    expect(h.api.removeDevice).toHaveBeenCalledTimes(1)
    h.api.removeDevice.mockImplementation(async () => {})
    h.api.registerDevice.mockRejectedValue(new Error('still unavailable'))
    h.windowListeners.get('online')()
    await vi.waitFor(() => expect(h.firebase.getToken).toHaveBeenCalledTimes(2))
    expect(h.api.removeDevice).toHaveBeenCalledTimes(2)
  })

  it('cleans up a token if runtime disposal races a failed initial registration', async () => {
    const h = makeHarness()
    let rejectRegistration
    h.api.registerDevice.mockImplementationOnce(() => new Promise((_, reject) => { rejectRegistration = reject }))
    const stop = h.lifecycle.start()
    const enabling = h.lifecycle.enable()
    await vi.waitFor(() => expect(rejectRegistration).toBeTypeOf('function'))
    stop()
    rejectRegistration(new Error('registration failed after page teardown'))
    await enabling

    expect(h.firebase.deleteToken).toHaveBeenCalledOnce()
    expect(h.firebase.listen).not.toHaveBeenCalled()
    expect(h.serviceWorkerListeners.size).toBe(0)
  })

  it('fences initialization that finishes after an actor switch', async () => {
    const h = makeHarness()
    let resolveToken
    h.firebase.getToken.mockImplementationOnce(() => new Promise(resolve => { resolveToken = resolve }))
    h.lifecycle.start()
    const enabling = h.lifecycle.enable()
    await vi.waitFor(() => expect(resolveToken).toBeTypeOf('function'))
    h.session.change('token:bob')
    resolveToken('stale-token')
    await enabling

    expect(h.api.registerDevice).not.toHaveBeenCalled()
    expect(h.lifecycle.getSnapshot().actorId).toBe('bob')
  })

  it('does not revoke a late token after a newer actor becomes current', async () => {
    const h = makeHarness()
    let resolveToken
    h.firebase.getToken.mockImplementationOnce(() => new Promise(resolve => { resolveToken = resolve }))
    h.lifecycle.start()
    const enabling = h.lifecycle.enable()
    await vi.waitFor(() => expect(resolveToken).toBeTypeOf('function'))

    h.session.change('token:bob')
    await new Promise(resolve => setTimeout(resolve, 0))
    expect(h.firebase.deleteToken).not.toHaveBeenCalled()
    resolveToken('stale-token-alice')
    await enabling

    expect(h.firebase.deleteToken).not.toHaveBeenCalled()
    expect(h.api.registerDevice).not.toHaveBeenCalled()
    expect(h.lifecycle.getSnapshot().actorId).toBe('bob')
  })

  it('revokes a token that resolves after logout', async () => {
    const h = makeHarness()
    let resolveToken
    h.firebase.getToken.mockImplementationOnce(() => new Promise(resolve => { resolveToken = resolve }))
    h.lifecycle.start()
    const enabling = h.lifecycle.enable()
    await vi.waitFor(() => expect(resolveToken).toBeTypeOf('function'))

    h.session.clear()
    await new Promise(resolve => setTimeout(resolve, 0))
    expect(h.firebase.deleteToken).not.toHaveBeenCalled()
    resolveToken('late-token-after-logout')
    await enabling
    await vi.waitFor(() => expect(h.firebase.deleteToken).toHaveBeenCalledOnce())

    expect(h.api.registerDevice).not.toHaveBeenCalled()
    expect(h.lifecycle.getSnapshot().actorId).toBeNull()
  })

  it('revokes a token that resolves after runtime disposal', async () => {
    const h = makeHarness()
    let resolveToken
    h.firebase.getToken.mockImplementationOnce(() => new Promise(resolve => { resolveToken = resolve }))
    const stop = h.lifecycle.start()
    const enabling = h.lifecycle.enable()
    await vi.waitFor(() => expect(resolveToken).toBeTypeOf('function'))

    stop()
    resolveToken('late-token-after-disposal')
    await enabling

    expect(h.firebase.deleteToken).toHaveBeenCalledOnce()
    expect(h.api.registerDevice).not.toHaveBeenCalled()
    expect(h.firebase.listen).not.toHaveBeenCalled()
  })

  it('removes a device whose registration response arrives after logout', async () => {
    const h = makeHarness()
    let resolveRegistration
    h.api.registerDevice.mockImplementationOnce(() => new Promise(resolve => { resolveRegistration = resolve }))
    h.lifecycle.start()
    const enabling = h.lifecycle.enable()
    await vi.waitFor(() => expect(resolveRegistration).toBeTypeOf('function'))
    h.session.clear()
    resolveRegistration({ id: '44444444-4444-4444-8444-444444444444' })
    await enabling
    await vi.waitFor(() => expect(h.api.removeDevice).toHaveBeenCalledWith(
      '44444444-4444-4444-8444-444444444444',
      { authorization: 'Bearer token:alice', allowPriorSession: true },
    ))
    expect(h.lifecycle.getSnapshot().actorId).toBeNull()
  })

  it('removes the registration and token when registration resolves after disposal', async () => {
    const h = makeHarness()
    let resolveRegistration
    h.api.registerDevice.mockImplementationOnce(() => new Promise(resolve => { resolveRegistration = resolve }))
    const stop = h.lifecycle.start()
    const enabling = h.lifecycle.enable()
    await vi.waitFor(() => expect(resolveRegistration).toBeTypeOf('function'))

    stop()
    resolveRegistration({ id: '66666666-6666-4666-8666-666666666666' })
    await enabling

    expect(h.api.removeDevice).toHaveBeenCalledWith(
      '66666666-6666-4666-8666-666666666666',
      { authorization: 'Bearer token:alice', allowPriorSession: true },
    )
    expect(h.firebase.deleteToken).toHaveBeenCalledOnce()
    expect(h.firebase.listen).not.toHaveBeenCalled()
  })

  it('owner-cleans a registration response that arrives after an actor switch', async () => {
    const h = makeHarness()
    let resolveRegistration
    h.api.registerDevice.mockImplementationOnce(() => new Promise(resolve => { resolveRegistration = resolve }))
    h.lifecycle.start()
    const enabling = h.lifecycle.enable()
    await vi.waitFor(() => expect(resolveRegistration).toBeTypeOf('function'))

    h.session.change('token:bob')
    resolveRegistration({ id: '55555555-5555-4555-8555-555555555555' })
    await enabling
    await vi.waitFor(() => expect(h.api.removeDevice).toHaveBeenCalledWith(
      '55555555-5555-4555-8555-555555555555',
      { authorization: 'Bearer token:alice', allowPriorSession: true },
    ))

    expect(h.storage.has('tutornet:web-push:device:alice')).toBe(false)
    expect(h.storage.has('tutornet:web-push:device:bob')).toBe(false)
    expect(h.lifecycle.getSnapshot().actorId).toBe('bob')
  })

  it('removes the old registration with its captured bearer on logout and retries cleanup for its owner', async () => {
    const h = makeHarness({ removeFailure: new Error('offline') })
    h.lifecycle.start()
    await h.lifecycle.enable()
    h.session.clear()
    await vi.waitFor(() => expect(h.api.removeDevice).toHaveBeenCalled())

    expect(h.api.removeDevice).toHaveBeenLastCalledWith('11111111-1111-4111-8111-111111111111', { authorization: 'Bearer token:alice', allowPriorSession: true })
    expect(h.lifecycle.getSnapshot()).toMatchObject({ status: 'disabled', actorId: null, deviceId: null })
    h.api.removeDevice.mockImplementation(async () => {})
    h.session.change('token:alice')
    await vi.waitFor(() => expect(h.api.removeDevice).toHaveBeenCalledTimes(2))
    expect(h.api.removeDevice).toHaveBeenLastCalledWith('11111111-1111-4111-8111-111111111111', { authorization: 'Bearer token:alice', allowPriorSession: false, sessionEpoch: 3 })
  })

  it('refreshes the authenticated inbox for foreground and service-worker messages', async () => {
    const h = makeHarness()
    h.lifecycle.start()
    await h.lifecycle.enable()
    const foreground = h.firebase.listen.mock.calls[0][0]
    foreground({ data: { notificationId: 'n1' } })
    const workerMessage = h.serviceWorkerListeners.get('message')
    workerMessage?.({ data: { type: 'TUTORNET_NOTIFICATION' } })

    await vi.waitFor(() => expect(h.inbox.refresh).toHaveBeenCalledTimes(2))
    expect(h.inbox.refresh).toHaveBeenCalledWith('alice')
  })

  it('keeps service-worker inbox synchronization when foreground listener setup fails', async () => {
    const h = makeHarness()
    h.firebase.listen.mockImplementation(() => { throw new Error('foreground messaging unavailable') })
    h.lifecycle.start()
    await h.lifecycle.enable()
    h.serviceWorkerListeners.get('message')({ data: { type: 'TUTORNET_NOTIFICATION' } })
    await vi.waitFor(() => expect(h.inbox.refresh).toHaveBeenCalledWith('alice'))
    expect(h.lifecycle.getSnapshot().status).toBe('enabled')
  })

  it('keeps enabled devices registered on runtime disposal and removes event listeners', async () => {
    const h = makeHarness()
    const stop = h.lifecycle.start()
    await h.lifecycle.enable()
    stop()

    expect(h.api.removeDevice).not.toHaveBeenCalled()
    expect(h.messageListeners.size).toBe(0)
    expect(h.windowListeners.size).toBe(0)
    expect(h.serviceWorkerListeners.size).toBe(0)
  })
})
