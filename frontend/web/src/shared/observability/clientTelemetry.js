const MAX_BATCH_SIZE = 100
const DEFAULT_MAX_QUEUE_SIZE = 200
const MAX_MESSAGE_LENGTH = 1024
const MAX_ACTION_LENGTH = 80
const MAX_METADATA_ENTRIES = 20
const MAX_METADATA_STRING_LENGTH = 256
const SLOW_REQUEST_THRESHOLD_MS = 1000
const DEFAULT_MAX_RETRIES = 2
const DEFAULT_RETRY_DELAY_MS = 250
const DEFAULT_FLUSH_INTERVAL_MS = 5_000
const DEFAULT_MAX_AUTOMATIC_FLUSH_RETRIES = 3
const DEFAULT_MAX_RETRY_AFTER_MS = 30_000
const DEFAULT_MAX_BACKOFF_MS = 60_000
const SAFE_METADATA_KEYS = new Set([
  'code', 'column', 'durationMs', 'kind', 'line', 'method', 'reason', 'source', 'status', 'url',
])
const SAFE_PATH_SEGMENTS = new Set([
  'api', 'v1', 'auth', 'login', 'refresh', 'profiles', 'me', 'opportunities', 'client-logs', 'batch', 'path',
])
const SENSITIVE_ASSIGNMENT = /(?:access[_-]?token|refresh[_-]?token|authorization|cookie|password|secret|api[_-]?key|request[_-]?body|response[_-]?body)\s*[:=]\s*[^\s,;]+/gi

