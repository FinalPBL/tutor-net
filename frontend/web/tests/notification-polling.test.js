// FIX-27: 3 s polling while visible, backoff after failures, stop when the service is unreachable.
import { expect, test } from 'vitest'
import { NOTIFICATION_MAX_BACKOFF_MS, NOTIFICATION_POLL_MS, notificationPollInterval } from '@/entities/notification/model/notificationQueries'

const serverError = { response: { status: 500 } }
const at = (query, state) => Object.assign(query, { state: { ...query.state, ...state } })

test('3 s while healthy; doubles per consecutive failure up to the cap; back to 3 s after a success', () => {
  expect(NOTIFICATION_POLL_MS).toBe(3000)
  const query = { state: { status: 'success', error: null, errorUpdateCount: 0 } }
  expect(notificationPollInterval(query)).toBe(3000)
  expect(notificationPollInterval(at(query, { status: 'error', error: serverError, errorUpdateCount: 1 }))).toBe(6000)
  expect(notificationPollInterval(at(query, { errorUpdateCount: 2 }))).toBe(12000)
  expect(notificationPollInterval(at(query, { errorUpdateCount: 9 }))).toBe(NOTIFICATION_MAX_BACKOFF_MS)
  expect(notificationPollInterval(at(query, { status: 'success', error: null }))).toBe(3000)
  expect(notificationPollInterval(at(query, { status: 'error', error: serverError, errorUpdateCount: 10 }))).toBe(6000)
})

test('unreachable service: polling stops', () => {
  expect(notificationPollInterval({ state: { status: 'error', error: { response: { status: 503 } }, errorUpdateCount: 1 } })).toBe(false)
  expect(notificationPollInterval({ state: { status: 'error', error: new Error('Network Error'), errorUpdateCount: 1 } })).toBe(false)
})
