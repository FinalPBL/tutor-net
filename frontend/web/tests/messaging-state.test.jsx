// UI-REG-07: borderless centred Messaging states, each with its own wording.
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MessagingState } from '@/pages/messaging/ui/MessagingState'

beforeEach(() => vi.stubGlobal('React', React))
afterEach(() => vi.unstubAllGlobals())

test('icon in a round tint, title and subtitle, no card', () => {
  const markup = renderToStaticMarkup(<MessagingState title="Your messages">Select a conversation to start chatting.</MessagingState>)
  expect(markup).toContain('class="messaging-state"')
  expect(markup).toContain('class="messaging-state-icon"')
  expect(markup).toMatch(/<h2[^>]*>Your messages<\/h2>/)
  expect(markup).toContain('Select a conversation to start chatting.')
  expect(markup).not.toMatch(/border|shadow|rounded-xl/)
})

test('unavailable is announced and can carry an action; chat states use h3', () => {
  const markup = renderToStaticMarkup(<MessagingState role="alert" heading="h3" title="Chat isn’t available right now" action={<button>Try again</button>} />)
  expect(markup).toContain('role="alert"')
  expect(markup).toMatch(/<h3[^>]*>Chat isn’t available right now<\/h3>/)
  expect(markup).toContain('>Try again<')
})
