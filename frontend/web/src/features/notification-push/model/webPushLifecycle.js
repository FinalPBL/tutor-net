const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

const preferenceKey = actorId => `tutornet:web-push:enabled:${actorId}`
const deviceKey = actorId => `tutornet:web-push:device:${actorId}`
const cleanupKey = actorId => `tutornet:web-push:cleanup:${actorId}`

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

function parseCleanup(storage, actorId) {
  if (!actorId) return []
  try {
    const value = JSON.parse(readStored(storage, cleanupKey(actorId)) ?? '[]')
    return Array.isArray(value)
      ? value.filter(record => record?.actorId === actorId && UUID.test(record.deviceId ?? ''))
      : []
  } catch { return [] }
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
    const record = parseRecord(storage, actorId)
    return record && !record.pendingRemoval ? record : null
  }

  function rememberRemoval(record) {
    if (!record?.actorId || !record.deviceId) return
    let memory = pendingRemovals.get(record.actorId)
    if (!memory) {
      memory = new Map()
      pendingRemovals.set(record.actorId, memory)
    }
    memory.set(record.deviceId, record)
    const persisted = parseCleanup(storage, record.actorId)
    if (!persisted.some(value => value.deviceId === record.deviceId)) {
      persisted.push(record)
      bestEffort(() => storage?.setItem(cleanupKey(record.actorId), JSON.stringify(persisted)))
    }
  }

  function forgetRemoval(record) {
    const memory = pendingRemovals.get(record.actorId)
    memory?.delete(record.deviceId)
    if (memory?.size === 0) pendingRemovals.delete(record.actorId)
    const persisted = parseCleanup(storage, record.actorId).filter(value => value.deviceId !== record.deviceId)
    if (persisted.length) bestEffort(() => storage?.setItem(cleanupKey(record.actorId), JSON.stringify(persisted)))
    else bestEffort(() => storage?.removeItem(cleanupKey(record.actorId)))
  }

  function allPendingRemovals(actorId) {
    const records = new Map()
    parseCleanup(storage, actorId).forEach(record => records.set(record.deviceId, record))
    pendingRemovals.get(actorId)?.forEach((record, deviceId) => records.set(deviceId, record))
    const active = parseRecord(storage, actorId)
    if (active?.pendingRemoval) records.set(active.deviceId, active)
    return [...records.values()]
  }

  function forgetActive(record) {
    if (parseRecord(storage, record.actorId)?.deviceId === record.deviceId) {
      bestEffort(() => storage?.removeItem(deviceKey(record.actorId)))
    }
  }

  function canRevokeToken(captured) {
    return !active || !current.access || sameSession(captured, current)
  }

  function shouldRevokeDuringReconcile(captured, capturedGeneration) {
    return !active || isCurrent(captured, capturedGeneration)
  }

  async function removeRecord(captured, record, allowPriorSession = true) {
    if (!record?.deviceId) return
    const authorization = captured.access ? `Bearer ${captured.access}` : null
    try {
      if (!authorization) throw new Error('The previous owner session is unavailable.')
      await api.removeDevice(record.deviceId, {
        authorization,
        allowPriorSession,
        ...(allowPriorSession ? {} : { sessionEpoch: captured.epoch }),
      })
      forgetActive(record)
      forgetRemoval(record)
    } catch {
      const pending = { ...record, pendingRemoval: true }
      rememberRemoval(pending)
      forgetActive(record)
    }
  }

  async function cleanupSession(captured) {
    stopMessageListeners()
    const records = allPendingRemovals(captured.actorId)
    const activeRecord = parseRecord(storage, captured.actorId)
    if (activeRecord && !records.some(record => record.deviceId === activeRecord.deviceId)) records.push(activeRecord)
    for (const record of records) await removeRecord(captured, record)
    if (canRevokeToken(captured)) {
      try { await firebase.deleteToken() } catch { /* Local browser cleanup is best effort. */ }
    }
  }

  async function retryPendingRemovals(captured) {
    for (const record of allPendingRemovals(captured.actorId)) {
      await removeRecord(captured, record, false)
    }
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
    const pendingReconcile = reconcilePromise
    transition = transition.then(async () => {
      if (pendingReconcile) await Promise.resolve(pendingReconcile).catch(() => {})
      await cleanupSession(previous)
    }).then(() => {
      if (!active || currentGeneration !== generation) return undefined
      return Promise.resolve(reconcilePromise).catch(() => {}).then(async () => {
        if (!active || currentGeneration !== generation) return undefined
        await retryPendingRemovals(next)
        const pending = parseRecord(storage, next.actorId)
        if (pending?.pendingRemoval) await removeRecord(next, pending, false)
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
    let rotationRecord = null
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
      tokenAcquired = Boolean(token)
      if (!isCurrent(captured, capturedGeneration)) {
        if (tokenAcquired && !active) {
          try { await firebase.deleteToken() } catch { /* Revoke stale, unclaimed browser state best effort. */ }
        }
        return state
      }
      if (!token) throw new Error('The browser did not provide a Web Push token.')
      const tokenHash = await fingerprint(token)
      if (!isCurrent(captured, capturedGeneration)) return state
      await retryPendingRemovals(captured)
      if (!isCurrent(captured, capturedGeneration)) return state

      const ensureRegistration = async () => {
        let record = storedDevice(captured.actorId)
        if (!isCurrent(captured, capturedGeneration)) return null
        if (record?.tokenHash === tokenHash) return record.deviceId
        const registration = await api.registerDevice(token, { authorization: `Bearer ${captured.access}`, sessionEpoch: captured.epoch })
        if (!isCurrent(captured, capturedGeneration)) {
          const staleRecord = { actorId: captured.actorId, deviceId: registration.id, tokenHash, pendingRemoval: true }
          await removeRecord(captured, staleRecord)
          if (!active) {
            try { await firebase.deleteToken() } catch { /* Runtime disposal cleanup is best effort. */ }
          }
          return null
        }
        if (!UUID.test(registration?.id ?? '')) throw new Error('Notifications returned an invalid device ID.')
        rotationRecord = record
        if (record) rememberRemoval(record)
        unpersistedDevice = { actorId: captured.actorId, deviceId: registration.id, tokenHash, pendingRemoval: true }
        try {
          storage?.setItem(deviceKey(captured.actorId), JSON.stringify({ actorId: captured.actorId, deviceId: registration.id, tokenHash }))
        } catch (error) {
          if (record && parseRecord(storage, captured.actorId)?.deviceId === record.deviceId) forgetRemoval(record)
          throw error
        }
        unpersistedDevice = null
        if (record) await removeRecord(captured, record, false)
        rotationRecord = null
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
      if (rotationRecord && parseRecord(storage, rotationRecord.actorId)?.deviceId === rotationRecord.deviceId) {
        forgetRemoval(rotationRecord)
      }
      if (unpersistedDevice) await removeRecord(captured, unpersistedDevice)
      if (tokenAcquired && shouldRevokeDuringReconcile(captured, capturedGeneration)) {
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
      if (sameSession(captured, current)) await retryPendingRemovals(captured)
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
      if (optedIn && permission !== 'granted') void cleanupSession(current)
      else void retryPendingRemovals(current)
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
    const pendingReconcile = reconcilePromise
    if (pendingReconcile) await Promise.resolve(pendingReconcile).catch(() => {})
    await cleanupSession(captured)
    if (sameSession(captured, current)) publish({ status: 'disabled', actorId: captured.actorId, deviceId: null, error: null })
    return state
  }

  return { start, stop, enable, disable, subscribe, getSnapshot }
}

export { UUID as WEB_PUSH_UUID }
