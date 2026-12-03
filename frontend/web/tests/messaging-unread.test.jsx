// FIX-26 unread messages: one cache entry (fed by the Firestore read-state listener) drives the
// header badge, the popover rows and the Messaging list.
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { chatKeys, unreadLabel, useUnreadMessages } from '@/entities/chat'
import { ConversationItem } from '@/pages/messaging/ui/ConversationItem'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

test('badge text caps at 99+', () => {
  expect(unreadLabel(3)).toBe('3')
  expect(unreadLabel(100)).toBe('99+')
})

test('total is the sum of the per-conversation counts in the shared cache', async () => {
  const JWT = `e30.${btoa(JSON.stringify({ sub: 'me' })).replace(/=+$/, '')}.sig`
  vi.stubGlobal('localStorage', { getItem: key => (key === 'access_token' ? JWT : null), setItem() {}, removeItem() {} })
  const { queryClient: client } = await import('@/shared/api/queryClient')
  client.setQueryData(chatKeys.unread('me'), { counts: { c1: 2, c2: 0, c3: 5 }, synced: { c1: true } })
  let seen
  const Probe = () => { seen = useUnreadMessages(); return null }
  renderToStaticMarkup(<Probe />)
  expect(seen.total).toBe(7)
  expect(seen.byConversation.c3).toBe(5)
})

test('a conversation row shows its unread count, none when read', () => {
  const person = { name: 'Ana', avatar: {} }
  const row = unread => renderToStaticMarkup(<ConversationItem conversation={{ id: 'c1', peerUserId: 'p' }} person={person} name="Ana" preview="Hi" at={null} unread={unread} onSelect={() => {}} />)
  expect(row(4)).toMatch(/is-unread/)
  expect(row(4)).toMatch(/data-unread-count="true"[^>]*>4</)
  expect(row(0)).not.toContain('data-unread-count')
})
