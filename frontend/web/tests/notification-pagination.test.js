import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'

const apiMock = vi.hoisted(() => ({ listNotifications: vi.fn(), markNotificationRead: vi.fn(), markAllNotificationsRead: vi.fn() }))
vi.mock('@/entities/notification/api/notificationApi', () => apiMock)

import { getNotificationPageState, getNotifications, loadMoreNotifications, loadRemoteNotifications, resetNotifications, setNotificationRead } from '@/entities/notification/model/notificationStore'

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
})
