// Real-browser checks for My Requests on the Marketplace API (Phase 2C.1): loading, list from
// /opportunities/mine with Skill names (incl. an inactive subject), fee shown only when stored,
// Edit/Close offered only for OPEN requests, details, error + retry (never an empty list), empty state, refresh after
// Create, TUTOR-only session, account switch without cache leaks, and layout at 390/768/1440.
// Only the Axios adapter is replaced (a scripted Marketplace + Skill backend); the app is real.
import { createRoot } from 'react-dom/client'
import { AxiosError } from 'axios'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { QueryProvider } from '@/app/providers/QueryProvider'
import { api, tokenStore } from '@/shared/api'
import { queryClient as appQueryClient } from '@/shared/api/queryClient'
import { getOpportunities } from '@/entities/opportunity'
import '@/app/index.css'

const USER_A = '11111111-1111-4111-8111-111111111111'
const USER_B = '22222222-2222-4222-8222-222222222222'
const MATH = '5a1e0f2c-3d4b-4c6a-8e9f-0a1b2c3d4e5f'
const OLD = '5a1e0f2c-3d4b-4c6a-8e9f-0a1b2c3d4e60'
const G10 = '6b2f1a3d-4e5c-4d7b-9f0a-1b2c3d4e5f60'
const b64url = value => btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
const token = (sub, roles) => `${b64url({ alg: 'RS256' })}.${b64url({ sub, roles, aud: 'tutornet-api' })}.signature`
const assert = (value, message) => { if (!value) throw new Error(message) }
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms))
const yieldTask = () => new Promise(resolve => { const channel = new MessageChannel(); channel.port1.onmessage = () => resolve(); channel.port2.postMessage(null) })
async function until(check, message, iterations = 400_000) {
  document.title = `waiting: ${message}`
  for (let attempt = 0; attempt < iterations; attempt += 1) {
    if (check()) return
    await (attempt % 50 === 49 ? sleep(1) : yieldTask())
  }
  throw new Error(`Timed out: ${message}`)
}

const opportunity = (id, learner, changes = {}) => ({
  id, learnerUserId: learner, subjectId: MATH, gradeId: G10, title: `Request ${id.slice(0, 4)}`, description: 'Ôn thi học kỳ',
  teachingMode: 'BOTH', province: 'Đà Nẵng', district: 'Hải Châu', onlinePlatform: 'Google Meet', sessionsPerWeek: null,
  tutorRequirements: null, feeAmount: null, feeUnit: null, feeNegotiable: false, expectedStartDate: null,
  timePreferences: [{ dayOfWeek: 'MONDAY', startTime: '18:00:00', endTime: '20:00:00' }], status: 'OPEN',
  createdAt: '2026-11-28T03:00:00Z', updatedAt: '2026-11-28T03:00:00Z', ...changes,
})
let server
let log
function resetServer() {
  server = {
    mine: {
      [USER_A]: [
        opportunity('a0000001-0000-4000-8000-000000000001', USER_A, { title: 'Toán lớp 10 — buổi tối', createdAt: '2026-11-29T03:00:00Z' }),
        opportunity('a0000002-0000-4000-8000-000000000002', USER_A, { title: 'Lý cũ', subjectId: OLD, status: 'CLOSED', feeAmount: 200000, feeUnit: 'SESSION', feeNegotiable: true }),
        opportunity('a0000003-0000-4000-8000-000000000003', USER_A, { title: 'Đã huỷ', status: 'CANCELLED', createdAt: '2026-11-20T03:00:00Z' }),
      ],
      [USER_B]: [],
    },
    failMine: 0,
  }
  log = []
}
const currentUser = config => JSON.parse(atob(String(config.headers?.Authorization ?? '').split('.')[1]?.replace(/-/g, '+').replace(/_/g, '/') ?? 'e30=')).sub
function answer(method, path, config) {
  if (method === 'GET' && path === '/api/v1/subjects') return { status: 200, data: [
    { id: MATH, code: 'MATH', name: 'Math', status: 'ACTIVE' }, { id: OLD, code: 'OLD_PHYSICS', name: 'Old Physics', status: 'INACTIVE' },
  ].filter(item => config.params?.activeOnly === false || item.status === 'ACTIVE') }
  if (method === 'GET' && path === '/api/v1/grades') return { status: 200, data: [{ id: G10, code: 'GRADE_10', name: 'Grade 10', sortOrder: 10, status: 'ACTIVE' }] }
  if (method === 'GET' && path === '/api/v1/opportunities/mine') {
    if (server.failMine > 0) { server.failMine -= 1; return { status: 500, data: { code: 'INTERNAL_ERROR' } } }
    return { status: 200, data: server.mine[currentUser(config)] ?? [] }
  }
  if (method === 'POST' && path === '/api/v1/opportunities') {
    const body = JSON.parse(config.data)
    const created = opportunity('a0000009-0000-4000-8000-000000000009', currentUser(config), { ...body, createdAt: '2026-11-29T09:00:00Z' })
    server.mine[currentUser(config)] = [created, ...(server.mine[currentUser(config)] ?? [])]
    return { status: 201, data: created }
  }
  return { status: 404, data: { code: 'RESOURCE_NOT_FOUND' } }
}
api.defaults.adapter = async config => {
  const method = config.method.toUpperCase()
  const path = new URL(config.url, 'http://app.test').pathname
  log.push(`${method} ${path}`)
  await sleep(5)
  const reply = answer(method, path, config)
  const response = { status: reply.status, statusText: '', headers: {}, config, data: reply.data }
  if (reply.status >= 400) throw new AxiosError('Request failed', 'ERR_BAD_RESPONSE', config, null, response)
  return response
}
const mineCalls = () => log.filter(entry => entry === 'GET /api/v1/opportunities/mine').length

