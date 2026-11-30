import { useInfiniteQuery, useMutation, useQuery } from '@tanstack/react-query'
import { tokenStore } from '@/shared/api'
import { queryClient as appQueryClient } from '@/shared/api/queryClient'
import { getSessionUserId, useSessionUserId } from '@/entities/profile'
import * as notificationApi from '@/entities/notification/api/notificationApi'

// Notification: id, type (OFFER_RECEIVED | OFFER_ACCEPTED | OFFER_REJECTED), title and body written
// by the server, data (the Marketplace event payload: opportunityId, offerId, …), readAt, createdAt.
export const NOTIFICATION_TYPES = Object.freeze({ OFFER_RECEIVED: 'OFFER_RECEIVED', OFFER_ACCEPTED: 'OFFER_ACCEPTED', OFFER_REJECTED: 'OFFER_REJECTED' })
export function normalizeNotification(dto) {
  if (!dto || typeof dto !== 'object' || !dto.id) return null
  const data = dto.data && typeof dto.data === 'object' ? dto.data : {}
  return { id: dto.id, type: dto.type ?? null, title: dto.title ?? '', body: dto.body ?? '', data, opportunityId: data.opportunityId ?? null, isRead: Boolean(dto.readAt), readAt: dto.readAt ?? null, createdAt: dto.createdAt ?? null }
}

export const NOTIFICATION_ROOT = 'notification'
export const notificationKeys = Object.freeze({
  all: [NOTIFICATION_ROOT],
  list: userId => [NOTIFICATION_ROOT, userId, 'list'],
  unread: userId => [NOTIFICATION_ROOT, userId, 'unread-count'],
})

export function bindNotificationSession(queryClient) {
  let subject = getSessionUserId()
  return tokenStore.subscribe(cause => {
    const next = getSessionUserId()
    if (cause === 'storage' && next === subject) return
    subject = next
    queryClient.cancelQueries({ queryKey: notificationKeys.all })
    queryClient.removeQueries({ queryKey: notificationKeys.all })
  })
}

const noClientRetry = (count, error) => count < 2 && !(error?.response?.status >= 400 && error?.response?.status < 500)

export function useNotificationList({ enabled = true } = {}) {
  const userId = useSessionUserId()
  return useInfiniteQuery({
    queryKey: notificationKeys.list(userId),
    enabled: Boolean(userId) && enabled,
    initialPageParam: 0,
    queryFn: async ({ pageParam, signal }) => {
      const data = await notificationApi.listNotifications({ page: pageParam, signal })
      if (!Array.isArray(data)) throw new Error('Unexpected response for /api/v1/notifications')
      return data.map(normalizeNotification).filter(Boolean)
    },
    getNextPageParam: (last, pages) => (last.length === notificationApi.NOTIFICATIONS_PAGE_SIZE ? pages.length : undefined),
    retry: noClientRetry,
  })
}

// Unread badge: refreshed every minute while the page is visible. The header renders on every page
// (also in isolated renders without a provider), so it uses the app's QueryClient explicitly.
export function useUnreadNotificationCount({ enabled = true } = {}) {
  const userId = useSessionUserId()
  const query = useQuery({
    queryKey: notificationKeys.unread(userId),
    enabled: Boolean(userId) && enabled,
    queryFn: async ({ signal }) => Number((await notificationApi.getUnreadCount({ signal }))?.count ?? 0),
    refetchInterval: 60_000,
    retry: noClientRetry,
  }, appQueryClient)
  return query.data ?? 0
}

function refresh(client) {
  const userId = getSessionUserId()
  if (!userId) return
  client.invalidateQueries({ queryKey: notificationKeys.list(userId) })
  client.invalidateQueries({ queryKey: notificationKeys.unread(userId) })
}
// Mark as read only: the API has no "mark as unread".
export function useMarkNotificationRead() {
  return useMutation({ mutationKey: [NOTIFICATION_ROOT, 'read'], retry: false, mutationFn: id => notificationApi.markNotificationRead(id), onSettled: (_r, _e, _v, _c, { client }) => refresh(client) })
}
export function useMarkAllNotificationsRead() {
  return useMutation({ mutationKey: [NOTIFICATION_ROOT, 'read-all'], retry: false, mutationFn: () => notificationApi.markAllNotificationsRead(), onSettled: (_r, _e, _v, _c, { client }) => refresh(client) })
}
