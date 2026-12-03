// FIX-28: unread listeners belong to the session, not to a page: started once per user, stopped on
// logout, replaced on an account switch.
import { expect, test, vi } from 'vitest'
import { QueryClient } from '@tanstack/react-query'

const fb = vi.hoisted(() => ({ rooms: [], unread: [], stopped: [] }))
vi.mock('@/shared/config/firebaseConfig', () => ({ firebaseConfig: {}, isChatConfigured: () => true }))
vi.mock('@/entities/chat/model/chatFirebase', () => ({
  connectChat: async () => ({}), disconnectChat: () => {}, markConversationRead: async () => {}, subscribeMessages: () => () => {},
  subscribeConversations: (userId, next) => { fb.rooms.push({ userId, next }); return () => fb.stopped.push(`rooms:${userId}`) },
  subscribeUnread: (userId, id, next) => { fb.unread.push({ userId, id, next }); return () => fb.stopped.push(`${userId}:${id}`) },
}))
const { startUnreadMessages, unreadSessionUser, chatKeys } = await import('@/entities/chat')

test('one listener set per session; counts mirrored whole; account switch and logout stop it', () => {
  const client = new QueryClient()
  startUnreadMessages(client, 'u1')
  expect(unreadSessionUser()).toBe('u1')
  fb.rooms[0].next([{ id: 'c1' }, { id: 'c2' }])
  expect(fb.unread.map(item => item.id)).toEqual(['c1', 'c2'])
  fb.unread[0].next(3, true); fb.unread[1].next(1, false)
  expect(client.getQueryData(chatKeys.unread('u1'))).toEqual({ counts: { c1: 3, c2: 1 }, synced: { c1: true, c2: false } })

  fb.rooms[0].next([{ id: 'c1' }]) // a conversation left the list: its listener stops, its count goes
  expect(fb.stopped).toContain('u1:c2')
  expect(client.getQueryData(chatKeys.unread('u1')).counts).toEqual({ c1: 3 })

  startUnreadMessages(client, 'u2') // another account
  expect(fb.stopped).toEqual(expect.arrayContaining(['rooms:u1', 'u1:c1']))
  expect(unreadSessionUser()).toBe('u2')
  startUnreadMessages(client, null) // logout
  expect(fb.stopped).toContain('rooms:u2')
  expect(unreadSessionUser()).toBeNull()
})
