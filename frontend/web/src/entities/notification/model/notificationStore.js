import { useSyncExternalStore } from 'react'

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
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getNotifications = () => state
export const useNotifications = () => useSyncExternalStore(subscribe, getNotifications, getNotifications)
export const selectNotifications = (items, userId, unreadOnly = false) => items
  .filter(item => item.recipientUserId === userId && (!unreadOnly || !item.isRead))
  .sort((a, b) => Date.parse(b.createdAt) - Date.parse(a.createdAt) || a.id.localeCompare(b.id))
export const getUnreadNotificationCount = (items, userId) => selectNotifications(items, userId, true).length
function update(next) { state = next; listeners.forEach(listener => listener()) }
export function setNotificationRead(id, userId, isRead = true) {
  if (import.meta.env?.MODE !== 'test') return false
  if (typeof isRead !== 'boolean' || !state.some(item => item.id === id && item.recipientUserId === userId && item.isRead !== isRead)) return false
  update(state.map(item => item.id === id && item.recipientUserId === userId ? { ...item, isRead } : item))
  return true
}
export function markAllNotificationsRead(userId) {
  if (import.meta.env?.MODE !== 'test') return false
  if (!getUnreadNotificationCount(state, userId)) return false
  update(state.map(item => item.recipientUserId === userId && !item.isRead ? { ...item, isRead: true } : item))
  return true
}
export function resetNotifications() { update(initialState()) }
