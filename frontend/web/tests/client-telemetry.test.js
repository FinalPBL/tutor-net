import { describe, expect, test, vi } from 'vitest'
import {
  createClientTelemetry,
  installGlobalTelemetryHandlers,
  observeAxiosError,
  observeAxiosRequest,
  observeAxiosResponse,
} from '@/shared/observability/clientTelemetry'
import { api, shouldRefreshAfterUnauthorized, tokenStore } from '@/shared/api/client'

const flushPromises = () => new Promise(resolve => queueMicrotask(resolve))

describe('client telemetry', () => {
  test('creates the committed client-log event shape and redacts sensitive data', async () => {
    const sendBatch = vi.fn().mockResolvedValue(undefined)
    const telemetry = createClientTelemetry({ enabled: true, sendBatch })

    telemetry.record({
      level: 'error',
      message: 'Request failed password=super-secret https://example.test/path?access_token=secret',
      action: 'load-profile',
      metadata: {
        method: 'GET',
        url: 'https://example.test/path?email=user@example.test',
        password: 'never-send',
        nested: { unrestricted: 'data' },
      },
    })
    await telemetry.flush()

    const [payload] = sendBatch.mock.calls[0]
    expect(payload.events).toHaveLength(1)
    expect(payload.events[0]).toMatchObject({ level: 'error', action: 'load-profile' })
    expect(payload.events[0].timestamp).toMatch(/Z$/)
    expect(payload.events[0].message).not.toContain('super-secret')
    expect(payload.events[0].message).not.toContain('access_token=secret')
    expect(payload.events[0].metadata).toEqual({ method: 'GET', url: '/path' })
  })

  test('does not use ClientLog 401s for refresh or forced logout', () => {
    expect(shouldRefreshAfterUnauthorized({
      response: { status: 401 },
      config: { __clientTelemetry: true },
    }, { refresh: 'refresh-token' })).toBe(false)
  })

  test('requires a request config before refreshing an unauthorized response', () => {
    expect(shouldRefreshAfterUnauthorized({ response: { status: 401 } }, { refresh: 'refresh-token' })).toBe(false)
  })

  test('refreshes a normal unauthorized request once and retries with the new token', async () => {
    const storage = new Map([['access_token', 'old-access'], ['refresh_token', 'old-refresh']])
    vi.stubGlobal('localStorage', {
      getItem: key => storage.get(key) ?? null,
      setItem: (key, value) => storage.set(key, value),
      removeItem: key => storage.delete(key),
    })
    vi.stubGlobal('window', { location: { href: '/before' } })
    const originalAdapter = api.defaults.adapter
    const refresh = vi.spyOn((await import('axios')).default, 'post').mockResolvedValue({
      data: { accessToken: 'new-access', refreshToken: 'new-refresh' },
    })
    const authorizations = []
    const adapter = vi.fn(async config => {
      authorizations.push(config.headers.Authorization)
      if (!config._retry) throw { config, response: { status: 401 } }
      return { config, status: 200, data: { ok: true }, headers: {} }
    })
    try {
      api.defaults.adapter = adapter
      await expect(api.get('/api/v1/profiles/me')).resolves.toMatchObject({ status: 200, data: { ok: true } })
      expect(refresh).toHaveBeenCalledOnce()
      expect(refresh).toHaveBeenCalledWith(expect.stringContaining('/api/v1/auth/token/refresh'), { refreshToken: 'old-refresh' })
      expect(authorizations).toEqual(['Bearer old-access', 'Bearer new-access'])
      expect(tokenStore.access).toBe('new-access')
      expect(tokenStore.refresh).toBe('new-refresh')
      expect(window.location.href).toBe('/before')
    } finally {
      api.defaults.adapter = originalAdapter
      refresh.mockRestore()
      vi.unstubAllGlobals()
    }
  })

  test('does not refresh again when a retried request is still unauthorized', async () => {
    const storage = new Map([['access_token', 'access'], ['refresh_token', 'refresh']])
    vi.stubGlobal('localStorage', {
      getItem: key => storage.get(key) ?? null,
      setItem: (key, value) => storage.set(key, value),
      removeItem: key => storage.delete(key),
    })
    const originalAdapter = api.defaults.adapter
    const refresh = vi.spyOn((await import('axios')).default, 'post').mockResolvedValue({
      data: { accessToken: 'new-access', refreshToken: 'new-refresh' },
    })
    const adapter = vi.fn(async config => { throw { config, response: { status: 401 } } })
    try {
      api.defaults.adapter = adapter
      await expect(api.get('/api/v1/profiles/me')).rejects.toMatchObject({ response: { status: 401 } })
      expect(refresh).toHaveBeenCalledOnce()
      expect(adapter).toHaveBeenCalledTimes(2)
    } finally {
      api.defaults.adapter = originalAdapter
      refresh.mockRestore()
      vi.unstubAllGlobals()
    }
  })

  test('bounds automatic retry cycles for an always-failing sender', async () => {
    vi.useFakeTimers()
    const sendBatch = vi.fn().mockRejectedValue({ response: { status: 503 } })
    const telemetry = createClientTelemetry({
      enabled: true,
      sendBatch,
      maxRetries: 0,
      maxAutomaticFlushRetries: 2,
      flushIntervalMs: 100,
    })
    telemetry.record({ level: 'error', message: 'will recover safely' })

    await vi.advanceTimersByTimeAsync(100)
    await vi.advanceTimersByTimeAsync(100)
    await vi.advanceTimersByTimeAsync(1_000)

    expect(sendBatch).toHaveBeenCalledTimes(2)
    expect(telemetry.size()).toBe(0)
    telemetry.dispose()
    vi.useRealTimers()
  })

  test.each([401, 403, 404])('does not automatically repeat telemetry after HTTP %s', async status => {
    vi.useFakeTimers()
    const sendBatch = vi.fn().mockRejectedValue({ response: { status } })
    const telemetry = createClientTelemetry({ enabled: true, sendBatch, flushIntervalMs: 100 })
    telemetry.record({ level: 'error', message: `status-${status}` })

    await vi.advanceTimersByTimeAsync(100)
    await vi.advanceTimersByTimeAsync(1_000)

    expect(sendBatch).toHaveBeenCalledOnce()
    expect(telemetry.size()).toBe(0)
    telemetry.dispose()
    vi.useRealTimers()
  })

  test('honors a valid delta-seconds Retry-After without retrying early', async () => {
    vi.useFakeTimers()
    const sendBatch = vi.fn()
      .mockRejectedValueOnce({ response: { status: 429, headers: { 'retry-after': '60' } } })
      .mockResolvedValueOnce(undefined)
    const telemetry = createClientTelemetry({ enabled: true, sendBatch })
    telemetry.record({ level: 'warn', message: 'rate limited' })

    await vi.advanceTimersByTimeAsync(5_000)
    expect(sendBatch).toHaveBeenCalledOnce()
    await vi.advanceTimersByTimeAsync(60_000)
    expect(sendBatch).toHaveBeenCalledOnce()
    expect(telemetry.size()).toBe(0)
    telemetry.dispose()
    vi.useRealTimers()
  })

  test('honors a valid HTTP-date Retry-After without retrying early', async () => {
    vi.useFakeTimers()
    const retryAt = new Date(Math.ceil(Date.now() / 1_000) * 1_000 + 10_000).toUTCString()
    const retryDelay = Date.parse(retryAt) - Date.now()
    const sendBatch = vi.fn()
      .mockRejectedValueOnce({ response: { status: 429, headers: { 'retry-after': retryAt } } })
      .mockResolvedValueOnce(undefined)
    const telemetry = createClientTelemetry({ enabled: true, sendBatch })
    telemetry.record({ level: 'warn', message: 'date rate limited' })

    await vi.advanceTimersByTimeAsync(5_000)
    expect(sendBatch).toHaveBeenCalledOnce()
    await vi.advanceTimersByTimeAsync(retryDelay - 5_000 - 1)
    expect(sendBatch).toHaveBeenCalledOnce()
    await vi.advanceTimersByTimeAsync(1)
    expect(sendBatch).toHaveBeenCalledTimes(2)
    telemetry.dispose()
    vi.useRealTimers()
  })

  test('uses bounded fallback behavior for an invalid Retry-After header', async () => {
    vi.useFakeTimers()
    const sendBatch = vi.fn()
      .mockRejectedValueOnce({ response: { status: 429, headers: { 'retry-after': 'not-a-delay' } } })
      .mockResolvedValueOnce(undefined)
    const telemetry = createClientTelemetry({ enabled: true, sendBatch })
    telemetry.record({ level: 'warn', message: 'invalid rate limit header' })

    await vi.advanceTimersByTimeAsync(5_000)
    expect(sendBatch).toHaveBeenCalledOnce()
    await vi.advanceTimersByTimeAsync(249)
    expect(sendBatch).toHaveBeenCalledOnce()
    await vi.advanceTimersByTimeAsync(1)
    expect(sendBatch).toHaveBeenCalledTimes(2)
    telemetry.dispose()
    vi.useRealTimers()
  })

  test('automatically flushes queued events within the configured bound', async () => {
    vi.useFakeTimers()
    const sendBatch = vi.fn().mockResolvedValue(undefined)
    const telemetry = createClientTelemetry({ enabled: true, sendBatch, flushIntervalMs: 100 })
    telemetry.record({ level: 'info', message: 'scheduled event' })

    await vi.advanceTimersByTimeAsync(100)
    expect(sendBatch).toHaveBeenCalledOnce()
    telemetry.dispose()
    vi.useRealTimers()
  })

  test('bounds queue memory and sends batches of at most 100 events', async () => {
    const sendBatch = vi.fn().mockResolvedValue(undefined)
    const telemetry = createClientTelemetry({ enabled: true, maxQueueSize: 205, sendBatch })

    for (let index = 0; index < 250; index += 1) telemetry.record({ level: 'info', message: `event-${index}` })
    expect(telemetry.size()).toBe(205)

    await telemetry.flush()
    expect(sendBatch).toHaveBeenCalledTimes(3)
    expect(sendBatch.mock.calls.map(([payload]) => payload.events.length)).toEqual([100, 100, 5])
  })

  test('intercepts global errors and rejected promises without exposing raw exception data', async () => {
    const sendBatch = vi.fn().mockResolvedValue(undefined)
    const telemetry = createClientTelemetry({ enabled: true, sendBatch })
    const target = { addEventListener: vi.fn(), removeEventListener: vi.fn() }
    installGlobalTelemetryHandlers(target, telemetry)

    const onError = target.addEventListener.mock.calls.find(([name]) => name === 'error')[1]
    const onRejection = target.addEventListener.mock.calls.find(([name]) => name === 'unhandledrejection')[1]
    onError({ message: 'token=private', filename: 'https://example.test/app.js?secret=x', lineno: 4, colno: 2 })
    onRejection({ reason: 'Error for user@example.test password=private' })
    await telemetry.flush()

    const events = sendBatch.mock.calls.flatMap(([payload]) => payload.events)
    expect(events).toHaveLength(2)
    expect(events.map(event => event.action)).toEqual(['browser.error', 'browser.unhandledrejection'])
    expect(JSON.stringify(events)).not.toContain('private')
    expect(events[1].metadata.reason).toBe('string')
  })

  test('records permitted Axios timing and rejection metadata while skipping telemetry requests', async () => {
    const sendBatch = vi.fn().mockResolvedValue(undefined)
    let clock = 1_000
    const telemetry = createClientTelemetry({ enabled: true, now: () => clock, sendBatch })
    const request = observeAxiosRequest({ url: '/api/v1/profiles/me', method: 'get' }, telemetry, 1_000)
    clock = 2_000
    observeAxiosResponse({ config: request, status: 200 }, telemetry, 2_000)
    observeAxiosError({
      config: { url: '/api/v1/opportunities/student@example.test?email=user@example.test', method: 'post' },
      message: 'network password=hidden',
      response: { status: 503 },
    }, telemetry, 2_000)
    observeAxiosError({ config: { url: '/api/v1/client-logs/batch', __clientTelemetry: true } }, telemetry, 2_000)
    await telemetry.flush()

    expect(sendBatch.mock.calls).toHaveLength(1)
    const events = sendBatch.mock.calls[0][0].events
    expect(events.map(event => event.action)).toEqual(['http.slow', 'http.failure'])
    expect(events[1].metadata).toMatchObject({ status: 503, method: 'POST' })
    expect(JSON.stringify(events)).not.toContain('hidden')
    expect(JSON.stringify(events)).not.toContain('email=user@example.test')
    expect(events[1].metadata.url).toBe('/api/v1/opportunities/:param')
  })

  test('requeues failed in-flight batches without exceeding the queue limit', async () => {
    let rejectBatch
    const sendBatch = vi.fn().mockImplementation(() => new Promise((resolve, reject) => {
      rejectBatch = reject
    }))
    const telemetry = createClientTelemetry({ enabled: true, maxQueueSize: 3, sendBatch, maxRetries: 0 })
    telemetry.record({ level: 'info', message: 'old-1' })
    telemetry.record({ level: 'info', message: 'old-2' })
    const flushing = telemetry.flush()
    telemetry.record({ level: 'info', message: 'new-1' })
    telemetry.record({ level: 'info', message: 'new-2' })
    rejectBatch(new Error('offline'))
    await flushing

    expect(telemetry.size()).toBeLessThanOrEqual(3)
  })

  test('retries failed batches and retains bounded events after final failure', async () => {
    const sendBatch = vi.fn()
      .mockRejectedValueOnce(new Error('offline'))
      .mockRejectedValueOnce(new Error('offline'))
      .mockResolvedValueOnce(undefined)
    const telemetry = createClientTelemetry({ enabled: true, sendBatch, retryDelayMs: 0, maxRetries: 2 })
    telemetry.record({ level: 'warn', message: 'temporary outage' })

    await telemetry.flush()
    expect(sendBatch).toHaveBeenCalledTimes(3)
    expect(telemetry.size()).toBe(0)
  })

  test('is disabled unless explicitly enabled and isolates sender failures', async () => {
    const sendBatch = vi.fn().mockRejectedValue(new Error('must not escape'))
    const telemetry = createClientTelemetry({ sendBatch })
    expect(telemetry.record({ level: 'error', message: 'ignored' })).toBe(false)
    await expect(telemetry.flush()).resolves.toBeUndefined()
    expect(sendBatch).not.toHaveBeenCalled()

    const enabled = createClientTelemetry({ enabled: true, sendBatch, retryDelayMs: 0, maxRetries: 0 })
    enabled.record({ level: 'error', message: 'kept after failure' })
    await enabled.flush()
    expect(enabled.size()).toBe(1)
    await flushPromises()
  })

  test('does not refresh, redirect, or clear session for a telemetry HTTP 401', async () => {
    const originalWindow = globalThis.window
    const originalStorage = globalThis.localStorage
    const originalAdapter = api.defaults.adapter
    const storage = new Map([['access_token', 'access'], ['refresh_token', 'refresh']])
    globalThis.localStorage = {
      getItem: key => storage.get(key) ?? null,
      setItem: (key, value) => storage.set(key, value),
      removeItem: key => storage.delete(key),
    }
    globalThis.window = { location: { href: '/before' } }
    tokenStore.set('access', 'refresh')
    const adapter = vi.fn().mockRejectedValue({
      response: { status: 401 },
      config: { url: '/api/v1/client-logs/batch', __clientTelemetry: true },
    })
    const clear = vi.spyOn(tokenStore, 'clear')
    const refresh = vi.spyOn((await import('axios')).default, 'post')

    try {
      api.defaults.adapter = adapter
      await expect(api.post('/api/v1/client-logs/batch', {}, { __clientTelemetry: true })).rejects.toMatchObject({ response: { status: 401 } })

      expect(refresh).not.toHaveBeenCalled()
      expect(clear).not.toHaveBeenCalled()
      expect(tokenStore.access).toBe('access')
      expect(tokenStore.refresh).toBe('refresh')
      expect(window.location.href).toBe('/before')
    } finally {
      api.defaults.adapter = originalAdapter
      clear.mockRestore()
      refresh.mockRestore()
      globalThis.window = originalWindow
      globalThis.localStorage = originalStorage
    }
  })
})
