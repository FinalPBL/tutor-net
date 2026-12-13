import { clearNotificationDevicePresence, updateNotificationDevicePresence } from '@/entities/notification/api/notificationApi'
import { tokenStore } from '@/shared/api'
import { WEB_PUSH_UUID } from './webPushLifecycle'

export function createDevicePresence({
  session = tokenStore,
  api = { update: updateNotificationDevicePresence, clear: clearNotificationDevicePresence },
  browser = globalThis,
  sessionId = globalThis.crypto?.randomUUID?.(),
  intervalMs = 30_000,
  timers = globalThis,
} = {}) {
  let target = null
  let timer = null
  let sessionUnsubscribe = null
  let queue = Promise.resolve()
  let sequence = 0

  function enqueue(run) {
    queue = queue.then(run, run).catch(() => {})
  }

  function clear(captured) {
    if (!captured) return
    enqueue(() => api.clear(captured.deviceId, sessionId, {
      authorization: `Bearer ${captured.access}`,
      sessionEpoch: captured.epoch,
      allowPriorSession: session.epoch !== captured.epoch,
    }))
  }

  function stop() {
    const previous = target
    target = null
    sequence += 1
    if (timer != null) timers.clearInterval(timer)
    timer = null
    browser.document?.removeEventListener?.('visibilitychange', onVisibilityChange)
    sessionUnsubscribe?.()
    sessionUnsubscribe = null
    clear(previous)
  }

  function sendPresence(captured, requestSequence) {
    if (!captured || target !== captured || requestSequence !== sequence
      || session.epoch !== captured.epoch || session.access !== captured.access
      || browser.document?.visibilityState === 'hidden') return
    enqueue(() => {
      if (target !== captured || requestSequence !== sequence || session.epoch !== captured.epoch) return
      return api.update(captured.deviceId, sessionId, captured.conversationId, { authorization: `Bearer ${captured.access}`, sessionEpoch: captured.epoch })
    })
  }

  function onVisibilityChange() {
    const captured = target
    if (!captured) return
    if (browser.document?.visibilityState === 'hidden') clear(captured)
    else sendPresence(captured, sequence)
  }

  function start(deviceId, conversationId) {
    stop()
    if (!WEB_PUSH_UUID.test(deviceId ?? '') || !WEB_PUSH_UUID.test(conversationId ?? '') || !WEB_PUSH_UUID.test(sessionId ?? '') || !session.access) return stop
    const captured = { deviceId, conversationId, access: session.access, epoch: session.epoch }
    target = captured
    const requestSequence = sequence
    sessionUnsubscribe = session.subscribe(() => {
      if (session.epoch !== captured.epoch || !session.access) stop()
      else captured.access = session.access
    })
    browser.document?.addEventListener?.('visibilitychange', onVisibilityChange)
    sendPresence(captured, requestSequence)
    timer = timers.setInterval(() => sendPresence(captured, requestSequence), intervalMs)
    return stop
  }

  return { start, stop }
}
