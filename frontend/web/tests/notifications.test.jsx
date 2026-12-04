import React from 'react'
import { beforeEach, afterEach, expect, test, vi } from 'vitest'
vi.mock('@/entities/notification', async () => import('./fixtures/notificationStore'))
vi.mock('@/entities/conversation', async () => {
  const actual = await vi.importActual('@/entities/conversation')
  return { ...actual, ...(await import('./fixtures/conversationStore')) }
})
import { MemoryRouter } from 'react-router-dom'
import { renderToStaticMarkup } from 'react-dom/server'
import { NotificationsPage } from '@/pages/notifications'
import { getNotifications, selectNotifications, getUnreadNotificationCount, setNotificationRead, markAllNotificationsRead, resetNotifications } from '@/entities/notification'
import { getConversations, getUnreadMessageCount } from '@/entities/conversation'
import { getCurrentUser, NETWORK_PEOPLE } from '@/entities/user'
import { getApplications } from '@/entities/opportunity'
import { getPostsForFeed } from '@/features/feed'
import { groupNotifications, presentNotification } from '@/pages/notifications/model/notificationPresentation'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'

beforeEach(() => { resetNotifications(); vi.stubGlobal('React', React) })
afterEach(() => vi.unstubAllGlobals())
const user = getCurrentUser()
const context = () => ({ user, people: NETWORK_PEOPLE, applications: getApplications(), posts: getPostsForFeed(), conversations: getConversations() })
const render = element => renderToStaticMarkup(<MemoryRouter initialEntries={['/notifications']}>{element}</MemoryRouter>)

test('page composes shared layout, sidebars, active navbar, filters and real local events', () => {
  const markup = render(<NotificationsPage />)
  for (const text of ['Notifications', 'Mark all as read', 'Notification filters', 'Recommended Opportunities', 'Your Applications', user.name, 'Your application for <strong>Math Tutor', 'Open conversation', 'Message parent', 'Budget:']) expect(markup).toContain(text)
  expect(markup).toContain('aria-label="Notifications" aria-current="page"')
  expect(markup.match(/data-notification-id=/g)).toHaveLength(getNotifications().length)
  expect(markup).not.toContain('Trial lesson invitation')
  expect(markup).not.toContain('Plan your lessons')
  expect(markup).not.toContain('Hello! Could we discuss') // no private message preview
  expect(markup).not.toContain('View profile') // placeholder route is not an action
})
test('selectors scope by recipient, filter unread, sort without mutation, and derive counts', () => {
  const items = getNotifications()
  const snapshot = [...items]
  expect(selectNotifications(items, 'another-user')).toEqual([])
  expect(getUnreadNotificationCount(items, user.id)).toBe(selectNotifications(items, user.id, true).length)
  expect(selectNotifications(items, user.id)).toHaveLength(4)
  expect(selectNotifications(items, user.id, true)).toHaveLength(3)
  expect(items).toEqual(snapshot)
})
test('individual read and unread updates are immutable, guarded and idempotent', () => {
  const before = getNotifications()
  const target = before[0]
  expect(setNotificationRead(target.id, 'other-user')).toBe(false)
  expect(setNotificationRead('missing', user.id)).toBe(false)
  expect(getNotifications()).toBe(before)
  expect(setNotificationRead(target.id, user.id)).toBe(true)
  expect(before[0].isRead).toBe(false)
  expect(getNotifications()[1]).toBe(before[1])
  expect(setNotificationRead(target.id, user.id)).toBe(false)
  expect(setNotificationRead(target.id, user.id, false)).toBe(true)
  expect(getUnreadNotificationCount(getNotifications(), user.id)).toBe(3)
})
test('mark all only affects current recipient and never changes Messaging unread state', () => {
  const conversations = getConversations()
  const unread = getUnreadMessageCount(conversations)
  expect(markAllNotificationsRead('other-user')).toBe(false)
  expect(markAllNotificationsRead(user.id)).toBe(true)
  expect(selectNotifications(getNotifications(), user.id, true)).toEqual([])
  expect(markAllNotificationsRead(user.id)).toBe(false)
  expect(getConversations()).toBe(conversations)
  expect(getUnreadMessageCount(getConversations())).toBe(unread)
})
test('navbar derives notification count from store and ignores obsolete badge overrides', () => {
  const header = () => render(<AppHeader badgeCounts={{ [NAV_IDS.NOTIFICATIONS]: 99 }} />)
  expect(header()).toContain('3 unread notifications')
  setNotificationRead(getNotifications()[0].id, user.id)
  expect(header()).toContain('2 unread notifications')
  expect(header()).not.toContain('99 unread notifications')
  markAllNotificationsRead(user.id)
  expect(header()).not.toContain('unread notifications')
})
test('grouping uses Vietnam calendar boundaries, Monday week start, and omits empty groups', () => {
  const items = ['2026-11-05T00:30:00+07:00', '2026-11-04T20:00:00+07:00', '2026-11-02T09:00:00+07:00', '2026-11-01T12:00:00+07:00'].map((createdAt, id) => ({ id, createdAt }))
  expect(groupNotifications(items, new Date('2026-11-04T18:00:00Z')).map(([label, list]) => [label, list.map(item => item.id)])).toEqual([
    ['TODAY', [0]], ['YESTERDAY', [1]], ['THIS WEEK', [2]], ['OLDER', [3]],
  ])
  expect(groupNotifications([])).toEqual([])
})
test('every fixture resolves to existing data; unsupported roles, missing targets and actors expose no fake action', () => {
  for (const item of getNotifications()) expect(presentNotification(item, context())).not.toBeNull()
  const item = getNotifications()[0]
  expect(presentNotification(item, { ...context(), applications: [] })).toBeNull()
  expect(presentNotification(item, { ...context(), user: { ...user, roles: ['LEARNER'] } })).toBeNull()
  expect(presentNotification({ ...item, actorUserId: 'missing' }, context())).toBeNull()
  expect(presentNotification({ ...item, type: 'REVIEW' }, context())).toBeNull()
})
test('remote notification presentation preserves server text and marks remote state', () => {
  const view = presentNotification({ remote: true, title: 'Opportunity accepted', body: 'Your offer was accepted.', isRead: true, createdAt: '2026-12-04T10:00:00Z' }, context())
  expect(view).toMatchObject({ remote: true, text: 'Your offer was accepted.' })
})
