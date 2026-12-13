import { useEffect, useSyncExternalStore } from 'react'
import { tokenStore } from '@/shared/api'
import { getUnreadNotificationCount as fetchUnreadCount, listNotifications, markAllNotificationsRead as persistAllRead, markNotificationRead as persistRead } from '@/entities/notification/api/notificationApi'

// Local demo inbox only. References existing accepted application and message fixtures.
// No remote delivery, persistence, or private message previews.
const NOTIFICATION_FIXTURES = [
  { id: 'notification-accepted-a1', type: 'APPLICATION_ACCEPTED', recipientUserId: 'u-1', actorUserId: 'mai-tran', relatedEntityId: 'opportunity-feed-1', createdAt: '2026-11-02T08:00:00+07:00', isRead: false },
  { id: 'notification-message-mai', type: 'NEW_MESSAGE', recipientUserId: 'u-1', actorUserId: 'mai-tran', relatedEntityId: 'conversation-mai', createdAt: '2026-10-30T08:30:00+07:00', isRead: false },
  { id: 'notification-message-lan', type: 'NEW_MESSAGE', recipientUserId: 'u-1', actorUserId: 'lan-pham', relatedEntityId: 'conversation-lan', createdAt: '2026-10-29T15:00:00+07:00', isRead: false },
  { id: 'notification-message-vinh', type: 'NEW_MESSAGE', recipientUserId: 'u-1', actorUserId: 'vinh-tan', relatedEntityId: 'conversation-vinh', createdAt: '2026-10-28T10:00:00+07:00', isRead: true },
]
const initialState = () => import.meta.env?.MODE === 'test' ? NOTIFICATION_FIXTURES.map(item => ({ ...item })) : []
let state = initialState()
const listeners = new Set()
const PAGE_SIZE = 20
let pageState = { nextPage: 1, hasMore: true, hasLoadedPage: false, isLoading: false, isLoadingMore: false, revision: 0 }
let unreadCountState = { actorId: null, count: null, status: 'idle', error: null, generation: 0 }
let activeActor = null
let generation = 0
let controller = null
let unreadController = null
let refreshController = null
let refreshPromise = null
let firstPagePromise = null
let nextPagePromise = null
let unreadCountPromise = null
let unreadRequestSequence = 0
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getNotifications = () => state
export const useNotifications = () => useSyncExternalStore(subscribe, getNotifications, getNotifications)
const subscribePageState = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getNotificationPageState = () => pageState
export const useNotificationPageState = () => useSyncExternalStore(subscribePageState, getNotificationPageState, getNotificationPageState)
const subscribeUnreadCount = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getNotificationUnreadCountState = () => unreadCountState
export const useNotificationUnreadCountState = () => useSyncExternalStore(subscribeUnreadCount, getNotificationUnreadCountState, getNotificationUnreadCountState)
export const selectNotifications = (items, userId, unreadOnly = false) => items
  .filter(item => (!item.recipientUserId || item.recipientUserId === userId) && (!unreadOnly || !item.isRead))
  .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt) || a.id.localeCompare(b.id))