function redactText(value, maxLength = MAX_MESSAGE_LENGTH) {
  return String(value ?? '')
    .replace(SENSITIVE_ASSIGNMENT, '[REDACTED]')
    .replace(/[?&](?:access[_-]?token|refresh[_-]?token|password|secret|api[_-]?key)=[^&#\s]*/gi, match => match.replace(/=.*/, '=[REDACTED]'))
    .slice(0, maxLength)
}

function safeUrl(value) {
  try {
    const parsed = new URL(String(value), globalThis.location?.origin || 'http://localhost')
    const pathname = parsed.pathname.split('/').filter(Boolean).map(segment => {
      let decoded
      try { decoded = decodeURIComponent(segment) } catch { decoded = segment }
      return SAFE_PATH_SEGMENTS.has(decoded.toLowerCase()) ? decoded.toLowerCase() : ':param'
    })
    return `/${pathname.join('/')}`.slice(0, MAX_METADATA_STRING_LENGTH)
  } catch {
    return undefined
  }
}

function safeReason(reason) {
  if (typeof reason === 'string') return 'string'
  if (reason instanceof Error) return 'error'
  if (reason === null) return 'null'
  if (typeof reason === 'object') return 'object'
  return typeof reason
}

function sanitizeMetadata(metadata) {
  if (!metadata || typeof metadata !== 'object') return undefined
  const result = {}
  for (const [key, value] of Object.entries(metadata)) {
    if (Object.keys(result).length >= MAX_METADATA_ENTRIES || !SAFE_METADATA_KEYS.has(key)) continue
    if (key === 'url') {
      const url = safeUrl(value)
      if (url) result[key] = url
      continue
    }
    if (typeof value === 'string') result[key] = redactText(value, MAX_METADATA_STRING_LENGTH)
    else if (typeof value === 'number' && Number.isFinite(value)) result[key] = value
    else if (typeof value === 'boolean') result[key] = value
  }
  return Object.keys(result).length ? result : undefined
}

function sanitizeEvent(input, now) {
  const level = ['debug', 'info', 'warn', 'error'].includes(input?.level) ? input.level : 'error'
  const event = {
    timestamp: input?.timestamp || new Date(now()).toISOString(),
    level,
    message: redactText(input?.message || 'Browser telemetry event'),
  }
  if (input?.action) event.action = redactText(input.action, MAX_ACTION_LENGTH)
  const metadata = sanitizeMetadata(input?.metadata)
  if (metadata) event.metadata = metadata
  return event
}

const wait = milliseconds => milliseconds > 0 ? new Promise(resolve => setTimeout(resolve, milliseconds)) : Promise.resolve()

function responseStatus(error) {
  return error?.response?.status
}

function retryAfterPolicy(error, maxRetryAfterMs, now) {
  if (responseStatus(error) !== 429) return undefined
  const value = error?.response?.headers?.['retry-after'] ?? error?.response?.headers?.get?.('retry-after')
  if (typeof value !== 'string' || !value.trim()) return { valid: false }

  let delayMs
  if (/^\d+$/.test(value.trim())) delayMs = Number(value.trim()) * 1_000
  else {
    const retryAt = Date.parse(value)
    if (Number.isFinite(retryAt)) delayMs = Math.max(0, retryAt - now())
  }
  if (!Number.isFinite(delayMs) || delayMs < 0) return { valid: false }
  return { valid: true, delayMs, exceedsBudget: delayMs > maxRetryAfterMs }
}

export function createClientTelemetry({
  enabled = false,
  sendBatch,
  maxQueueSize = DEFAULT_MAX_QUEUE_SIZE,
  maxRetries = DEFAULT_MAX_RETRIES,
  retryDelayMs = DEFAULT_RETRY_DELAY_MS,
  flushIntervalMs = DEFAULT_FLUSH_INTERVAL_MS,
  maxAutomaticFlushRetries = DEFAULT_MAX_AUTOMATIC_FLUSH_RETRIES,
  maxRetryAfterMs = DEFAULT_MAX_RETRY_AFTER_MS,
  maxBackoffMs = DEFAULT_MAX_BACKOFF_MS,
  now = Date.now,
} = {}) {
  const queue = []
  let flushing = null
  let scheduledFlush = null
  let automaticFlushFailures = 0
  let automaticFlushDisabled = false

  const scheduleFlush = (delayMs = flushIntervalMs) => {
    if (flushIntervalMs <= 0 || scheduledFlush || !queue.length || automaticFlushDisabled) return
    scheduledFlush = setTimeout(() => {
      scheduledFlush = null
      void flush({ automatic: true })
    }, delayMs)
  }

  const enqueue = input => {
    if (!enabled || !input) return false
    if (queue.length >= maxQueueSize) queue.shift()
    queue.push(sanitizeEvent(input, now))
    scheduleFlush()
    return true
  }

  const sendWithRetry = async events => {
    let lastError
    for (let attempt = 0; attempt <= maxRetries; attempt += 1) {
      try {
        await sendBatch({ events })
        return { ok: true }
      } catch (error) {
        lastError = error
        const status = responseStatus(error)
        const retryAfter = retryAfterPolicy(error, maxRetryAfterMs, now)
        if ([401, 403, 404].includes(status) || retryAfter?.exceedsBudget) {
          return { ok: false, error, terminal: true }
        }
        if (attempt < maxRetries) {
          await wait(retryAfter?.delayMs ?? retryDelayMs * (attempt + 1))
        }
      }
    }
    return { ok: false, error: lastError }
  }

  const flush = ({ automatic = false } = {}) => {
    if (!enabled || typeof sendBatch !== 'function' || flushing) return flushing || Promise.resolve()
    if (scheduledFlush) {
      clearTimeout(scheduledFlush)
      scheduledFlush = null
    }
    let nextFlushDelay = flushIntervalMs
    flushing = (async () => {
      while (queue.length) {
        const batch = queue.splice(0, MAX_BATCH_SIZE)
        const result = await sendWithRetry(batch)
        if (!result.ok) {
          const status = responseStatus(result.error)
          const permanentFailure = [401, 403, 404].includes(status)
          automaticFlushFailures += 1
          if (result.terminal || permanentFailure || automaticFlushFailures >= maxAutomaticFlushRetries) {
            automaticFlushDisabled = true
            queue.length = 0
            break
          }
          queue.unshift(...batch)
          while (queue.length > maxQueueSize) queue.shift()
          const retryAfter = retryAfterPolicy(result.error, maxRetryAfterMs, now)
          const backoff = Math.min(maxBackoffMs, flushIntervalMs * (2 ** (automaticFlushFailures - 1)))
          nextFlushDelay = retryAfter?.delayMs ?? backoff
          break
        }
        automaticFlushFailures = 0
        automaticFlushDisabled = false
      }
    })().catch(() => undefined).finally(() => {
      flushing = null
      if (!automatic && !automaticFlushDisabled) automaticFlushFailures = 0
      scheduleFlush(nextFlushDelay)
    })
    return flushing
  }

  return {
    record: enqueue,
    flush,
    size: () => queue.length,
    dispose: () => {
      if (scheduledFlush) clearTimeout(scheduledFlush)
      scheduledFlush = null
    },
    observeRequest: config => {
      if (!enabled || config?.__clientTelemetry) return config
      return { ...config, __clientTelemetryStartedAt: now() }
    },
    observeResponse: (response, finishedAt = now()) => {
      if (!enabled || response?.config?.__clientTelemetry) return
      const startedAt = response?.config?.__clientTelemetryStartedAt
      if (!Number.isFinite(startedAt)) return
      const durationMs = Math.max(0, finishedAt - startedAt)
      if (durationMs >= SLOW_REQUEST_THRESHOLD_MS) enqueue({
        level: 'info', action: 'http.slow', message: 'Slow browser request',
        metadata: { method: response.config.method?.toUpperCase(), url: response.config.url, durationMs },
      })
    },
    observeError: (error, finishedAt = now()) => {
      if (!enabled || error?.config?.__clientTelemetry) return
      const config = error?.config
      const startedAt = config?.__clientTelemetryStartedAt
      enqueue({
        level: 'error', action: 'http.failure', message: 'Browser request failed',
        metadata: {
          kind: error?.response ? 'http' : 'network',
          method: config?.method?.toUpperCase(),
          url: config?.url,
          status: error?.response?.status,
          durationMs: Number.isFinite(startedAt) ? Math.max(0, finishedAt - startedAt) : undefined,
        },
      })
    },
  }
}

export function installGlobalTelemetryHandlers(target, telemetry) {
  if (!target?.addEventListener || !telemetry) return () => {}
  const onError = event => {
    telemetry.record({
      level: 'error', action: 'browser.error', message: 'Unhandled browser error',
      metadata: { source: safeUrl(event?.filename), line: event?.lineno, column: event?.colno },
    })
    void telemetry.flush()
  }
  const onRejection = event => {
    telemetry.record({
      level: 'error', action: 'browser.unhandledrejection', message: 'Unhandled promise rejection',
      metadata: { reason: safeReason(event?.reason) },
    })
    void telemetry.flush()
  }
  target.addEventListener('error', onError)
  target.addEventListener('unhandledrejection', onRejection)
  return () => {
    target.removeEventListener('error', onError)
    target.removeEventListener('unhandledrejection', onRejection)
  }
}

export function observeAxiosRequest(config, telemetry) {
  return telemetry?.observeRequest(config) || config
}

export function observeAxiosResponse(response, telemetry, now) {
  telemetry?.observeResponse(response, now)
  return response
}

export function observeAxiosError(error, telemetry, now) {
  telemetry?.observeError(error, now)
  return error
}

export const CLIENT_TELEMETRY_ENABLED = import.meta.env.VITE_ENABLE_CLIENT_TELEMETRY === 'true'