async function mount(frame) {
  const doc = frame.contentDocument
  doc.body.innerHTML = '<div id="app"></div>'
  doc.head.innerHTML = '<style>' + document.querySelector('style').textContent + '</style>'
  const router = createMemoryRouter(routeConfig, { initialEntries: ['/my-requests'] })
  const root = createRoot(doc.getElementById('app'))
  root.render(<QueryProvider><RouterProvider router={router} /></QueryProvider>)
  const win = frame.contentWindow
  const text = () => doc.body.textContent
  const button = label => [...doc.querySelectorAll('button')].find(el => el.textContent.trim() === label)
  const cards = () => [...doc.querySelectorAll('[data-request-id]')]
  const press = label => { const el = button(label); if (!el) throw new Error(`No button "${label}": ${text().slice(0, 400)}`); el.click() }
  const close = () => { root.unmount(); router.dispose() }
  return { doc, win, text, button, cards, press, close, router }
}

async function listAndDetails(frame, width) {
  resetServer()
  tokenStore.set(token(USER_A, ['LEARNER']), 'r'.repeat(43))
  appQueryClient.clear()
  const localBefore = JSON.stringify(getOpportunities())
  const page = await mount(frame)
  const { doc, text, cards, press } = page
  await until(() => doc.querySelector('[aria-label="Loading your requests"]') || cards().length, 'loading state or list')
  await until(() => cards().length === 3, `three requests: ${text().slice(0, 300)}`)
  const titles = cards().map(card => card.querySelector('h2').textContent)
  assert(titles[0].includes('Toán lớp 10') && titles[2].includes('Đã huỷ'), `newest first: ${titles}`)
  const first = cards()[0]
  assert(first.textContent.includes('Math') && first.textContent.includes('Grade 10') && first.textContent.includes('Hybrid'), 'catalog names and mode')
  assert(first.textContent.includes('Hải Châu, Đà Nẵng · Google Meet') && first.textContent.includes('Mon · 18:00–20:00'), 'location and schedule from the response')
  assert(/Fee\s*Not specified/.test(first.textContent) && !/₫|VND|\d+k\b/.test(first.textContent), 'no made-up fee when feeAmount is null')
  const closedCard = cards()[1]
  assert(closedCard.textContent.includes('Old Physics (no longer offered)'), 'inactive subject keeps its stored name')
  assert(closedCard.textContent.includes('200,000 / session (negotiable)'), 'a stored fee is shown as stored')
  assert(cards().map(card => card.querySelector('[data-request-status]').textContent).join(',') === 'Open,Closed,Cancelled', 'statuses from the response')
  const edit = [...first.querySelectorAll('button')].find(el => el.textContent.trim() === 'Edit Request')
  const closeButton = [...first.querySelectorAll('button')].find(el => el.textContent.trim() === 'Close Request')
  assert(edit && !edit.disabled && closeButton && !closeButton.disabled, 'Edit and Close are offered for an OPEN request')
  assert(![...closedCard.querySelectorAll('button')].some(el => ['Edit Request', 'Close Request'].includes(el.textContent.trim())), 'no Edit/Close for a closed request')
  assert(text().includes('All requests3') || /All requests\s*3/.test(text()), 'summary counts real data')
  press('Cancelled')
  await until(() => cards().length === 1 && cards()[0].textContent.includes('Đã huỷ'), 'status filter')
  press('All Requests')
  await until(() => cards().length === 3, 'all again')
  ;[...cards()[0].querySelectorAll('button')].find(el => el.textContent.trim() === 'View Details').click()
  await until(() => doc.querySelector('dialog[open]')?.textContent.includes('Ôn thi học kỳ'), 'details dialog')
  assert(![...doc.querySelectorAll('dialog[open] button')].some(el => el.textContent.trim() === 'Edit Request'), 'the details dialog offers no edit')
  doc.querySelector('dialog[open] [aria-label="Close dialog"]')?.click() ?? press('Close')
  await until(() => !doc.querySelector('dialog[open]'), 'details closed')
  assert(doc.documentElement.scrollWidth <= width + 1, `no horizontal overflow at ${width}px (${doc.documentElement.scrollWidth})`)

  // Create from My Requests → the list is refetched and shows the new request.
  const before = mineCalls()
  press('Create Request')
  await until(() => doc.querySelector(`#request-subject option[value="${MATH}"]`) && doc.querySelector(`#request-grade option[value="${G10}"]`), 'create form with catalog')
  const fill = (id, value) => { const el = doc.getElementById(id); const proto = el instanceof page.win.HTMLTextAreaElement ? page.win.HTMLTextAreaElement.prototype : el instanceof page.win.HTMLSelectElement ? page.win.HTMLSelectElement.prototype : page.win.HTMLInputElement.prototype; Object.getOwnPropertyDescriptor(proto, 'value').set.call(el, value); el.dispatchEvent(new page.win.Event(el instanceof page.win.HTMLSelectElement ? 'change' : 'input', { bubbles: true })) }
  fill('request-subject', MATH); fill('request-grade', G10); fill('request-title', 'Mới tạo từ My Requests'); fill('request-description', 'Mô tả')
  ;[...doc.querySelectorAll('dialog[open] button')].find(el => el.textContent.trim() === 'Tue').click()
  ;[...doc.querySelectorAll('dialog[open] button')].find(el => el.textContent.trim() === 'Morning').click()
  await until(() => !doc.querySelector('dialog[open] button[type="submit"]').disabled, 'submit enabled')
  doc.querySelector('dialog[open] button[type="submit"]').click()
  await until(() => text().includes('posted.') || doc.querySelector('dialog[open] [aria-invalid="true"], dialog[open] [role="alert"]'), 'create finished')
  assert(text().includes('Tutoring request "Mới tạo từ My Requests" posted.'), `create failed: ${[...doc.querySelectorAll('dialog[open] [aria-invalid="true"]')].map(el => el.id).join(',')} ${doc.querySelector('dialog[open] [role="alert"]')?.textContent ?? ''} log=${log.slice(-4).join(';')}`)
  await until(() => cards().length === 4 && cards()[0].textContent.includes('Mới tạo từ My Requests'), 'new request appears after create')
  assert(mineCalls() > before, '/mine refetched after create')
  assert(JSON.stringify(getOpportunities()) === localBefore, 'real requests never touch the local mock store')

  // Account switch: B must never see A's cached list.
  tokenStore.set(token(USER_B, ['LEARNER']), 's'.repeat(43))
  await until(() => text().includes('Create your first request'), 'B sees the empty state')
  assert(cards().length === 0 && !text().includes('Toán lớp 10'), 'no request of A after switching to B')
  page.close()
}

