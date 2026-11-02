import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { MessagingPage } from '@/pages/messaging'
import { getConversations, markConversationRead, sendMessage, startConversation, selectConversations } from '@/entities/conversation'
import { resetMessagingView } from '@/pages/messaging/model/messagingViewState'
import { resetConversations } from '@/entities/conversation/model/conversationStore'
import { getCurrentUser, NETWORK_PEOPLE, getNetwork } from '@/entities/user'
import { getApplications } from '@/entities/opportunity'

beforeEach(() => { resetConversations(); resetMessagingView(); vi.stubGlobal('React', React) })
afterEach(() => vi.unstubAllGlobals())
const render = () => renderToStaticMarkup(React.createElement(MemoryRouter, { initialEntries: ['/messaging'] }, React.createElement(MessagingPage)))
test('Messaging replaces placeholder with searchable conversations and route active navbar', () => {
  const markup = render()
  for (const text of ['Messaging', 'Search conversations', 'Focused', 'Other', 'Mai Tran', 'Lan Pham', 'Your messages', 'Demo Mode']) expect(markup).toContain(text)
  expect(markup).toContain('aria-label="Messaging" aria-current="page"')
  expect(markup).not.toContain('Your Applications')
})
test('fixture references existing people and opportunity IDs with unique conversation/message IDs', () => {
  const items = getConversations()
  expect(new Set(items.map(item => item.id)).size).toBe(items.length)
  expect(items.every(item => NETWORK_PEOPLE.some(person => person.id === item.participantId))).toBe(true)
  const ids = items.flatMap(item => item.messages.map(message => message.id))
  expect(new Set(ids).size).toBe(ids.length)
})
test('search is trimmed, case insensitive and respects Focused/Other folders', () => {
  expect(selectConversations(getConversations(), NETWORK_PEOPLE, 'focused', ' MAI ').map(item => item.participantId)).toEqual(['mai-tran'])
  expect(selectConversations(getConversations(), NETWORK_PEOPLE, 'other').map(item => item.participantId)).toEqual(['vinh-tan'])
  expect(selectConversations(getConversations(), NETWORK_PEOPLE, 'focused', 'no matches')).toEqual([])
})
test('selecting a conversation marks only that conversation read, idempotently', () => {
  markConversationRead('conversation-mai')
  markConversationRead('conversation-mai')
  expect(getConversations().find(item => item.id === 'conversation-mai').unread).toBe(0)
  expect(getConversations().find(item => item.id === 'conversation-lan').unread).toBe(1)
})
test.each(['', ' ', '\n\t'])('empty message %j is rejected without mutation', text => {
  const before = getConversations()
  expect(sendMessage('conversation-lan', text, 'u-1')).toBe(false)
  expect(getConversations()).toBe(before)
})
test('send stores trimmed multiline text and moves conversation to top', () => {
  const message = sendMessage('conversation-lan', ' Hello\nthere ', 'u-1')
  expect(message.text).toBe('Hello\nthere')
  expect(getConversations()[0].id).toBe('conversation-lan')
  expect(getConversations()[0].messages.at(-1)).toEqual(message)
})
test('repeated sends have distinct IDs and invalid recipients do not mutate state', () => {
  const first = sendMessage('conversation-lan', 'Hi', 'u-1')
  const second = sendMessage('conversation-lan', 'Hi again', 'u-1')
  expect(first.id).not.toBe(second.id)
  const before = getConversations()
  expect(sendMessage('missing', 'Hi', 'u-1')).toBe(false)
  expect(getConversations()).toBe(before)
})
test('new conversation reuses existing identity and avoids duplicate threads', () => {
  expect(startConversation('missing', NETWORK_PEOPLE)).toBeNull()
  const id = startConversation('p-1', NETWORK_PEOPLE)
  expect(startConversation('p-1', NETWORK_PEOPLE)).toBe(id)
  expect(getConversations().filter(item => item.participantId === 'p-1')).toHaveLength(1)
  expect(getConversations()[0].messages).toEqual([])
  expect(startConversation('vinh-tan', NETWORK_PEOPLE)).toBe('conversation-vinh')
})
test('messaging actions do not alter network, application or current user data', () => {
  const before = JSON.stringify([getNetwork(), getApplications(), getCurrentUser()])
  sendMessage('conversation-mai', 'Trial confirmed?', 'u-1')
  expect(JSON.stringify([getNetwork(), getApplications(), getCurrentUser()])).toBe(before)
})

test('Messaging presents a short demo indicator without implementation explanations', () => {
  const markup = render()
  expect(markup).toContain('Demo Mode')
  expect(markup).not.toContain('Messages stay in memory')
  expect(markup).not.toContain('reset on reload')
})

test('New message picker is absent until opened and uses a dialog trigger', () => {
  const markup = render()
  expect(markup).toContain('aria-haspopup="dialog"')
  expect(markup).not.toContain('id="message-recipient"')
  expect(markup).not.toContain('<dialog')
})

test('request panel renders the linked fixture, shared formatting and application status', async () => {
  const { getPostsForFeed } = await import('@/features/feed')
  const { RequestSidePanel } = await import('@/pages/messaging/ui/RequestSidePanel')
  const post = getPostsForFeed().find(item => item.request?.id === 'opportunity-feed-1')
  const markup = renderToStaticMarkup(React.createElement(MemoryRouter, null, React.createElement(RequestSidePanel, { post, onClose: () => {} })))
  for (const text of ['data-request-id="opportunity-feed-1"', 'Math Tutor', 'Mai Tran', 'Location', 'Teaching mode', 'Preferred schedule', '150k–200k ₫ / session', 'Applicants', 'Your application', 'Accepted', 'href="/opportunity/opportunity-feed-1"']) expect(markup).toContain(text)
  expect(markup).not.toContain('English Tutor')
  expect(markup).not.toContain('Send an offer')
})
test('request panel handles unavailable requests without a made-up detail link', async () => {
  const { RequestSidePanel } = await import('@/pages/messaging/ui/RequestSidePanel')
  const markup = renderToStaticMarkup(React.createElement(MemoryRouter, null, React.createElement(RequestSidePanel, { onClose: () => {} })))
  expect(markup).toContain('Request unavailable')
  expect(markup).not.toContain('Open full details')
  expect(markup).not.toContain('Your application')
})

