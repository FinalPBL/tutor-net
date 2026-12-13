const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

const preferenceKey = actorId => `tutornet:web-push:enabled:${actorId}`
const deviceKey = actorId => `tutornet:web-push:device:${actorId}`

async function tokenFingerprint(token) {
  if (!globalThis.crypto?.subtle) throw new Error('Secure browser cryptography is unavailable.')
  const bytes = new TextEncoder().encode(token)
  const digest = await globalThis.crypto.subtle.digest('SHA-256', bytes)
  return [...new Uint8Array(digest)].map(value => value.toString(16).padStart(2, '0')).join('')
}

function readStored(storage, key) {
  try { return storage?.getItem(key) ?? null } catch { return null }
}

function bestEffort(action) {
  try { action(); return true } catch { return false }
}

function parseRecord(storage, actorId) {
  if (!actorId) return null
  try {
    const value = JSON.parse(readStored(storage, deviceKey(actorId)) ?? 'null')
    return value?.actorId === actorId && UUID.test(value.deviceId ?? '') ? value : null
  } catch { return null }
}

function snapshotFor(session, actorForAccess) {
  const access = session.access
  return { access, epoch: session.epoch, actorId: access ? actorForAccess(access) : null }
}

function sameSession(left, right) {
  return left.epoch === right.epoch && left.actorId === right.actorId
}

