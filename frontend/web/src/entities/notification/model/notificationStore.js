import { useSyncExternalStore } from 'react'
import { tokenStore } from '@/shared/api'
import { listNotifications, markAllNotificationsRead as persistAllRead, markNotificationRead as persistRead } from '@/entities/notification/api/notificationApi'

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
let activeActor = null
let generation = 0
let controller = null
let firstPagePromise = null
let nextPagePromise = null
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getNotifications = () => state
export const useNotifications = () => useSyncExternalStore(subscribe, getNotifications, getNotifications)
const subscribePageState = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getNotificationPageState = () => pageState
export const useNotificationPageState = () => useSyncExternalStore(subscribePageState, getNotificationPageState, getNotificationPageState)
export const selectNotifications = (items, userId, unreadOnly = false) => items
  .filter(item => (!item.recipientUserId || item.recipientUserId === userId) && (!unreadOnly || !item.isRead))
  .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt) || a.id.localeCompare(b.id))
export const getUnreadNotificationCount = (items, userId) => selectNotifications(items, userId, true).length
function update(next) { state = next; listeners.forEach(listener => listener()) }
function updatePageState(next) { pageState = next; listeners.forEach(listener => listener()) }
function mergeItems(existing, incoming) {
  const byId = new Map(existing.map(item => [item.id, item]))
  for (const item of incoming) {
    if (item?.id == null) throw new Error('Notifications returned an invalid notification.')
    const previous = byId.get(item.id)
    byId.set(item.id, previous ? { ...item, isRead: previous.isRead, readAt: previous.readAt ?? item.readAt } : item)
  }
  return [...byId.values()]
}
export function setNotificationRead(id, userId, isRead = true) {
  if (import.meta.env?.MODE !== 'test') {
    if (typeof isRead !== 'boolean' || !isRead) return false
    return persistRead(id).then(() => {
      update(state.map(item => item.id === id ? { ...item, isRead: true, readAt: new Date().toISOString() } : item))
      return true
    })
  }
  if (typeof isRead !== 'boolean' || !state.some(item => item.id === id && item.recipientUserId === userId && item.isRead !== isRead)) return false
  update(state.map(item => item.id === id && item.recipientUserId === userId ? { ...item, isRead } : item))
  return true
}
export function markAllNotificationsRead(userId) {
  if (import.meta.env?.MODE !== 'test') {
    return persistAllRead().then(() => {
      update(state.map(item => (!item.recipientUserId || item.recipientUserId === userId) ? { ...item, isRead: true, readAt: item.readAt ?? new Date().toISOString() } : item))
      return true
    })
  }
  if (!getUnreadNotificationCount(state, userId)) return false
  update(state.map(item => item.recipientUserId === userId && !item.isRead ? { ...item, isRead: true } : item))
  return true
}
export function resetNotifications(actorId = null) {
  generation += 1
  controller?.abort()
  controller = null
  firstPagePromise = null
  nextPagePromise = null
  activeActor = actorId
  update(initialState())
  updatePageState({ nextPage: 1, hasMore: true, hasLoadedPage: false, isLoading: false, isLoadingMore: false, revision: pageState.revision + 1 })
}

export async function loadRemoteNotifications({ actorId = null, size = PAGE_SIZE } = {}) {
  if (import.meta.env?.MODE === 'test') return Promise.resolve(state)
  if (activeActor !== actorId) resetNotifications(actorId)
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

export async function loadMoreNotifications({ actorId = activeActor, size = PAGE_SIZE } = {}) {
  if (import.meta.env?.MODE === 'test') return state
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
