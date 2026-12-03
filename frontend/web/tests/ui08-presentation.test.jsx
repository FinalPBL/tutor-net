import React from 'react'
import { renderToStaticMarkup } from 'react-dom/server'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { NotificationItem } from '@/pages/notifications/ui/NotificationItem'
import { ConversationItem } from '@/pages/messaging/ui/ConversationItem'
import { MessageBubble } from '@/pages/messaging/ui/MessageBubble'
import { FeatureUnavailable } from '@/shared/ui'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())
const render = node => renderToStaticMarkup(node)
const notification = { id: 'notice', type: 'OFFER_ACCEPTED', title: 'Server title', body: 'Server body', createdAt: '2026-12-04T00:00:00Z', isRead: false }

test('notification row preserves server text, read state, type and request/chat actions', () => {
  const unread = render(<NotificationItem item={{ ...notification, opportunityId: 'request' }} onOpen={() => {}} />)
  expect(unread).toContain('Server title')
  expect(unread).toContain('Server body')
  expect(unread).toContain('is-unread')
  expect(unread).toContain('text-green-700')
  expect(unread).toContain('View request')
  expect(unread).toContain('<time')
  const read = render(<NotificationItem item={{ ...notification, isRead: true, conversationId: 'chat' }} onOpen={() => {}} />)
  expect(read).not.toContain('is-unread')
  expect(read).toContain('Open chat')
  expect(read).not.toContain('Mark as read')
})

test('unknown notification types stay neutral; invalid timestamps do not crash or invent a time', () => {
  const markup = render(<NotificationItem item={{ ...notification, type: 'FUTURE_TYPE', createdAt: 'invalid' }} onOpen={() => {}} />)
  expect(markup).toContain('Mark as read')
  expect(markup).not.toContain('<time')
  expect(markup).not.toContain('text-green-700')
})

test('compact unavailable state can omit its redundant badge', () => {
  const markup = render(<FeatureUnavailable compact showBadge={false} title="Unavailable">Try again later.</FeatureUnavailable>)
  expect(markup).toContain('Unavailable')
  expect(markup).not.toContain('Not available yet')
})

test('messages distinguish incoming/outgoing, pending/failed/retry without inventing receipts', () => {
  const message = { id: 'message', senderId: 'me', text: 'Original message', sentAt: 1796342400000 }
  const incoming = render(<MessageBubble message={message} outgoing={false} />)
  expect(incoming).toContain('Incoming message')
  expect(incoming).toContain('Original message')
  expect(incoming).toContain('<time')
  const pending = render(<MessageBubble message={{ ...message, pending: true }} outgoing />)
  expect(pending).toContain('Outgoing message')
  expect(pending).toContain('Sending…')
  const failed = render(<MessageBubble message={{ ...message, failed: true }} outgoing onRetry={() => {}} />)
  expect(failed).toContain('Not sent')
  expect(failed).toContain('Retry')
  for (const markup of [incoming, pending, failed]) expect(markup).not.toMatch(/Delivered|Read receipt|Seen/)
})

test('conversation item only shows contract-derived selection, preview and timestamp', () => {
  const markup = render(<ConversationItem conversation={{ id: 'chat', peerUserId: 'person' }} person={{ name: 'Name', avatar: {} }} name="Name" preview="Messages unavailable" at={1796342400000} selected onSelect={() => {}} />)
  expect(markup).toContain('aria-current="true"')
  expect(markup).toContain('Messages unavailable')
  expect(markup).not.toMatch(/unread|Read receipt/)
})