async function errorAndRetry(frame) {
  resetServer()
  server.failMine = 3 // the list query retries 5xx twice
  tokenStore.set(token(USER_A, ['LEARNER']), 'r'.repeat(43))
  appQueryClient.clear()
  const page = await mount(frame)
  await until(() => page.text().includes('Couldn’t load your requests'), 'error state')
  assert(!page.text().includes('Create your first request') && page.cards().length === 0, 'an error is not an empty list')
  page.press('Try again')
  await until(() => page.cards().length === 3, 'retry loads the list')
  page.close()
}

async function tutorOnly(frame) {
  resetServer()
  tokenStore.set(token(USER_B, ['TUTOR']), 't'.repeat(43))
  appQueryClient.clear()
  const before = mineCalls()
  // The account mode follows the token roles: a TUTOR-only session is in Tutor mode and the route
  // guard sends /my-requests to Find Requests.
  const page = await mount(frame)
  await until(() => page.router.state.location.pathname === '/find-requests', 'tutor-only redirect')
  await sleep(50)
  assert(mineCalls() === before, 'no /mine call for a TUTOR-only session')
  assert(!page.button('Create Request'), 'no Create Request for a TUTOR-only session')
  page.close()
  // A session with neither role stays in Learner mode, so the page explains the missing role itself.
  tokenStore.set(token(USER_B, ['ADMIN']), 'a'.repeat(43))
  appQueryClient.clear()
  const other = await mount(frame)
  await until(() => other.text().includes('Learner role required'), 'missing-role message')
  await sleep(50)
  assert(mineCalls() === before, 'no /mine call without the Learner role')
  assert(!other.button('Create Request'), 'no Create Request without the Learner role')
  other.close()
}

async function run() {
  localStorage.clear(); sessionStorage.clear()
  const checks = []
  for (const width of [390, 768, 1440]) {
    const frame = document.createElement('iframe'); frame.style.cssText = `width:${width}px;height:1000px;border:0`; document.body.append(frame)
    await listAndDetails(frame, width)
    if (width === 1440) { await errorAndRetry(frame); await tutorOnly(frame) }
    frame.remove(); checks.push(width)
  }
  tokenStore.clear()
  return { success: true, checks }
}
run().then(result => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify(result); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.stack }); document.body.append(pre) })
