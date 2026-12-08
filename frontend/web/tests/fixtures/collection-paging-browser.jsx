import { createRoot } from 'react-dom/client'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { api, tokenStore } from '@/shared/api'
import { NotificationsPage } from '@/pages/notifications'
import { MessagingPage } from '@/pages/messaging'
import { getNotifications, getNotificationUnreadCountState, resetNotifications } from '@/entities/notification'
import { getConversations, resetConversations } from '@/entities/conversation/model/conversationStore'
import { resetMessagingView } from '@/pages/messaging/model/messagingViewState'
import '@/app/index.css'

const pause = (ms = 100) => new Promise(resolve => setTimeout(resolve, ms))
const assert = (condition, message) => { if (!condition) throw new Error(message) }
const deferred = () => {
  let resolve
  const promise = new Promise(done => { resolve = done })
  return { promise, resolve }
}
const ids = {
  a: '00000000-0000-4000-8000-000000000001',
  b: '00000000-0000-4000-8000-000000000002',
  c: '00000000-0000-4000-8000-000000000003',
}
const notification = (id, readAt = null) => ({ id, type: 'NEW_MESSAGE', readAt, createdAt: '2026-12-01T00:00:00Z', data: { conversationId: id } })
const conversation = (id, peerUserId) => ({ id, peerUserId, createdAt: '2026-12-01T00:00:00Z' })
const pageZeroConversations = Array.from({ length: 20 }, (_, index) => conversation(
  `10000000-0000-4000-8000-${String(index + 1).padStart(12, '0')}`,
  `20000000-0000-4000-8000-${String(index + 1).padStart(12, '0')}`,
))

function installApiMocks() {
  const get = api.get.bind(api)
  const post = api.post.bind(api)
  const rows = []
  const calls = []
  api.get = async (path, config = {}) => {
    const page = config.params?.page
    if (path === '/api/v1/notifications') {
      if (page === 0) return { data: Array.from({ length: 20 }, (_, index) => notification(`notice-${index}`, index < 5 ? null : '2026-11-30T00:00:00Z')) }
      if (page === 1) return { data: [notification('notice-19'), notification('notice-20')] }
    }
    if (path === '/api/v1/notifications/unread-count') return { data: { count: 7 } }
    if (path === '/api/v1/conversations') {
      if (config.signal?.aborted) throw new DOMException('Aborted', 'AbortError')
      const actor = tokenStore.access
      calls.push({ actor, page })
      if (actor === 'actor-a' && page === 0) return { data: pageZeroConversations }
      if (actor === 'actor-a' && page === 1) {
        const pending = deferred()
        rows.push({ actor, page, pending, signal: config.signal })
        return pending.promise
      }
      if (actor === 'actor-b' && page === 0) return { data: [conversation(ids.c, ids.a)] }
      if (actor === 'actor-b' && page === 1) return { data: [] }
    }
    if (path === '/api/v1/chat-token') return { data: { token: tokenStore.access === 'actor-a' ? 'firebase-actor-a' : 'firebase-actor-b' } }
    return get(path, config)
  }
  api.post = async (path, ...args) => path === '/api/v1/chat-token' ? { data: { token: `firebase-${tokenStore.access}` } } : post(path, ...args)
  return { rows, calls, restore: () => { api.get = get; api.post = post } }
}

async function mount(path) {
  const rootNode = document.getElementById('app')
  const root = createRoot(rootNode)
  const router = createMemoryRouter([
    { path: '/notifications', element: <NotificationsPage /> },
    { path: '/messaging', element: <MessagingPage /> },
  ], { initialEntries: [path] })
  root.render(<RouterProvider router={router} />)
  return { root, router }
}

async function notificationsScenario() {
  const mocks = installApiMocks()
  tokenStore.set('notifications-actor')
  resetNotifications()
  resetConversations()
  const { root, router } = await mount('/notifications')
  await pause(350)
  assert(getNotifications().length === 20, 'Notifications page renders page zero')
  assert(getNotificationUnreadCountState().count === 7, 'Unread count comes from its separate endpoint')
  const more = [...document.querySelectorAll('button')].find(button => button.textContent.trim() === 'Load more')
  assert(more, 'Notifications exposes load more')
  more.click()
  await pause(250)
  assert(getNotifications().length === 21, 'Notification page one deduplicates overlapping page-zero item')
  assert(document.querySelectorAll('[data-notification-id]').length === 21, 'Notifications page renders accumulated rows')
  root.unmount(); router.dispose(); tokenStore.clear(); mocks.restore()
}

async function messagingScenario() {
  const mocks = installApiMocks()
  tokenStore.set('actor-a')
  resetConversations(); resetMessagingView()
  const { root, router } = await mount('/messaging')
  await pause(350)
  assert(mocks.calls.some(item => item.actor === 'actor-a' && item.page === 0), 'Messaging requests page-zero conversations')
  assert(mocks.calls.some(item => item.actor === 'actor-a' && item.page === 1), 'Messaging drains page-one conversations')
  const firstPending = mocks.rows.find(item => item.actor === 'actor-a' && item.page === 1)
  assert(firstPending, 'Messaging requests page one')

  tokenStore.set('actor-b')
  await pause(350)
  assert(getConversations().length === 1 && getConversations()[0].id === ids.c, 'Actor switch replaces conversation store with the new session')
  firstPending.pending.resolve({ data: [pageZeroConversations[19], conversation(ids.b, ids.c)] })
  await pause(250)
  assert(!getConversations().some(item => item.id === ids.b), 'Late page from prior actor cannot overwrite current conversations')
  assert(document.body.textContent.includes('TutorNET member'), 'Messaging page remains mounted after actor switch')
  root.unmount(); router.dispose(); tokenStore.clear(); mocks.restore()
}

async function run() {
  const checks = []
  try {
    await notificationsScenario(); checks.push('notifications-pages-and-unread-count')
    await messagingScenario(); checks.push('messaging-pages-and-late-actor-response')
    return checks
  } finally { tokenStore.clear() }
}

if (window.location.search === '?preview') {
  createRoot(document.getElementById('app')).render(<RouterProvider router={createMemoryRouter([{ path: '/notifications', element: <NotificationsPage /> }], { initialEntries: ['/notifications'] })} />)
} else run().then(checks => {
  const output = document.createElement('pre'); output.id = 'browser-results'; output.textContent = JSON.stringify({ success: true, checks }); document.body.append(output)
}).catch(error => {
  const output = document.createElement('pre'); output.id = 'browser-results'; output.textContent = JSON.stringify({ success: false, error: error.message }); document.body.append(output)
})
