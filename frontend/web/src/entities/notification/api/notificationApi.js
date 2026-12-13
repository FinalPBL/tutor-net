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

function ownerRequest(authorization, { sessionEpoch, allowPriorSession = false } = {}) {
  if (!authorization) return {}
  const config = { headers: { Authorization: authorization }, __preserveAuthorization: true }
  if (allowPriorSession) config.__skipSessionRefresh = true
  else if (Number.isSafeInteger(sessionEpoch)) config.__expectedSessionEpoch = sessionEpoch
  return config
}

export async function registerNotificationDevice(token, { authorization, sessionEpoch } = {}) {
  const { data } = await api.post('/api/v1/notifications/devices', { token, platform: 'WEB' }, ownerRequest(authorization, { sessionEpoch }))
  if (!/^[0-9a-f]{8}-[0-9a-f]{4}-[1-8][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(data?.id ?? '')) {
    throw new Error('Notifications returned an invalid device ID.')
  }
  return data
}

export async function removeNotificationDevice(id, { authorization, sessionEpoch, allowPriorSession = true } = {}) {
  try {
    await api.delete(`/api/v1/notifications/devices/${encodeURIComponent(id)}`, ownerRequest(authorization, { sessionEpoch, allowPriorSession }))
  } catch (error) {
    if (error?.response?.status !== 404) throw error
  }
}

export async function updateNotificationDevicePresence(deviceId, sessionId, activeConversationId, { authorization, sessionEpoch } = {}) {
  await api.put(`/api/v1/notifications/devices/${encodeURIComponent(deviceId)}/presence/${encodeURIComponent(sessionId)}`, { activeConversationId }, ownerRequest(authorization, { sessionEpoch }))
}

export async function clearNotificationDevicePresence(deviceId, sessionId, { authorization, sessionEpoch, allowPriorSession = false } = {}) {
  try {
    await api.delete(`/api/v1/notifications/devices/${encodeURIComponent(deviceId)}/presence/${encodeURIComponent(sessionId)}`, ownerRequest(authorization, { sessionEpoch, allowPriorSession }))
  } catch (error) {
    if (error?.response?.status !== 404) throw error
  }
}
