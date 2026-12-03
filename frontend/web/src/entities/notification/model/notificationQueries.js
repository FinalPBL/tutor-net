import { useInfiniteQuery, useMutation, useQuery } from '@tanstack/react-query'
import { tokenStore } from '@/shared/api'
import { queryClient as appQueryClient } from '@/shared/api/queryClient'
import { getSessionUserId, useSessionUserId } from '@/entities/profile'
import * as notificationApi from '@/entities/notification/api/notificationApi'

// Notification: id, type (OFFER_RECEIVED | OFFER_ACCEPTED | OFFER_REJECTED), title and body written
// by the server, data (the Marketplace event payload: opportunityId, offerId, …), readAt, createdAt.
export const NOTIFICATION_TYPES = Object.freeze({ OFFER_RECEIVED: 'OFFER_RECEIVED', OFFER_ACCEPTED: 'OFFER_ACCEPTED', OFFER_REJECTED: 'OFFER_REJECTED', NEW_MESSAGE: 'NEW_MESSAGE' })
export function normalizeNotification(dto) {
  if (!dto || typeof dto !== 'object' || !dto.id) return null
  const data = dto.data && typeof dto.data === 'object' ? dto.data : {}
  return { id: dto.id, type: dto.type ?? null, title: dto.title ?? '', body: dto.body ?? '', data, opportunityId: data.opportunityId ?? null, conversationId: data.conversationId ?? null, isRead: Boolean(dto.readAt), readAt: dto.readAt ?? null, createdAt: dto.createdAt ?? null }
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
    if ((cause === 'storage' || cause === 'rotate') && next === subject) return
    subject = next
    queryClient.cancelQueries({ queryKey: notificationKeys.all })
    queryClient.removeQueries({ queryKey: notificationKeys.all })
  })
}

// The Notification service is not reachable (not deployed, down, not routed, or still rejecting
// Identity tokens where the BE-027 fix is not deployed): the UI says so and stops asking.
export const isNotificationUnavailable = error => !error?.response || [401, 404, 502, 503, 504].includes(error.response.status)
const noClientRetry = (count, error) => count < 2 && !isNotificationUnavailable(error) && !(error?.response?.status >= 400 && error?.response?.status < 500)

// Auto-refresh (no push channel in the Backend), FIX-27: list and badge are read again every
// NOTIFICATION_POLL_MS while the tab is visible; hidden tabs do not poll, and coming back reads at
// once (refetch on focus/visibility, data stale by then). One shared cache entry per query and
// TanStack's in-flight dedupe mean no duplicate or overlapping requests. After failures the
// interval backs off (×2 per consecutive failure, up to NOTIFICATION_MAX_BACKOFF_MS) and returns
// to normal on the next success. Polling stops once the service is known to be unreachable.
export const NOTIFICATION_POLL_MS = 3_000
export const NOTIFICATION_MAX_BACKOFF_MS = 60_000
const successBaseline = new WeakMap() // query -> errorUpdateCount at its last success
export function notificationPollInterval(query) {
  const { status, error, errorUpdateCount } = query.state
  if (status !== 'error') { successBaseline.set(query, errorUpdateCount); return NOTIFICATION_POLL_MS }
  if (isNotificationUnavailable(error)) return false
  const failures = Math.max(1, errorUpdateCount - (successBaseline.get(query) ?? 0))
  return Math.min(NOTIFICATION_POLL_MS * 2 ** failures, NOTIFICATION_MAX_BACKOFF_MS)
}
const POLLING = Object.freeze({
  refetchInterval: notificationPollInterval,
  refetchIntervalInBackground: false,
  refetchOnWindowFocus: true,
  staleTime: NOTIFICATION_POLL_MS - 1_000,
  retry: noClientRetry,
})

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
    ...POLLING,
  })
}

// Unread badge: same polling as the list (see POLLING). The header renders on every page
// (also in isolated renders without a provider), so it uses the app's QueryClient explicitly.
export function useUnreadNotificationCount({ enabled = true } = {}) {
  const userId = useSessionUserId()
  const query = useQuery({
    queryKey: notificationKeys.unread(userId),
    enabled: Boolean(userId) && enabled,
    queryFn: async ({ signal }) => Number((await notificationApi.getUnreadCount({ signal }))?.count ?? 0),
    ...POLLING,
  }, appQueryClient)
  return query.data ?? 0
}

function refresh(client) {
  const userId = getSessionUserId()
  if (!userId) return
  client.invalidateQueries({ queryKey: notificationKeys.list(userId) })
  client.invalidateQueries({ queryKey: notificationKeys.unread(userId) })
}
// Read state changes at once (list and badge); a poll in flight is cancelled so it cannot bring the
// old state back, a failure restores it, and both are read again when the request settles.
async function markLocally(client, isTarget) {
  const userId = getSessionUserId()
  if (!userId) return {}
  const list = notificationKeys.list(userId), unread = notificationKeys.unread(userId)
  await Promise.all([client.cancelQueries({ queryKey: list }), client.cancelQueries({ queryKey: unread })])
  const saved = { list: client.getQueryData(list), unread: client.getQueryData(unread) }
  let marked = 0
  client.setQueryData(list, data => data && ({ ...data, pages: data.pages.map(page => page.map(item => {
    if (item.isRead || !isTarget(item)) return item
    marked++
    return { ...item, isRead: true, readAt: new Date().toISOString() }
  })) }))
  client.setQueryData(unread, count => (typeof count === 'number' ? (isTarget(null) ? 0 : Math.max(0, count - marked)) : count))
  return { keys: { list, unread }, saved }
}
function restore(client, context) {
  if (!context?.keys) return
  client.setQueryData(context.keys.list, context.saved.list)
  client.setQueryData(context.keys.unread, context.saved.unread)
}
// Mark as read only: the API has no "mark as unread".
export function useMarkNotificationRead() {
  return useMutation({
    mutationKey: [NOTIFICATION_ROOT, 'read'], retry: false, mutationFn: id => notificationApi.markNotificationRead(id),
    onMutate: (id, { client }) => markLocally(client, item => item?.id === id),
    onError: (_e, _v, context, { client }) => restore(client, context),
    onSettled: (_r, _e, _v, _c, { client }) => refresh(client),
  })
}
export function useMarkAllNotificationsRead() {
  return useMutation({
    mutationKey: [NOTIFICATION_ROOT, 'read-all'], retry: false, mutationFn: () => notificationApi.markAllNotificationsRead(),
    onMutate: (_v, { client }) => markLocally(client, () => true),
    onError: (_e, _v, context, { client }) => restore(client, context),
    onSettled: (_r, _e, _v, _c, { client }) => refresh(client),
  })
}
