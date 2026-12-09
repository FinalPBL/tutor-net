import { createRoot } from 'react-dom/client'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { api, tokenStore } from '@/shared/api'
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
// The browser only decodes the subject for session scoping. These tokens are fixture data.
const accessToken = sub => `eyJhbGciOiJSUzI1NiJ9.${btoa(JSON.stringify({ sub })).replace(/=+$/, '')}.fixture`
const actorTokens = new Map(Object.values(ids).map(id => [accessToken(id), id]))
const notification = (id, readAt = null) => ({ id, type: 'NEW_MESSAGE', readAt, createdAt: '2026-12-01T00:00:00Z', data: { conversationId: id } })
const conversation = (id, peerUserId) => ({ id, peerUserId, createdAt: '2026-12-01T00:00:00Z' })
const pageZeroConversations = Array.from({ length: 20 }, (_, index) => conversation(
  `10000000-0000-4000-8000-${String(index + 1).padStart(12, '0')}`,
  `20000000-0000-4000-8000-${String(index + 1).padStart(12, '0')}`,
))

function installApiMocks() {
  const originals = {
    get: api.get, post: api.post, put: api.put, patch: api.patch, delete: api.delete,
    head: api.head, options: api.options, request: api.request, adapter: api.defaults.adapter,
  }
  const rows = []
  const calls = []
  let failNextNotificationPage = false
  const failClosed = (method, path) => { throw new Error(`Unexpected API request: ${method.toUpperCase()} ${path ?? ''}`) }
  api.get = async (path, config = {}) => {
    const page = config.params?.page
    if (path === '/api/v1/notifications') {
      if (page === 0) {
        if (failNextNotificationPage) {
          failNextNotificationPage = false
          throw new Error('Temporary notification page failure')
        }
        return { data: Array.from({ length: 20 }, (_, index) => notification(`notice-${index}`, index < 5 ? null : '2026-11-30T00:00:00Z')) }
      }
      if (page === 1) return { data: [notification('notice-19'), notification('notice-20')] }
    }
    if (path === '/api/v1/notifications/unread-count') return { data: { count: 7 } }
    if (path === '/api/v1/conversations') {
      if (config.signal?.aborted) throw new DOMException('Aborted', 'AbortError')
      const actor = actorTokens.get(tokenStore.access)
      calls.push({ actor, page })
      if (actor === ids.a && page === 0) return { data: pageZeroConversations }
      if (actor === ids.a && page === 1) {
        const pending = deferred()
        rows.push({ actor, page, pending, signal: config.signal })
        return pending.promise
      }
      if (actor === ids.b && page === 0) return { data: [conversation(ids.c, ids.a)] }
      if (actor === ids.b && page === 1) return { data: [] }
    }
    return failClosed('get', path)
  }
  api.post = async path => {
    const actor = actorTokens.get(tokenStore.access)
    if (path === '/api/v1/chat-token' && actor) return { data: { token: `firebase-${actor}` } }
    return failClosed('post', path)
  }
  for (const method of ['put', 'patch', 'delete', 'head', 'options']) {
    api[method] = async path => failClosed(method, path)
  }
  api.request = async config => failClosed(config?.method ?? 'get', config?.url)
  api.defaults.adapter = async config => failClosed(config?.method ?? 'get', config?.url)
  return {
    rows,
    calls,
    failNextNotificationPage: () => { failNextNotificationPage = true },
    restore: () => {
      Object.assign(api, Object.fromEntries(Object.entries(originals).filter(([key]) => key !== 'adapter')))
      api.defaults.adapter = originals.adapter
    },
  }
}

async function mount(path) {
  const rootNode = document.getElementById('app')
  const root = createRoot(rootNode)
  const router = createMemoryRouter(routeConfig, { initialEntries: [path] })
  root.render(<RouterProvider router={router} />)
  return { root, router }
}