export const getFixtureUnreadNotificationCount = (items, userId) => selectNotifications(items, userId, true).length
function update(next) {
  state = next
  if (import.meta.env?.MODE === 'test') {
    unreadCountState = {
      ...unreadCountState,
      count: getFixtureUnreadNotificationCount(state, unreadCountState.actorId),
      status: 'ready',
    }
  }
  listeners.forEach(listener => listener())
}
function updatePageState(next) { pageState = next; listeners.forEach(listener => listener()) }
function updateUnreadCountState(next) { unreadCountState = next; listeners.forEach(listener => listener()) }
function mergeItems(existing, incoming, { preserveRead = true } = {}) {
  const byId = new Map(existing.map(item => [item.id, item]))
  for (const item of incoming) {
    if (item?.id == null) throw new Error('Notifications returned an invalid notification.')
    const previous = byId.get(item.id)
    byId.set(item.id, previous ? {
      ...item,
      isRead: preserveRead ? previous.isRead : item.isRead,
      readAt: preserveRead ? previous.readAt ?? item.readAt : item.readAt,
    } : item)
  }
  return [...byId.values()]
}
export function mergeRefreshedNotificationPage(existing, incoming) {
  return mergeItems(existing, incoming, { preserveRead: false })
}
export function notificationPageStateAfterRefresh(current, itemCount, size = PAGE_SIZE) {
  return {
    ...current,
    nextPage: current.hasLoadedPage ? 1 : current.nextPage,
    hasMore: current.hasMore || itemCount === size,
    hasLoadedPage: true,
    isLoading: false,
  }
}
export function setNotificationRead(id, userId, isRead = true) {
  if (import.meta.env?.MODE !== 'test') {
    if (typeof isRead !== 'boolean' || !isRead) return false
    if (activeActor !== userId) return false
    const requestGeneration = generation
    return persistRead(id).then(async () => {
      if (requestGeneration !== generation || activeActor !== userId) return false
      update(state.map(item => item.id === id ? { ...item, isRead: true, readAt: new Date().toISOString() } : item))
      await loadRemoteUnreadCount({ actorId: userId, force: true }).catch(() => {})
      return true
    })
  }
  if (typeof isRead !== 'boolean' || !state.some(item => item.id === id && item.recipientUserId === userId && item.isRead !== isRead)) return false
  update(state.map(item => item.id === id && item.recipientUserId === userId ? { ...item, isRead } : item))
  return true
}
export function markAllNotificationsRead(userId) {
  if (import.meta.env?.MODE !== 'test') {
    const actorId = activeActor
    if (actorId !== userId) return false
    const requestGeneration = generation
    return persistAllRead().then(async () => {
      if (requestGeneration !== generation || activeActor !== actorId || actorId !== userId) return false
      update(state.map(item => (!item.recipientUserId || item.recipientUserId === userId) ? { ...item, isRead: true, readAt: item.readAt ?? new Date().toISOString() } : item))
      await loadRemoteUnreadCount({ actorId, force: true }).catch(() => {})
      return true
    })
  }
  if (!getFixtureUnreadNotificationCount(state, userId)) return false
  update(state.map(item => item.recipientUserId === userId && !item.isRead ? { ...item, isRead: true } : item))
  return true
}
export function resetNotifications(actorId = null) {
  generation += 1
  controller?.abort()
  unreadController?.abort()
  refreshController?.abort()
  unreadRequestSequence += 1
  controller = null
  unreadController = null
  refreshController = null
  refreshPromise = null
  firstPagePromise = null
  nextPagePromise = null
  unreadCountPromise = null
  activeActor = actorId
  update(initialState())
  updatePageState({ nextPage: 1, hasMore: true, hasLoadedPage: false, isLoading: false, isLoadingMore: false, revision: pageState.revision + 1 })
  const fixtureMode = import.meta.env?.MODE === 'test'
  updateUnreadCountState({
    actorId,
    count: fixtureMode && actorId != null ? getFixtureUnreadNotificationCount(state, actorId) : null,
    status: fixtureMode ? 'ready' : 'idle',
    error: null,
    generation,
  })
}

// Push payloads are hints only. Re-read the authoritative first page and unread
// aggregate while preserving already loaded older pages and actor/generation fences.
export async function refreshRemoteNotifications({ actorId = activeActor, size = PAGE_SIZE } = {}) {
  if (import.meta.env?.MODE === 'test') return state
  if (!actorId || activeActor !== actorId) return state
  if (refreshPromise) return refreshPromise
  const requestGeneration = generation
  refreshPromise = (async () => {
    await Promise.all([firstPagePromise, nextPagePromise].filter(Boolean).map(promise => promise.catch(() => {})))
    if (requestGeneration !== generation || activeActor !== actorId) return state
    const requestController = new AbortController()
    refreshController = requestController
    try {
      const items = await listNotifications({ page: 0, size, signal: requestController.signal })
      if (requestGeneration !== generation || activeActor !== actorId || requestController.signal.aborted) return state
      update(mergeRefreshedNotificationPage(state, items))
      updatePageState(notificationPageStateAfterRefresh(pageState, items.length, size))
      return state
    } finally {
      if (refreshController === requestController) refreshController = null
    }
  })().finally(() => { if (requestGeneration === generation) refreshPromise = null })
  return refreshPromise
}

export async function refreshNotificationInbox(actorId = activeActor) {
  if (!actorId) return null
  if (activeActor !== actorId) {
    if (import.meta.env?.MODE === 'test') resetNotifications(actorId)
    else await loadRemoteNotifications({ actorId })
  }
  if (activeActor !== actorId) return null
  const requestGeneration = generation
  const results = await Promise.allSettled([
    refreshRemoteNotifications({ actorId }),
    loadRemoteUnreadCount({ actorId, force: true }),
  ])
  if (requestGeneration !== generation || activeActor !== actorId) return null
  const failure = results.find(result => result.status === 'rejected')
  if (failure) throw failure.reason
  return { notifications: results[0].value, unreadCount: results[1].value }
}

