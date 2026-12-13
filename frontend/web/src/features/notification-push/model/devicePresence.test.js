import { afterEach, describe, expect, it, vi } from 'vitest'
import { createDevicePresence } from './devicePresence'

const deviceId = '11111111-1111-4111-8111-111111111111'
const conversationId = '22222222-2222-4222-8222-222222222222'
const sessionId = '33333333-3333-4333-8333-333333333333'

function setup() {
  const listeners = new Map()
  const sessionListeners = new Set()
  const intervals = new Map()
  const session = {
    access: 'alice-token', epoch: 1,
    subscribe(listener) { sessionListeners.add(listener); return () => sessionListeners.delete(listener) },
    change() { this.access = 'bob-token'; this.epoch += 1; sessionListeners.forEach(listener => listener('set')) },
  }
  const browser = {
    document: {
      visibilityState: 'visible',
      addEventListener: vi.fn((name, listener) => listeners.set(name, listener)),
      removeEventListener: vi.fn(name => listeners.delete(name)),
    },
  }
  const api = { update: vi.fn(async () => {}), clear: vi.fn(async () => {}) }
  const timers = {
    setInterval: vi.fn(callback => { intervals.set(1, callback); return 1 }),
    clearInterval: vi.fn(id => intervals.delete(id)),
  }
  const presence = createDevicePresence({ session, api, browser, sessionId, timers })
  return { presence, session, browser, api, listeners, intervals, timers }
}

afterEach(() => vi.useRealTimers())

describe('per-device conversation presence', () => {
  it('sends authenticated active-conversation heartbeats and clears on hidden, stop and session change', async () => {
    const h = setup()
    const stop = h.presence.start(deviceId, conversationId)
    await vi.waitFor(() => expect(h.api.update).toHaveBeenCalledOnce())
    expect(h.api.update).toHaveBeenCalledWith(deviceId, sessionId, conversationId, { authorization: 'Bearer alice-token', sessionEpoch: 1 })

    h.browser.document.visibilityState = 'hidden'
    h.listeners.get('visibilitychange')()
    await vi.waitFor(() => expect(h.api.clear).toHaveBeenCalledOnce())
    h.browser.document.visibilityState = 'visible'
    h.listeners.get('visibilitychange')()
    await vi.waitFor(() => expect(h.api.update).toHaveBeenCalledTimes(2))

    h.session.change()
    await vi.waitFor(() => expect(h.api.clear).toHaveBeenCalledTimes(2))
    expect(h.api.clear).toHaveBeenLastCalledWith(deviceId, sessionId, { authorization: 'Bearer alice-token', sessionEpoch: 1, allowPriorSession: true })
    stop()
    expect(h.intervals.size).toBe(0)
  })

  it('refreshes no faster than the backend heartbeat bound and ignores invalid IDs', async () => {
    const h = setup()
    h.presence.start('not-a-device', conversationId)
    expect(h.api.update).not.toHaveBeenCalled()
    expect(h.timers.setInterval).not.toHaveBeenCalled()

    h.presence.start(deviceId, conversationId)
    expect(h.timers.setInterval).toHaveBeenCalledWith(expect.any(Function), 30_000)
  })
})
