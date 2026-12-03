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
// SOCIAL-07 (PR #93 accepts Identity tokens): the inbox comes from the Notification service only.
test('Notifications shows no sample inbox before the service answers', () => {
  const markup = render(<NotificationsPage />, ROUTES.notifications)
  expect(markup).toContain('Loading notifications')
  expect(markup).not.toMatch(SAMPLE)
  expect(markup).not.toMatch(/Mark all as read|You’re all caught up|was accepted by|data-notification-id/)
})
test('Notifications lists the service answer: unread first marker, mark all, view request', () => {
  const client = new QueryClient()
  client.setQueryData(['notification', 'u1', 'list'], { pages: [[
    { id: 'n1', type: 'OFFER_RECEIVED', title: 'You have a new offer', body: 'A tutor applied.', data: {}, opportunityId: '3fa85f64-5717-4562-b3fc-2c963f66afa6', isRead: false, readAt: null, createdAt: '2026-12-03T10:00:00Z' },
    { id: 'n2', type: 'OFFER_ACCEPTED', title: 'Offer accepted', body: '', data: {}, opportunityId: null, isRead: true, readAt: '2026-12-03T11:00:00Z', createdAt: '2026-12-02T10:00:00Z' },
  ]], pageParams: [0] })
  const markup = renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter initialEntries={[ROUTES.notifications]}><NotificationsPage /></MemoryRouter></QueryClientProvider>)
  expect(markup).toContain('data-notification-id="n1"')
  expect(markup).toContain('You have a new offer')
  expect(markup).toContain('1 unread')
  expect(markup).toContain('Mark all as read')
  expect(markup).toContain('View request')
  expect(markup).not.toMatch(SAMPLE)
})
// SOCIAL-05 (PR #93): suggestions come from the Social Graph; lists of following, followers and
// connections have no API and still say so. Before the API answers nothing is suggested.
test('My Network shows no sample people, invitations or follow buttons', () => {
  const markup = render(<MyNetworkPage />, ROUTES.network)
  expect(markup).toContain('People you may know')
  expect(markup).toContain('Following, followers and connections')
  expect(markup).toContain('are not available yet')
  expect(markup).not.toMatch(SAMPLE)
  expect(markup).not.toMatch(/\+ Follow|Ignore|data-suggested-user/)
})
test('People you may know suggests nobody until the Social Graph answers', () => {
  const markup = render(<PeopleYouMayKnow />)
  expect(markup).toContain('Loading suggestions')
  expect(markup).not.toMatch(SAMPLE)
  expect(markup).not.toMatch(/\+ Follow|data-suggested-user/)
})
test('People you may know shows the Social Graph suggestions, with Follow and a profile link', () => {
  const client = new QueryClient()
  client.setQueryData(['social', 'u1', 'suggestions'], [
    { userId: '3fa85f64-5717-4562-b3fc-2c963f66afa6', fullName: 'Smoke Tutor', avatarUrl: null, role: 'TUTOR', mutualFollowing: 2 },
  ])
  const markup = renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter><PeopleYouMayKnow /></MemoryRouter></QueryClientProvider>)
  expect(markup).toContain('data-suggested-user="3fa85f64-5717-4562-b3fc-2c963f66afa6"')
  expect(markup).toContain('Smoke Tutor')
  expect(markup).toContain('2 mutual follows')
  expect(markup).toContain('href="/tutors/3fa85f64-5717-4562-b3fc-2c963f66afa6"')
  expect(markup).toMatch(/aria-pressed="false"[^>]*>\+ Follow/)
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

test.each(['empty', 'unavailable', 'error'])('Notifications distinguishes %s without a duplicate unavailable badge', state => {
  const client = new QueryClient({ defaultOptions: { queries: { retry: false, retryOnMount: false } } })
  const key = ['notification', 'u1', 'list']
  if (state === 'empty') client.setQueryData(key, { pages: [[]], pageParams: [0] })
  else client.getQueryCache().build(client, { queryKey: key }).setState({ status: 'error', fetchStatus: 'idle', error: { response: { status: state === 'unavailable' ? 503 : 500 } } })
  const markup = renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter initialEntries={[ROUTES.notifications]}><NotificationsPage /></MemoryRouter></QueryClientProvider>)
  expect(markup).toContain({ empty: 'No notifications yet.', unavailable: 'Notifications are not available right now', error: 'Couldn’t load your notifications.' }[state])
  if (state !== 'empty') expect(markup).toContain('Try again')
  expect(markup).not.toContain('Not available yet')
  expect(markup).not.toContain('data-notification-id=')
})
