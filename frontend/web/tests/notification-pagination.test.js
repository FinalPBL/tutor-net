import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'

const apiMock = vi.hoisted(() => ({ listNotifications: vi.fn(), getUnreadNotificationCount: vi.fn(), markNotificationRead: vi.fn(), markAllNotificationsRead: vi.fn() }))
vi.mock('@/entities/notification/api/notificationApi', () => apiMock)

import { getNotificationPageState, getNotificationUnreadCountState, getNotifications, loadMoreNotifications, loadRemoteNotifications, loadRemoteUnreadCount, markAllNotificationsRead, resetNotifications, selectNotifications, setNotificationRead } from '@/entities/notification/model/notificationStore'

afterEach(() => {
  resetNotifications()
  vi.unstubAllEnvs()
  vi.clearAllMocks()
})

describe('notification page continuation', () => {
  beforeEach(() => {
    vi.stubEnv('MODE', 'development')
    resetNotifications()
  })

  test('appends unique pages, preserves an existing read flag, and stops on a short page', async () => {
    const first = [{ id: 'n-1', isRead: false }, { id: 'n-2', isRead: false }]
    apiMock.listNotifications
      .mockResolvedValueOnce(first)
      .mockResolvedValueOnce([{ id: 'n-2', isRead: false }, { id: 'n-3', isRead: false }])
      .mockResolvedValueOnce([{ id: 'n-4', isRead: false }])

    await loadRemoteNotifications({ actorId: 'actor-a', size: 2 })
    apiMock.markNotificationRead.mockResolvedValue()
    await setNotificationRead('n-1', 'actor-a')
    await loadMoreNotifications({ actorId: 'actor-a', size: 2 })

    expect(getNotifications().map(({ id }) => id)).toEqual(['n-1', 'n-2', 'n-3'])
    expect(getNotifications()[0].isRead).toBe(true)
    expect(getNotificationPageState()).toMatchObject({ nextPage: 2, hasMore: true, hasLoadedPage: true })

    await loadMoreNotifications({ actorId: 'actor-a', size: 2 })
    expect(getNotifications().map(({ id }) => id)).toEqual(['n-1', 'n-2', 'n-3', 'n-4'])
    expect(getNotificationPageState().hasMore).toBe(false)
    expect(apiMock.listNotifications.mock.calls.map(([options]) => options.page)).toEqual([0, 1, 2])
  })

  test('switching client-side All and Unread filters preserves already-loaded pages', async () => {
    const rows = [
      { id: 'n-1', recipientUserId: 'actor-a', isRead: false },
      { id: 'n-2', recipientUserId: 'actor-a', isRead: true },
      { id: 'n-3', recipientUserId: 'actor-a', isRead: false },
      { id: 'n-4', recipientUserId: 'actor-a', isRead: true },
    ]
    apiMock.listNotifications.mockResolvedValueOnce(rows.slice(0, 2)).mockResolvedValueOnce(rows.slice(2))

    await loadRemoteNotifications({ actorId: 'actor-a', size: 2 })
    await loadMoreNotifications({ actorId: 'actor-a', size: 2 })
    const loadedRows = getNotifications()
    const loadedPageState = getNotificationPageState()

    expect(selectNotifications(loadedRows, 'actor-a', true).map(({ id }) => id)).toEqual(['n-1', 'n-3'])
    expect(selectNotifications(loadedRows, 'actor-a', false)).toHaveLength(4)
    expect(getNotifications()).toBe(loadedRows)
    expect(getNotificationPageState()).toBe(loadedPageState)
    expect(apiMock.listNotifications).toHaveBeenCalledTimes(2)
  })

  test('uses the actor-scoped unread aggregate and clears it on actor reset', async () => {
    apiMock.listNotifications.mockResolvedValueOnce([{ id: 'n-1', isRead: false }])
    apiMock.getUnreadNotificationCount.mockResolvedValueOnce(37).mockResolvedValueOnce(2)

    await loadRemoteNotifications({ actorId: 'actor-a', size: 20 })
    await loadRemoteUnreadCount({ actorId: 'actor-a' })
    expect(getNotifications()).toHaveLength(1)
    expect(getNotificationUnreadCountState()).toMatchObject({ actorId: 'actor-a', count: 37, status: 'ready' })

    resetNotifications('actor-b')
    expect(getNotificationUnreadCountState()).toMatchObject({ actorId: 'actor-b', count: null })
    await loadRemoteUnreadCount({ actorId: 'actor-b' })
    expect(getNotificationUnreadCountState()).toMatchObject({ actorId: 'actor-b', count: 2, status: 'ready' })
    expect(apiMock.getUnreadNotificationCount).toHaveBeenCalledTimes(2)
  })

  test('keeps unread aggregate failures visible and clears them on actor reset', async () => {
    const countError = new Error('count endpoint unavailable')
    apiMock.getUnreadNotificationCount.mockRejectedValueOnce(countError)

    await expect(loadRemoteUnreadCount({ actorId: 'actor-a' })).rejects.toBe(countError)
    expect(getNotificationUnreadCountState()).toMatchObject({ actorId: 'actor-a', count: null, status: 'error', error: countError })

    resetNotifications('actor-b')
    expect(getNotificationUnreadCountState()).toMatchObject({ actorId: 'actor-b', count: null, status: 'idle', error: null })
  })

  test('resets and aborts prior actor data before fetching the new actor', async () => {
    let oldSignal
    apiMock.listNotifications
      .mockImplementationOnce(({ signal }) => {
        oldSignal = signal
        return new Promise((resolve, reject) => signal.addEventListener('abort', () => reject(new Error('aborted'))))
      })
      .mockResolvedValueOnce([{ id: 'b-1', isRead: false }])

    const oldActorLoad = loadRemoteNotifications({ actorId: 'actor-a', size: 2 }).catch(() => {})
    await loadRemoteNotifications({ actorId: 'actor-b', size: 2 })
    await oldActorLoad

    expect(getNotifications().map(({ id }) => id)).toEqual(['b-1'])
    expect(oldSignal.aborted).toBe(true)
    expect(apiMock.listNotifications.mock.calls[1][0].page).toBe(0)
  })

  test('suppresses an aborted old-actor failure but propagates the current actor failure', async () => {
    let oldSignal
    const currentError = new Error('current actor failed')
    apiMock.listNotifications
      .mockImplementationOnce(({ signal }) => {
        oldSignal = signal
        return new Promise((resolve, reject) => signal.addEventListener('abort', () => reject(new Error('old actor aborted'))))
      })
      .mockRejectedValueOnce(currentError)

    const oldActorLoad = loadRemoteNotifications({ actorId: 'actor-a', size: 2 })
    const currentActorLoad = loadRemoteNotifications({ actorId: 'actor-b', size: 2 })

    await expect(oldActorLoad).resolves.toEqual([])
    await expect(currentActorLoad).rejects.toBe(currentError)
    expect(oldSignal.aborted).toBe(true)
    expect(getNotifications()).toEqual([])
    expect(getNotificationPageState()).toMatchObject({ hasLoadedPage: false, isLoading: false })
  })

  test('does not let an old mark-all response mutate the new actor inbox', async () => {
    let resolveActorAMarkAll
    apiMock.listNotifications.mockResolvedValueOnce([{ id: 'a-1', isRead: false }]).mockResolvedValueOnce([{ id: 'b-1', isRead: false }])
    apiMock.getUnreadNotificationCount.mockResolvedValueOnce(8)
    apiMock.markAllNotificationsRead.mockImplementationOnce(() => new Promise(resolve => { resolveActorAMarkAll = resolve }))

    await loadRemoteNotifications({ actorId: 'actor-a' })
    const actorAMarkAll = markAllNotificationsRead('actor-a')
    resetNotifications('actor-b')
    await loadRemoteNotifications({ actorId: 'actor-b' })
    await loadRemoteUnreadCount({ actorId: 'actor-b' })
    const actorBRows = getNotifications()
    const actorBUnread = getNotificationUnreadCountState()

    resolveActorAMarkAll()
    await expect(actorAMarkAll).resolves.toBe(false)
    expect(getNotifications()).toBe(actorBRows)
    expect(getNotifications()).toEqual([{ id: 'b-1', isRead: false }])
    expect(getNotificationUnreadCountState()).toBe(actorBUnread)
    expect(getNotificationUnreadCountState().count).toBe(8)
  })
})
