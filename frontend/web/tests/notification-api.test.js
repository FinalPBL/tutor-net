import { describe, expect, it } from 'vitest'
import { listNotifications } from '@/entities/notification/api/notificationApi'

describe('notification API contract', () => {
  it('maps the authenticated inbox response to the page model', async () => {
    const request = async (path, config) => {
      expect(path).toBe('/api/v1/notifications')
      expect(config.params).toEqual({ page: 0, size: 20 })
      expect(config.signal).toBeUndefined()
      return { data: [{ id: 'n-1', type: 'NEW_MESSAGE', title: 'New message', body: 'Hello', data: { conversationId: 'c-1' }, readAt: null, createdAt: '2026-12-04T05:00:00Z' }] }
    }

    await expect(listNotifications({}, request)).resolves.toEqual([{
      id: 'n-1', type: 'NEW_MESSAGE', title: 'New message', body: 'Hello', data: { conversationId: 'c-1' },
      readAt: null, createdAt: '2026-12-04T05:00:00Z', isRead: false, relatedEntityId: 'c-1', remote: true,
    }])
  })
})
