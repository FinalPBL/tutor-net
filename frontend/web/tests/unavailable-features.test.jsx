// Wave 0: Messaging, Notifications, My Network, Find Tutors and People you may know show no sample
// data. Their Backends are not available on `dev` yet, so each keeps its layout and says so.
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { MessagingPage } from '@/pages/messaging'
import { NotificationsPage } from '@/pages/notifications'
import { MyNetworkPage } from '@/pages/my-network/ui/MyNetworkPage'
import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { ROUTES } from '@/shared/config'

// Names from the removed sample stores (conversations, inbox, people).
const SAMPLE = /Mai Tran|Lan Pham|Vinh Tan|Thu Le|Minh Nguyen|Demo Mode|trial lesson|sample tutors|mutual connections|Accept invitation/
const LEARNER_JWT = `e30.${btoa(JSON.stringify({ sub: 'u1', roles: ['LEARNER'] })).replace(/=+$/, '')}.sig`

let storage
beforeEach(() => {
  vi.stubGlobal('React', React)
  storage = new Map([['access_token', LEARNER_JWT]])
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) })
})
afterEach(() => vi.unstubAllGlobals())

const render = (element, path = '/') => renderToStaticMarkup(
  <QueryClientProvider client={new QueryClient()}><MemoryRouter initialEntries={[path]}>{element}</MemoryRouter></QueryClientProvider>,
)

test('Messaging keeps its two panes and says messaging is not available, with no sample conversations', () => {
  const markup = render(<MessagingPage />, ROUTES.messaging)
  expect(markup).toContain('aria-label="Conversations"')
  expect(markup).toContain('Messaging is not available yet')
  expect(markup).toMatch(/<input[^>]*id="conversation-search"[^>]*disabled/)
  expect(markup).toContain(`href="${ROUTES.myLearning}"`)
  expect(markup).not.toMatch(SAMPLE)
  expect(markup).not.toMatch(/New message|Send|message-draft/)
})
test('Notifications says the inbox is not available and points to the real pages', () => {
  const markup = render(<NotificationsPage />, ROUTES.notifications)
  expect(markup).toContain('Notifications are not available yet')
  expect(markup).toContain(`href="${ROUTES.myRequests}"`)
  expect(markup).not.toMatch(SAMPLE)
  expect(markup).not.toMatch(/Mark all as read|You’re all caught up|was accepted by/)
})
test('My Network shows no sample people, invitations or follow buttons', () => {
  const markup = render(<MyNetworkPage />, ROUTES.network)
  expect(markup).toContain('Connections are not available yet')
  expect(markup).not.toMatch(SAMPLE)
  expect(markup).not.toMatch(/\+ Follow|Following|Ignore/)
})
test('People you may know suggests nobody and says why', () => {
  const markup = render(<PeopleYouMayKnow />)
  expect(markup).toContain('Suggestions are not available yet')
  expect(markup).not.toMatch(SAMPLE)
  expect(markup).not.toMatch(/\+ Follow/)
})
test('the navbar shows Messaging and Notifications without invented counts', () => {
  const markup = render(<AppHeader activeId={NAV_IDS.MESSAGING} userInitials="TL" />)
  expect(markup).toContain('Messaging')
  expect(markup).toContain('Notifications')
  expect(markup).not.toMatch(/aria-label="[0-9]+ unread|>[0-9]+<\/span><\/span>Messaging/)
})
test('the removed sample stores are gone', async () => {
  await expect(import('@/entities/conversation')).rejects.toThrow()
  await expect(import('@/features/feed')).rejects.toThrow()
  const notification = await import('@/entities/notification')
  for (const name of ['getNotifications', 'useNotifications', 'setNotificationRead', 'resetNotifications']) expect(notification[name]).toBeUndefined()
  expect(notification.useNotificationList).toBeTypeOf('function') // real API layer kept for Wave 2
})