async function assertApiMocksFailClosed() {
  const probes = [
    () => api.get('/unexpected'), () => api.post('/unexpected'), () => api.put('/unexpected'),
    () => api.patch('/unexpected'), () => api.delete('/unexpected'), () => api.head('/unexpected'),
    () => api.options('/unexpected'), () => api.request({ method: 'get', url: '/unexpected' }),
    () => api({ method: 'get', url: '/unexpected' }),
  ]
  const results = await Promise.all(probes.map(probe => Promise.resolve().then(probe).then(
    () => null,
    error => error?.message,
  )))
  assert(results.every(message => message?.startsWith('Unexpected API request:')), 'All unexpected API entry points fail closed')
}

async function notificationsScenario() {
  const mocks = installApiMocks()
  mocks.failNextNotificationPage()
  tokenStore.set(accessToken(ids.c))
  resetNotifications()
  resetConversations()
  const { root, router } = await mount('/notifications')
  await pause(350)
  assert(router.state.location.pathname === '/notifications', 'Production protected Notifications route accepts the authenticated fixture session')
  assert(document.querySelector('[role="alert"]')?.textContent.includes('Notifications are temporarily unavailable.'), 'Notification load failure is visible')
  const retry = [...document.querySelectorAll('button')].find(button => button.textContent.trim() === 'Retry')
  assert(retry, 'Failed first page exposes retry')
  retry.click()
  await pause(250)
  assert(!document.querySelector('[role="alert"]')?.textContent.includes('Notifications are temporarily unavailable.'), 'Successful retry clears the notification load error')
  assert(getNotifications().length === 20, 'Notifications page renders page zero')
  assert(getNotificationUnreadCountState().count === 7, 'Unread count comes from its separate endpoint')
  assert(getNotificationUnreadCountState().actorId === ids.c, 'Unread count is scoped to the session subject')
  const more = [...document.querySelectorAll('button')].find(button => button.textContent.trim() === 'Load more')
  assert(more, 'Notifications exposes load more')
  more.click()
  await pause(250)
  assert(getNotifications().length === 21, 'Notification page one deduplicates overlapping page-zero item')
  assert(document.querySelectorAll('[data-notification-id]').length === 21, 'Notifications page renders accumulated rows')
  await assertApiMocksFailClosed()
  root.unmount(); router.dispose(); tokenStore.clear(); mocks.restore()
}

async function messagingScenario() {
  const mocks = installApiMocks()
  tokenStore.set(accessToken(ids.a))
  resetConversations(); resetMessagingView()
  const { root, router } = await mount('/messaging')
  await pause(350)
  assert(router.state.location.pathname === '/messaging', 'Production protected Messaging route accepts the authenticated fixture session')
  assert(mocks.calls.some(item => item.actor === ids.a && item.page === 0), 'Messaging requests page-zero conversations')
  assert(mocks.calls.some(item => item.actor === ids.a && item.page === 1), 'Messaging drains page-one conversations')
  const firstPending = mocks.rows.find(item => item.actor === ids.a && item.page === 1)
  assert(firstPending, 'Messaging requests page one')

  tokenStore.set(accessToken(ids.b))
  await pause(350)
  assert(getConversations().length === 1 && getConversations()[0].id === ids.c, 'Actor switch replaces conversation store with the new session')
  firstPending.pending.resolve({ data: [pageZeroConversations[19], conversation(ids.b, ids.c)] })
  await pause(250)
  assert(!getConversations().some(item => item.id === ids.b), 'Late page from prior actor cannot overwrite current conversations')
  assert(firstPending.signal.aborted, 'Actor switch aborts the previous conversation request')
  const rendered = document.querySelectorAll('.messaging-conversation')
  assert(rendered.length === 1 && rendered[0].textContent.includes('TutorNET member'), 'Mounted Messaging renders the current actor conversation after the late response')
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

run().then(checks => {
  const output = document.createElement('pre'); output.id = 'browser-results'; output.textContent = JSON.stringify({ success: true, checks }); document.body.append(output)
}).catch(error => {
  const output = document.createElement('pre'); output.id = 'browser-results'; output.textContent = JSON.stringify({ success: false, error: error.message }); document.body.append(output)
})
