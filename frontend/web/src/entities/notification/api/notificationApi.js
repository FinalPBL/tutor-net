import { api } from '@/shared/api'

// Notification Service (NotificationController). The list answers a bare array, newest first.
const NOTIFICATIONS = '/api/v1/notifications'
export const NOTIFICATIONS_PAGE_SIZE = 20

export async function listNotifications({ page = 0, size = NOTIFICATIONS_PAGE_SIZE, signal } = {}) {
  return (await api.get(NOTIFICATIONS, { params: { page, size }, signal })).data
}
export async function getUnreadCount({ signal } = {}) {
  return (await api.get(`${NOTIFICATIONS}/unread-count`, { signal })).data
}
export async function markNotificationRead(id, { signal } = {}) {
  await api.patch(`${NOTIFICATIONS}/${encodeURIComponent(id)}/read`, undefined, { signal })
}
export async function markAllNotificationsRead({ signal } = {}) {
  await api.post(`${NOTIFICATIONS}/read-all`, undefined, { signal })
}
