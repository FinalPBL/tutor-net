import { beforeEach, describe, expect, it, vi } from 'vitest'

const { api } = vi.hoisted(() => ({ api: { post: vi.fn(), delete: vi.fn(), put: vi.fn() } }))
vi.mock('@/shared/api', () => ({ api }))

import {
  clearNotificationDevicePresence,
  registerNotificationDevice,
  removeNotificationDevice,
  updateNotificationDevicePresence,
} from './notificationApi'

const deviceId = '11111111-1111-4111-8111-111111111111'
const sessionId = '22222222-2222-4222-8222-222222222222'
const conversationId = '33333333-3333-4333-8333-333333333333'

beforeEach(() => vi.clearAllMocks())

describe('Notification device contract client', () => {
  it('registers a WEB device and requires the returned UUID', async () => {
    api.post.mockResolvedValue({ data: { id: deviceId } })
    await expect(registerNotificationDevice('fcm-token', { authorization: 'Bearer prior-owner' })).resolves.toEqual({ id: deviceId })
    expect(api.post).toHaveBeenCalledWith('/api/v1/notifications/devices', { token: 'fcm-token', platform: 'WEB' }, {
      headers: { Authorization: 'Bearer prior-owner' }, __preserveAuthorization: true,
    })
    api.post.mockResolvedValueOnce({ data: {} })
    await expect(registerNotificationDevice('fcm-token')).rejects.toThrow('invalid device ID')
  })

  it('clears presence for one device and tab using the exact backend contract', async () => {
    api.put.mockResolvedValue({})
    api.delete.mockResolvedValue({})
    await updateNotificationDevicePresence(deviceId, sessionId, conversationId, { authorization: 'Bearer owner' })
    await clearNotificationDevicePresence(deviceId, sessionId, { authorization: 'Bearer owner' })
    expect(api.put).toHaveBeenCalledWith(`/api/v1/notifications/devices/${deviceId}/presence/${sessionId}`, { activeConversationId: conversationId }, expect.objectContaining({ headers: { Authorization: 'Bearer owner' } }))
    expect(api.delete).toHaveBeenCalledWith(`/api/v1/notifications/devices/${deviceId}/presence/${sessionId}`, expect.objectContaining({ headers: { Authorization: 'Bearer owner' } }))
  })

  it('treats an already-removed owner device as successful cleanup', async () => {
    api.delete.mockRejectedValue({ response: { status: 404 } })
    await expect(removeNotificationDevice(deviceId, { authorization: 'Bearer owner' })).resolves.toBeUndefined()
  })
})
