import { useSyncExternalStore } from 'react'
import { listNotifications, markAllNotificationsRead as persistAllRead, markNotificationRead as persistRead } from '@/entities/notification/api/notificationApi'

const initialState = () => []
let state = initialState()
const listeners = new Set()
let loadPromise = null
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getNotifications = () => state
export const useNotifications = () => useSyncExternalStore(subscribe, getNotifications, getNotifications)
export const selectNotifications = (items, userId, unreadOnly = false) => items
  .filter(item => (!item.recipientUserId || item.recipientUserId === userId) && (!unreadOnly || !item.isRead))
  .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt) || a.id.localeCompare(b.id))
export const getUnreadNotificationCount = (items, userId) => selectNotifications(items, userId, true).length
function update(next) { state = next; listeners.forEach(listener => listener()) }
export function setNotificationRead(id, userId, isRead = true) {
  if (typeof isRead !== 'boolean' || !isRead || !state.some(item => item.id === id && (!item.recipientUserId || item.recipientUserId === userId) && !item.isRead)) return false
  return persistRead(id).then(() => {
    update(state.map(item => item.id === id ? { ...item, isRead: true, readAt: new Date().toISOString() } : item))
    return true
  })
}
export function markAllNotificationsRead(userId) {
  if (!getUnreadNotificationCount(state, userId)) return false
  return persistAllRead().then(() => {
    update(state.map(item => (!item.recipientUserId || item.recipientUserId === userId) ? { ...item, isRead: true, readAt: item.readAt ?? new Date().toISOString() } : item))
    return true
  })
}
export function resetNotifications() { update(initialState()) }

export function loadRemoteNotifications() {
  if (!loadPromise) {
    loadPromise = listNotifications()
      .then(items => { update(items); return items })
      .finally(() => { loadPromise = null })
  }
  return loadPromise
}
