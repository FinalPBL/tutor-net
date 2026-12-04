import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { MessagingPage } from '@/pages/messaging'
import { getConversations, resetConversations, selectConversations, sendMessage, startConversation } from '@/entities/conversation'
vi.mock('@/entities/conversation', async () => {
  const actual = await vi.importActual('@/entities/conversation')
  return { ...actual, ...(await import('./fixtures/conversationStore')) }
})
import { resetMessagingView } from '@/pages/messaging/model/messagingViewState'

beforeEach(() => { resetConversations(); resetMessagingView(); vi.stubGlobal('React', React) })
afterEach(() => vi.unstubAllGlobals())

const render = () => renderToStaticMarkup(React.createElement(
  MemoryRouter,
  { initialEntries: ['/messaging'] },
  React.createElement(MessagingPage),
))

test('Messaging renders server-backed fixture state only in isolated tests', () => {
  const markup = render()
  expect(getConversations()).toHaveLength(3)
  expect(markup).toContain('Messaging')
  expect(markup).toContain('Mai Tran')
  expect(markup).not.toContain('Demo Mode')
})

test('local conversation mutations cannot fabricate threads or messages', () => {
  expect(startConversation('any-user', [])).toBeNull()
  expect(sendMessage('any-conversation', 'hello', 'any-user')).toBe(false)
  expect(getConversations()).toHaveLength(3)
})

test('empty folder search remains side-effect free', () => {
  const before = getConversations()
  const markup = render()
  expect(markup).toContain('Conversations')
  expect(getConversations()).toBe(before)
})

test('real REST conversations without folder metadata remain visible', () => {
  const conversations = [{ id: '4f7c1d13-6f80-4c1d-9a7f-5f768b9f1d31', participantId: '9c8d2a0e-46b5-4e9e-8f6b-2b8742a5dc2f', messages: [] }]
  const people = [{ id: conversations[0].participantId, name: 'TutorNET member' }]
  expect(selectConversations(conversations, people, 'other')).toEqual(conversations)
  expect(selectConversations(conversations, [], 'other', conversations[0].participantId.slice(0, 8))).toEqual(conversations)
})