test('sidebar exposes compose icon, labelled local search and folder explanations', () => {
  const markup = render()
  for (const text of ['class="messaging-compose"', 'aria-label="New message" title="New message"', 'placeholder="Search conversations..."', 'class="sr-only" for="conversation-search"', 'Conversations assigned to Focused in this demo.', 'Select a conversation or start a new one.']) expect(markup).toContain(text)
})
test('navbar totals unread messages across hidden folders and reacts to read changes', async () => {
  const { getUnreadMessageCount, getUnreadConversationCount } = await import('@/entities/conversation')
  expect(getUnreadMessageCount(getConversations())).toBe(4)
  expect(getUnreadConversationCount(getConversations())).toBe(3)
  expect(render().match(/messaging-conversation is-unread/g)).toHaveLength(2)
  expect(render()).toContain('4 unread messages')
  markConversationRead('conversation-mai')
  expect(render()).toContain('2 unread messages')
  expect(render().match(/messaging-conversation is-unread/g)).toHaveLength(1)
  markConversationRead('conversation-lan')
  markConversationRead('conversation-vinh')
  expect(render()).not.toContain('class="messaging-unread"')
  expect(render()).not.toContain('unread messages')
})
test('outgoing preview uses sender identity', () => {
  sendMessage('conversation-lan', 'A preview from me', getCurrentUser().id)
  expect(render()).toContain('You: A preview from me')
})
test('avatar derives initials and stable identity colors', async () => {
  const { Avatar } = await import('@/shared/ui')
  const avatar = props => renderToStaticMarkup(React.createElement(Avatar, props))
  expect(avatar({ userId: 'mai-tran', name: 'Mai Tran' })).toContain('MT')
  expect(avatar({ userId: 'mai-tran' })).toContain('?')
  expect(avatar({ userId: 'mai-tran' })).toBe(avatar({ userId: 'mai-tran' }))
  expect(avatar({ userId: 'mai-tran' })).toContain('background-color:')
})
test('dates share Vietnam calendar and clock formats with chat', async () => {
  const { formatConversationDate, formatMessageTime, formatMessageDate } = await import('@/shared/utils/messageDate')
  const now = new Date('2026-10-31T12:00:00+07:00')
  expect(formatConversationDate('2026-10-31T08:30:00+07:00', now)).toBe(formatMessageTime('2026-10-31T08:30:00+07:00'))
  expect(formatConversationDate('2026-10-30T08:30:00+07:00', now)).toBe('Yesterday')
  expect(formatConversationDate('2026-10-28T08:30:00+07:00', now)).toBe('Wed')
  expect(formatConversationDate('2026-09-01T08:30:00+07:00', now)).toBe(formatMessageDate('2026-09-01T08:30:00+07:00'))
  expect(formatConversationDate('2026-10-30T18:00:00Z', now)).toBe('01:00')
})

test('navbar outside Messaging shares unread state and ignores stale message badge props', async () => {
  const { AppHeader, NAV_IDS } = await import('@/widgets/app-header')
  const header = () => renderToStaticMarkup(React.createElement(MemoryRouter, null, React.createElement(AppHeader, { badgeCounts: { [NAV_IDS.MESSAGING]: 99 } })))
  expect(header()).toContain('4 unread messages')
  markConversationRead('conversation-mai')
  expect(header()).toContain('2 unread messages')
  expect(header()).not.toContain('99 unread messages')
})
test('empty folder renders without creating a conversation', async () => {
  const { rememberMessagingView } = await import('@/pages/messaging/model/messagingViewState')
  const snapshot = getConversations()
  rememberMessagingView({ activeId: null, folder: 'other', search: 'no match', drafts: {} })
  expect(render()).toContain('No matching conversations')
  expect(getConversations()).toBe(snapshot)
  expect(selectConversations([], NETWORK_PEOPLE, 'focused')).toEqual([])
})


test('matched conversation keeps ordinary trial discussion without dedicated trial state or UI', async () => {
  const { rememberMessagingView } = await import('@/pages/messaging/model/messagingViewState')
  const conversation = getConversations()[0]
  expect(conversation.relationship.status).toBe('MATCHED')
  expect(conversation.messages).toHaveLength(3)
  expect(conversation.messages[0].text).toContain('trial lesson')
  expect(conversation).not.toHaveProperty('trial')
  expect(conversation).not.toHaveProperty('trialHistory')
  rememberMessagingView({ activeId: conversation.id, folder: 'focused', search: '', drafts: {} })
  const markup = render()
  for (const text of ['Matched', 'You and Mai Tran are connected for this tutoring opportunity.', 'View request', conversation.messages[0].text, 'Message history', 'Send']) expect(markup).toContain(text)
  for (const text of ['messaging-trial', 'Trial lesson invitation', 'Plan your lessons', 'Propose a trial lesson', 'Accept proposal', 'Schedule a regular session', 'Coming soon']) expect(markup).not.toContain(text)
  sendMessage(conversation.id, 'Let’s arrange a trial lesson here in chat.', 'u-1')
  expect(getConversations()[0].messages).toHaveLength(4)
  expect(getConversations()[0].relationship).toBe(conversation.relationship)
})
