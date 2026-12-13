import { afterEach, describe, expect, it } from 'vitest'
import { getNotificationUnreadCountState, getNotifications, mergeRefreshedNotificationPage, notificationPageStateAfterRefresh, refreshNotificationInbox, resetNotifications, selectNotifications } from './notificationStore'

afterEach(() => resetNotifications(null))

describe('push-triggered inbox synchronization', () => {
  it('scopes the initial refresh and unread aggregate to the authenticated actor', async () => {
    const result = await refreshNotificationInbox('u-1')
    expect(result.unreadCount).toBe(3)
    expect(getNotificationUnreadCountState()).toMatchObject({ actorId: 'u-1', count: 3, status: 'ready' })
    expect(getNotifications().every(item => item.recipientUserId === 'u-1')).toBe(true)
  })

  it('does not retain another actor’s inbox when a push sync changes owner', async () => {
    await refreshNotificationInbox('u-1')
    await refreshNotificationInbox('someone-else')
    expect(selectNotifications(getNotifications(), 'someone-else')).toEqual([])
    expect(getNotificationUnreadCountState()).toMatchObject({ actorId: 'someone-else', count: 0, status: 'ready' })
  })

  it('merges authoritative refreshed rows without dropping loaded older pages or stale read state', () => {
    const old = { id: 'old-page-row', isRead: false, createdAt: '2026-01-01T00:00:00Z' }
    const prior = { id: 'first-page-row', isRead: false, createdAt: '2026-02-01T00:00:00Z' }
    const merged = mergeRefreshedNotificationPage([old, prior], [{ ...prior, isRead: true, readAt: '2026-02-02T00:00:00Z' }, { id: 'new-row', isRead: false }])
    expect(merged).toHaveLength(3)
    expect(merged.find(item => item.id === 'old-page-row')).toEqual(old)
    expect(merged.find(item => item.id === 'first-page-row')).toMatchObject({ isRead: true, readAt: '2026-02-02T00:00:00Z' })
    expect(notificationPageStateAfterRefresh({ nextPage: 4, hasLoadedPage: true, hasMore: true, isLoading: true }, 20, 20)).toMatchObject({ nextPage: 1, hasMore: true, isLoading: false })
  })
})
