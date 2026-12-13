// Real Home and Find Requests pages in Vite's non-test mode. Only the HTTP adapter is
// scripted: the router, authenticated viewer resolution, paged hooks and rendered UI are real.
import { createRoot } from 'react-dom/client'
import { AxiosError } from 'axios'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { api, tokenStore } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import '@/app/index.css'

const USER = '11111111-1111-4111-8111-111111111111'
const b64url = value => btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
const TOKEN = `${b64url({ alg: 'RS256' })}.${b64url({ sub: USER, roles: ['LEARNER', 'TUTOR'], aud: 'tutornet-api' })}.signature`
const now = '2026-12-01T12:00:00Z'
const feedItem = (itemId, sourceId) => ({ itemId, itemType: 'SOCIAL_POST', sourceId, publishedAt: now })
const opportunity = id => ({ id, opportunityId: id, title: `Browser request ${id}`, status: 'OPEN', subjectId: 'math', gradeId: '8', areaIds: [], modes: ['ONLINE'] })
const feedPages = {
  first: { items: [feedItem('feed-1', 'post-1')], nextCursor: 'feed-page-1', hasMore: true },
  second: { items: [feedItem('feed-1', 'post-1'), feedItem('feed-2', 'post-2')], nextCursor: null, hasMore: false },
}
const searchPages = {
  0: { items: [opportunity('request-1')], page: 0, size: 5, hasNext: true },
  1: { items: [opportunity('request-1'), opportunity('request-2')], page: 1, size: 5, hasNext: false },
}
const log = []
const profile = {
  profileId: '22222222-2222-4222-8222-222222222222', userId: USER, fullName: 'Browser Learner',
  onboardingStatus: 'COMPLETED', bio: '', avatarUrl: null, location: null, educations: [],
  learner: { currentGrade: 'Grade 8', visibility: 'PUBLIC', missingFields: [] },
  tutor: { verificationStatus: 'VERIFIED', subjects: [], gradeIds: [], areaIds: [], modes: [] },
  createdAt: now, updatedAt: now,
}

api.defaults.adapter = async config => {
  const method = config.method.toUpperCase()
  const url = new URL(config.url, 'http://app.test')
  for (const [key, value] of Object.entries(config.params ?? {})) {
    if (value != null) url.searchParams.set(key, String(value))
  }
  const path = url.pathname
  log.push(`${method} ${path}${url.search}`)
  let data
  if (method === 'GET' && path === '/api/v1/users/me') data = { userId: USER, email: 'learner@example.test', roles: ['LEARNER', 'TUTOR'] }
  else if (method === 'GET' && path === '/api/v1/profiles/me') data = profile
  else if (method === 'GET' && path === '/api/v1/feed') data = url.searchParams.get('cursor') === 'feed-page-1' ? feedPages.second : feedPages.first
  else if (method === 'GET' && path === '/api/v1/search/opportunities') data = searchPages[Number(url.searchParams.get('page') ?? 0)]
  else if (path.startsWith('/api/v1/client-logs')) data = {}
  else {
    const response = { status: 404, statusText: '', headers: {}, config, data: { code: 'RESOURCE_NOT_FOUND' } }
    throw new AxiosError('Unexpected browser fixture request: ' + method + ' ' + path, 'ERR_BAD_RESPONSE', config, null, response)
  }
  return { status: 200, statusText: 'OK', headers: {}, config, data }
}

const yieldTask = () => new Promise(resolve => {
  const channel = new MessageChannel()
  channel.port1.onmessage = () => { channel.port1.close(); channel.port2.close(); resolve() }
  channel.port2.postMessage(null)
})
const waitFor = async (read, label) => {
  for (let attempt = 0; attempt < 4000; attempt += 1) {
    const value = read()
    if (value) return value
    await yieldTask()
  }
  throw new Error('Timed out waiting for ' + label)
}
const assert = (condition, message) => { if (!condition) throw new Error(message) }
const button = label => [...document.querySelectorAll('button')].find(item => item.textContent.trim() === label)
const count = text => [...document.querySelectorAll('main *, article, section')].filter(item => item.children.length === 0 && item.textContent.trim() === text).length
const mount = async path => {
  queryClient.clear()
  const router = createMemoryRouter(routeConfig, { initialEntries: [path] })
  const root = createRoot(document.getElementById('root'))
  root.render(<RouterProvider router={router} />)
  await waitFor(() => document.querySelector('main'), `route ${path}`)
  return () => { root.unmount(); router.dispose() }
}

async function run() {
  tokenStore.set(TOKEN, null)
  const checks = []
  let unmount = await mount('/')
  await waitFor(() => count('Source post-1') === 1, 'Home Feed page 0')
  assert(log.some(item => item === 'GET /api/v1/feed?limit=20'), 'Initial Feed request must use the authenticated viewer and page 0')
  button('Load more').click()
  await waitFor(() => count('Source post-2') === 1 && !button('Load more'), 'Home Feed completion')
  assert(count('Source post-1') === 1, 'Overlapping Feed item must render only once')
  assert(log.some(item => item === 'GET /api/v1/feed?limit=20&cursor=feed-page-1'), 'Feed Load more must request the returned cursor')
  checks.push('Home Feed page 0, duplicate page 1 item, Load more and completion')
  unmount()

  unmount = await mount('/find-requests')
  await waitFor(() => count('Browser request request-1') === 1, 'Find Requests page 0')
  assert(log.some(item => item === 'GET /api/v1/search/opportunities?page=0&size=5'), 'Find Requests must request page 0')
  button('Load more').click()
  await waitFor(() => count('Browser request request-2') === 1 && !button('Load more'), 'Find Requests completion')
  assert(count('Browser request request-1') === 1, 'Overlapping Search item must render only once')
  assert(log.some(item => item === 'GET /api/v1/search/opportunities?page=1&size=5'), 'Search Load more must request page 1')
  checks.push('Find Requests page 0, duplicate page 1 item, Load more and completion')
  unmount()
  tokenStore.clear()
  return checks
}

run().then(checks => {
  const output = document.createElement('pre')
  output.id = 'browser-results'
  output.textContent = JSON.stringify({ success: true, checks })
  document.body.append(output)
}).catch(error => {
  const output = document.createElement('pre')
  output.id = 'browser-results'
  output.textContent = JSON.stringify({ success: false, error: error.message, log, body: document.body.innerText })
  document.body.append(output)
})
