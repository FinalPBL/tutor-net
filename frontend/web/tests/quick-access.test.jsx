// UI-11: Navbar Quick Access popovers for Notifications and Messaging.
import React from 'react'
import { afterEach, beforeEach, expect, test, vi } from 'vitest'
import { renderToStaticMarkup } from 'react-dom/server'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { AppHeader } from '@/widgets/app-header'
import { notificationKeys } from '@/entities/notification'
import { filterNotifications, matchesConversation, toggleQuickAccess, usesQuickAccess } from '@/widgets/app-header/model/quickAccess'
import { NotificationQuickPanel } from '@/widgets/app-header/ui/NotificationQuickPanel'
import { MessagingQuickPanel } from '@/widgets/app-header/ui/MessagingQuickPanel'
import { rightRailAnchor, rightRailGeometry } from '@/shared/ui/molecules/rightRailAnchor'

const JWT = `e30.${btoa(JSON.stringify({ sub: 'u1', roles: ['LEARNER'] })).replace(/=+$/, '')}.sig`
beforeEach(() => {
  vi.stubGlobal('React', React)
  const storage = new Map([['access_token', JWT]])
  vi.stubGlobal('localStorage', { getItem: key => storage.get(key) ?? null, setItem: (key, value) => storage.set(key, value), removeItem: key => storage.delete(key) })
})
afterEach(() => vi.unstubAllGlobals())
const render = (element, client = new QueryClient()) => renderToStaticMarkup(<QueryClientProvider client={client}><MemoryRouter>{element}</MemoryRouter></QueryClientProvider>)

test('one popover at a time; pressing the same button closes it', () => {
  expect(toggleQuickAccess(null, 'notifications')).toBe('notifications')
  expect(toggleQuickAccess('notifications', 'notifications')).toBeNull()
  expect(toggleQuickAccess('notifications', 'messaging')).toBe('messaging')
})

test('desktop uses the popover, small screens open the full page', () => {
  vi.stubGlobal('window', { matchMedia: query => ({ matches: query === '(min-width: 768px)' }) })
  expect(usesQuickAccess()).toBe(true)
  vi.stubGlobal('window', { matchMedia: () => ({ matches: false }) })
  expect(usesQuickAccess()).toBe(false)
})

test('All/Unread and conversation search', () => {
  const items = [{ id: 'a', isRead: true }, { id: 'b', isRead: false }]
  expect(filterNotifications(items, 'all')).toEqual(items)
  expect(filterNotifications(items, 'unread')).toEqual([items[1]])
  expect(matchesConversation('Nguyễn Văn Đức', 'nguyen duc')).toBe(false)
  expect(matchesConversation('Nguyễn Văn Đức', 'van duc')).toBe(true)
})

test('the header buttons open a dialog popover and start closed', () => {
  const markup = render(<AppHeader userInitials="TL" />)
  for (const id of ['messaging', 'notifications']) expect(markup).toMatch(new RegExp(`aria-label="${id === 'messaging' ? 'Messaging' : 'Notifications'}"[^>]*aria-haspopup="dialog" aria-expanded="false"`))
  expect(markup).not.toContain('role="dialog"')
})

test('the notification popover reads the shared list cache: tabs, unread state, links, See all', () => {
  const client = new QueryClient()
  client.setQueryData(notificationKeys.list('u1'), { pageParams: [0], pages: [[
    { id: 'n1', type: 'OFFER_RECEIVED', title: 'New offer on your request', body: '', data: {}, opportunityId: 'o1', conversationId: null, isRead: false, createdAt: new Date().toISOString() },
    { id: 'n2', type: 'OFFER_ACCEPTED', title: 'Offer accepted', body: '', data: {}, opportunityId: null, conversationId: null, isRead: true, createdAt: null },
  ]] })
  const markup = render(<NotificationQuickPanel id="p" onClose={() => {}} />, client)
  expect(markup).toContain('role="dialog"')
  expect(markup).not.toMatch(/absolute|w-\[380px\]/) // placed by the shared right-rail anchor
  expect(markup).toMatch(/role="tab" aria-selected="true"[^>]*>All</)
  expect(markup).toContain('>Unread<')
  expect(markup).toContain('Mark all as read')
  expect(markup).toContain('New offer on your request')
  expect(markup).toContain('aria-label="Open Notifications page"')
  expect(markup).toContain('See all notifications')
})

test('the messaging popover has search and See all, and no unread count', () => {
  const markup = render(<MessagingQuickPanel id="m" tutor={false} onClose={() => {}} />)
  expect(markup).toContain('Search conversations')
  expect(markup).toContain('aria-label="Open Messaging page"')
  expect(markup).toContain('See all messages')
  expect(markup).not.toMatch(/unread/i)
})

test('both popovers share the right-rail anchor of the Shared Layout', () => {
  // 1440 px: container 1440, padding 24, content 1392, rail (1392 − 32) / 4.55 ≈ 298.9, right edge 1416.
  const geometry = rightRailGeometry(1440)
  expect(geometry.width).toBeCloseTo(1360 / 4.55, 5)
  expect(geometry.left + geometry.width).toBe(1416)
  // Wider than the 1600 px frame: centered.
  expect(rightRailGeometry(1920).left + rightRailGeometry(1920).width).toBe(160 + 1600 - 24)
  const standard = rightRailAnchor({ viewportWidth: 1440, viewportHeight: 900, navbarBottom: 64 })
  expect(standard).toEqual({ position: 'fixed', top: 88, left: Math.round(geometry.left), width: Math.round(geometry.width), maxHeight: 900 - 88 - 24 })
  // A rendered rail beside the center column wins; below 1024 px the rail is not beside it.
  expect(rightRailAnchor({ viewportWidth: 1440, viewportHeight: 900, navbarBottom: 64, rail: { left: 1100, width: 300 } })).toMatchObject({ left: 1100, width: 300 })
  expect(rightRailAnchor({ viewportWidth: 900, viewportHeight: 900, navbarBottom: 64, rail: { left: 600, width: 276 } }).left).toBe(Math.round(rightRailGeometry(900).left))
})
