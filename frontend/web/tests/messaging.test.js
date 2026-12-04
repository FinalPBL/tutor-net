import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { MessagingPage } from '@/pages/messaging'
import { getConversations, resetConversations, sendMessage, startConversation } from '@/entities/conversation'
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