export async function loadRemoteNotifications({ actorId = null, size = PAGE_SIZE } = {}) {
  if (import.meta.env?.MODE === 'test') return Promise.resolve(state)
  if (activeActor !== actorId) resetNotifications(actorId)
  if (refreshPromise) await refreshPromise
  if (firstPagePromise) return firstPagePromise
  const requestGeneration = generation
  const requestController = new AbortController()
  controller = requestController
  updatePageState({ ...pageState, isLoading: true })
  firstPagePromise = listNotifications({ page: 0, size, signal: requestController.signal })
    .then(items => {
      if (requestGeneration !== generation || requestController.signal.aborted) return state
      update(mergeItems([], items))
      updatePageState({ nextPage: 1, hasMore: items.length === size, hasLoadedPage: true, isLoading: false, isLoadingMore: false, revision: pageState.revision })
      return state
    })
    .catch(error => {
      if (requestGeneration !== generation || requestController.signal.aborted) return state
      throw error
    })
    .finally(() => {
      if (requestGeneration === generation) {
        firstPagePromise = null
        controller = null
        updatePageState({ ...pageState, isLoading: false })
      }
    })
  return firstPagePromise
}

export async function loadRemoteUnreadCount({ actorId = null, force = false } = {}) {
  if (import.meta.env?.MODE === 'test') {
    if (activeActor !== actorId) resetNotifications(actorId)
    const count = getFixtureUnreadNotificationCount(state, actorId)
    updateUnreadCountState({ actorId, count, status: 'ready', error: null, generation })
    return count
  }
  if (activeActor !== actorId) resetNotifications(actorId)
  if (unreadCountPromise && !force) return unreadCountPromise
  if (force) {
    unreadRequestSequence += 1
    unreadController?.abort()
    unreadCountPromise = null
  }

  const requestGeneration = generation
  const requestSequence = ++unreadRequestSequence
  const requestController = new AbortController()
  unreadController = requestController
  updateUnreadCountState({ actorId, count: null, status: 'loading', error: null, generation: requestGeneration })
  unreadCountPromise = fetchUnreadCount({ signal: requestController.signal })
    .then(count => {
      if (requestGeneration !== generation || requestSequence !== unreadRequestSequence || activeActor !== actorId || requestController.signal.aborted) return null
      updateUnreadCountState({ actorId, count, status: 'ready', error: null, generation: requestGeneration })
      return count
    })
    .catch(error => {
      if (requestGeneration !== generation || requestSequence !== unreadRequestSequence || activeActor !== actorId || requestController.signal.aborted) return null
      updateUnreadCountState({ actorId, count: null, status: 'error', error, generation: requestGeneration })
      throw error
    })
    .finally(() => {
      if (requestSequence === unreadRequestSequence) {
        unreadCountPromise = null
        unreadController = null
      }
    })
  return unreadCountPromise
}

export function useNotificationUnreadCount(actorId) {
  const snapshot = useNotificationUnreadCountState()
  useEffect(() => {
    if (actorId == null || import.meta.env?.MODE === 'test') return
    loadRemoteUnreadCount({ actorId }).catch(() => {})
  }, [actorId, snapshot.generation])

  if (import.meta.env?.MODE === 'test') {
    return { actorId, count: getFixtureUnreadNotificationCount(state, actorId), status: 'ready', error: null, generation: snapshot.generation }
  }
  if (snapshot.actorId !== actorId || snapshot.status === 'idle') {
    return { actorId, count: null, status: 'loading', error: null, generation: snapshot.generation }
  }
  return snapshot
}

export async function loadMoreNotifications({ actorId = activeActor, size = PAGE_SIZE } = {}) {
  if (import.meta.env?.MODE === 'test') return state
  if (refreshPromise) await refreshPromise
  if (activeActor !== actorId) {
    await loadRemoteNotifications({ actorId, size })
    return state
  }
  if (!pageState.hasMore || nextPagePromise || firstPagePromise) return state
  const requestGeneration = generation
  const requestController = new AbortController()
  controller = requestController
  const page = pageState.nextPage
  updatePageState({ ...pageState, isLoadingMore: true })
  nextPagePromise = listNotifications({ page, size, signal: requestController.signal })
    .then(items => {
      if (requestGeneration !== generation || requestController.signal.aborted) return state
      update(mergeItems(state, items))
      updatePageState({ nextPage: page + 1, hasMore: items.length === size, hasLoadedPage: true, isLoading: false, isLoadingMore: false, revision: pageState.revision })
      return state
    })
    .catch(error => {
      if (requestGeneration !== generation || requestController.signal.aborted) return state
      throw error
    })
    .finally(() => {
      if (requestGeneration === generation) {
        nextPagePromise = null
        controller = null
        updatePageState({ ...pageState, isLoadingMore: false })
      }
    })
  return nextPagePromise
}

tokenStore.subscribe(cause => {
  if (cause === 'set' || cause === 'clear' || cause === 'storage') resetNotifications()
})