export function createWebPushLifecycle({
  session,
  actorForAccess,
  readConfig,
  fingerprint = tokenFingerprint,
  firebase,
  api,
  inbox,
  storage = globalThis.localStorage,
  browser = globalThis,
  serviceWorker = browser.navigator?.serviceWorker,
}) {
  const listeners = new Set()
  let state = { status: 'disabled', actorId: null, deviceId: null, error: null }
  let current = snapshotFor(session, actorForAccess)
  let generation = 0
  let active = false
  let sessionUnsubscribe = null
  let messageUnsubscribe = null
  let reconcilePromise = null
  let transition = Promise.resolve()
  const pendingRemovals = new Map()

  const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
  const getSnapshot = () => state
  const publish = next => {
    state = next
    listeners.forEach(listener => listener())
  }
  const isCurrent = (captured, capturedGeneration) => active
    && generation === capturedGeneration
    && sameSession(captured, current)
    && Boolean(session.access)
    && session.epoch === captured.epoch

  function stopMessageListeners() {
    messageUnsubscribe?.()
    messageUnsubscribe = null
  }

  function enabledFor(actorId) {
    return actorId != null && readStored(storage, preferenceKey(actorId)) === 'true'
  }

  function storedDevice(actorId) {
    return pendingRemovals.get(actorId) ?? parseRecord(storage, actorId)
  }

  async function removeRecord(captured, record) {
    if (!record?.deviceId) return
    const authorization = captured.access ? `Bearer ${captured.access}` : null
    try {
      if (!authorization) throw new Error('The previous owner session is unavailable.')
      await api.removeDevice(record.deviceId, { authorization, allowPriorSession: true })
      storage?.removeItem(deviceKey(record.actorId))
      if (pendingRemovals.get(record.actorId)?.deviceId === record.deviceId) pendingRemovals.delete(record.actorId)
    } catch {
      const pending = { ...record, pendingRemoval: true }
      pendingRemovals.set(record.actorId, pending)
      bestEffort(() => storage?.setItem(deviceKey(record.actorId), JSON.stringify(pending)))
    }
  }

  async function cleanupSession(captured) {
    stopMessageListeners()
    const record = storedDevice(captured.actorId)
    await removeRecord(captured, record)
    try { await firebase.deleteToken() } catch { /* Local browser cleanup is best effort. */ }
  }

  function onSessionChange() {
    const previous = current
    const next = snapshotFor(session, actorForAccess)
    if (sameSession(previous, next)) {
      current = next // Refresh may rotate the bearer without changing the authenticated actor.
      return
    }
    generation += 1
    const currentGeneration = generation
    stopMessageListeners()
    current = next
    publish({ status: 'disabled', actorId: next.actorId, deviceId: null, error: null })
    transition = transition.then(() => cleanupSession(previous)).then(() => {
      if (!active || currentGeneration !== generation) return undefined
      return Promise.resolve(reconcilePromise).catch(() => {}).then(async () => {
        if (!active || currentGeneration !== generation) return undefined
        const pending = storedDevice(next.actorId)
        if (pending?.pendingRemoval) await removeRecord(next, pending)
        if (enabledFor(next.actorId) && browser.Notification?.permission === 'granted') return reconcile(false)
        return undefined
      })
    })
  }

  function syncInbox(captured, capturedGeneration) {
    if (!isCurrent(captured, capturedGeneration)) return
    Promise.resolve(inbox.refresh(captured.actorId)).catch(() => {})
  }

  function attachMessageListeners(captured, capturedGeneration) {
    stopMessageListeners()
    const stops = []
    let stopped = false
    const addStop = value => {
      if (value && typeof value.then === 'function') {
        value.then(stop => {
          if (stopped) stop?.()
          else stops.push(stop)
        }).catch(() => {})
      } else if (typeof value === 'function') stops.push(value)
    }
    try { addStop(firebase.listen(() => syncInbox(captured, capturedGeneration))) } catch { /* Worker messages remain a fallback. */ }
    try {
      if (serviceWorker?.addEventListener) {
        const workerMessage = event => {
          if (event.data?.type === 'TUTORNET_NOTIFICATION') syncInbox(captured, capturedGeneration)
        }
        serviceWorker.addEventListener('message', workerMessage)
        stops.push(() => serviceWorker.removeEventListener('message', workerMessage))
      }
    } catch { /* Inbox polling remains authoritative if the worker event listener is unavailable. */ }
    messageUnsubscribe = () => {
      stopped = true
      stops.forEach(stop => { try { stop?.() } catch (error) { return error } })
    }
  }

  async function reconcile(permissionRequest = null) {
    if (reconcilePromise) return reconcilePromise
    const captured = current
    const capturedGeneration = generation
    if (!captured.actorId || !captured.access) {
      publish({ status: 'disabled', actorId: null, deviceId: null, error: null })
      return state
    }
    const config = readConfig()
    if (!config?.vapidKey) {
      publish({ status: 'unavailable', actorId: captured.actorId, deviceId: null, error: 'Web Push is not configured for this deployment.' })
      return state
    }
    publish({ status: 'enabling', actorId: captured.actorId, deviceId: null, error: null })

    let tokenAcquired = false
    let unpersistedDevice = null
    reconcilePromise = (async () => {
      if (!isCurrent(captured, capturedGeneration)) return state
      if (!await firebase.supported()) throw Object.assign(new Error('This browser does not support Web Push.'), { code: 'unsupported' })
      let permission = browser.Notification?.permission ?? 'denied'
      if (permissionRequest) permission = await permissionRequest
      if (permission === 'denied') {
        publish({ status: 'denied', actorId: captured.actorId, deviceId: null, error: null })
        return state
      }
      if (permission !== 'granted') {
        if (permission === 'denied') publish({ status: 'denied', actorId: captured.actorId, deviceId: null, error: null })
        else publish({ status: 'permission-required', actorId: captured.actorId, deviceId: null, error: null })
        return state
      }
      if (!isCurrent(captured, capturedGeneration)) return state
      storage?.setItem(preferenceKey(captured.actorId), 'true')

      const worker = await firebase.registerWorker()
      if (!isCurrent(captured, capturedGeneration)) return state
      const token = await firebase.getToken(config.vapidKey, worker)
      if (!isCurrent(captured, capturedGeneration)) return state
      if (!token) throw new Error('The browser did not provide a Web Push token.')
      tokenAcquired = true
      const tokenHash = await fingerprint(token)
      if (!isCurrent(captured, capturedGeneration)) return state

      const ensureRegistration = async () => {
        let record = storedDevice(captured.actorId)
        if (record?.pendingRemoval) {
          await api.removeDevice(record.deviceId, { authorization: `Bearer ${captured.access}`, allowPriorSession: false, sessionEpoch: captured.epoch })
          storage?.removeItem(deviceKey(captured.actorId))
          pendingRemovals.delete(captured.actorId)
          record = null
        }
        if (!isCurrent(captured, capturedGeneration)) return null
        if (record?.tokenHash === tokenHash) return record.deviceId
        const registration = await api.registerDevice(token, { authorization: `Bearer ${captured.access}`, sessionEpoch: captured.epoch })
        if (!isCurrent(captured, capturedGeneration)) {
          const staleRecord = { actorId: captured.actorId, deviceId: registration.id, tokenHash, pendingRemoval: true }
          bestEffort(() => storage?.setItem(deviceKey(captured.actorId), JSON.stringify(staleRecord)))
          await removeRecord(captured, staleRecord)
          return null
        }
        if (!UUID.test(registration?.id ?? '')) throw new Error('Notifications returned an invalid device ID.')
        unpersistedDevice = { actorId: captured.actorId, deviceId: registration.id, tokenHash, pendingRemoval: true }
        storage?.setItem(deviceKey(captured.actorId), JSON.stringify({ actorId: captured.actorId, deviceId: registration.id, tokenHash }))
        unpersistedDevice = null
        return registration.id
      }
      const deviceId = browser.navigator?.locks?.request
        ? await browser.navigator.locks.request(`tutornet-web-push:${captured.actorId}`, ensureRegistration)
        : await ensureRegistration()
      if (!deviceId) return state
      if (!isCurrent(captured, capturedGeneration)) return state
      publish({ status: 'enabled', actorId: captured.actorId, deviceId, error: null })
      attachMessageListeners(captured, capturedGeneration)
      return state
    })().catch(async error => {
      stopMessageListeners()
      if (unpersistedDevice) await removeRecord(captured, unpersistedDevice)
      if (tokenAcquired) {
        try { await firebase.deleteToken() } catch { /* Failed setup must not retain local messaging state. */ }
      }
      if (isCurrent(captured, capturedGeneration)) {
        const status = error?.code === 'unsupported' ? 'unsupported' : 'error'
        publish({ status, actorId: captured.actorId, deviceId: null, error: error?.message ?? 'Web Push is temporarily unavailable.' })
      }
      return state
    }).finally(() => { reconcilePromise = null })
    return reconcilePromise
  }

  function onOnline() {
    const captured = current
    void transition.then(async () => {
      const pending = storedDevice(captured.actorId)
      if (pending?.pendingRemoval && sameSession(captured, current)) await removeRecord(captured, pending)
      if (sameSession(captured, current) && enabledFor(current.actorId) && browser.Notification?.permission === 'granted') return reconcile(false)
      return undefined
    })
  }

  function start() {
    if (active) return () => stop()
    active = true
    current = snapshotFor(session, actorForAccess)
    sessionUnsubscribe = session.subscribe(onSessionChange)
    browser.addEventListener?.('online', onOnline)
    if (current.actorId && enabledFor(current.actorId) && browser.Notification?.permission === 'granted') void reconcile(false)
    else {
      const optedIn = enabledFor(current.actorId)
      const permission = browser.Notification?.permission
      publish({
        status: optedIn && permission === 'denied' ? 'denied' : optedIn && permission === 'default' ? 'permission-required' : 'disabled',
        actorId: current.actorId,
        deviceId: null,
        error: null,
      })
      const pending = storedDevice(current.actorId)
      if (pending?.pendingRemoval) void removeRecord(current, pending)
      if (optedIn && permission !== 'granted') void cleanupSession(current)
    }
    return () => stop()
  }

  function stop() {
    if (!active) return
    active = false
    generation += 1
    sessionUnsubscribe?.()
    sessionUnsubscribe = null
    browser.removeEventListener?.('online', onOnline)
    stopMessageListeners()
  }

  async function enable() {
    if (!active) start()
    if (!current.actorId || !current.access) {
      publish({ status: 'disabled', actorId: null, deviceId: null, error: 'Sign in before enabling Web Push.' })
      return state
    }
    if (!readConfig()?.vapidKey) {
      publish({ status: 'unavailable', actorId: current.actorId, deviceId: null, error: 'Web Push is not configured for this deployment.' })
      return state
    }
    const permission = browser.Notification?.permission ?? 'denied'
    if (permission === 'denied') {
      publish({ status: 'denied', actorId: current.actorId, deviceId: null, error: null })
      return state
    }
    let permissionRequest = null
    if (permission === 'default') {
      if (typeof browser.Notification?.requestPermission !== 'function') {
        publish({ status: 'unsupported', actorId: current.actorId, deviceId: null, error: 'This browser does not support notification permission.' })
        return state
      }
      try { permissionRequest = browser.Notification.requestPermission() } catch (error) {
        publish({ status: 'error', actorId: current.actorId, deviceId: null, error: error?.message ?? 'Browser permission could not be requested.' })
        return state
      }
    }
    return reconcile(permissionRequest)
  }

  async function disable() {
    const captured = current
    generation += 1
    stopMessageListeners()
    if (captured.actorId) {
      bestEffort(() => storage?.removeItem(preferenceKey(captured.actorId)))
    }
    await cleanupSession(captured)
    if (sameSession(captured, current)) publish({ status: 'disabled', actorId: captured.actorId, deviceId: null, error: null })
    return state
  }

  return { start, stop, enable, disable, subscribe, getSnapshot }
}

export { UUID as WEB_PUSH_UUID }
