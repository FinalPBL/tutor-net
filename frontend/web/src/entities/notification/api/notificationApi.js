import { api } from '@/shared/api'

export function toNotification(item) {
  const data = item.data ?? {}
  const mapped = {
    ...item,
    isRead: item.readAt != null,
    remote: true,
  }
  const actorUserId = data.actorUserId ?? data.actorId
  const relatedEntityId = data.relatedEntityId ?? data.entityId ?? data.conversationId
  if (actorUserId) mapped.actorUserId = actorUserId
  if (relatedEntityId) mapped.relatedEntityId = relatedEntityId
  return mapped
}

export async function listNotifications({ page = 0, size = 20, signal } = {}, request = api.get) {
  const { data } = await request('/api/v1/notifications', { params: { page, size }, signal })
  return Array.isArray(data) ? data.map(toNotification) : []
}

export async function getUnreadNotificationCount({ signal } = {}, request = api.get) {
  const { data } = await request('/api/v1/notifications/unread-count', { signal })
  if (!Number.isSafeInteger(data?.count) || data.count < 0) throw new Error('Notifications returned an invalid unread count.')
  return data.count
}

export async function markNotificationRead(id, request = api.patch) {
  await request(`/api/v1/notifications/${encodeURIComponent(id)}/read`)
}

export async function markAllNotificationsRead(request = api.post) {
  await request('/api/v1/notifications/read-all')
}
