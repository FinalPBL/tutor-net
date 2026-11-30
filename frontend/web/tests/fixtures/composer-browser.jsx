import { createRoot } from 'react-dom/client'
import { AxiosError } from 'axios'
import { MemoryRouter } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { api } from '@/shared/api'
import { Composer } from '@/widgets/home-feed/ui/Composer'
import { getPostsForFeed } from '@/features/feed'
import { getOpportunities } from '@/entities/opportunity'
import '@/app/index.css'

// Create Tutor Request posts to the Marketplace API and reads the Skill catalog. Only the Axios
// adapter is replaced by a scripted Skill + Marketplace backend; the app code is real.
const SUBJECT = { id: '5a1e0f2c-3d4b-4c6a-8e9f-0a1b2c3d4e5f', code: 'MATH', name: 'Math', status: 'ACTIVE' }
const GRADE = { id: '6b2f1a3d-4e5c-4d7b-9f0a-1b2c3d4e5f60', code: 'GRADE_8', name: 'Grade 8', sortOrder: 8, status: 'ACTIVE' }
const posted = []
// One-shot failures: the first subjects read fails (503), the first create answers 422 `skill`.
const SUBJECTS_DOWN = { status: 503, data: { code: 'SERVICE_UNAVAILABLE' } }
let subjectsDown = 0 // remaining failed subject reads (the query retries 5xx twice)
const failOnce = {
  'POST /api/v1/opportunities': { status: 422, data: { code: 'VALIDATION_FAILED', fieldErrors: [{ field: 'skill', code: 'VALIDATION_FAILED', message: 'Subject and grade must both be active Skill resources' }] } },
}
api.defaults.adapter = async config => {
  const method = config.method.toUpperCase()
  const path = new URL(config.url, 'http://app.test').pathname
  await new Promise(resolve => setTimeout(resolve, 10))
  let reply = { status: 404, data: { code: 'RESOURCE_NOT_FOUND' } }
  const key = `${method} ${path}`
  if (key === 'GET /api/v1/subjects' && subjectsDown > 0) {
    subjectsDown -= 1
    throw new AxiosError('Request failed', 'ERR_BAD_RESPONSE', config, null, { ...SUBJECTS_DOWN, statusText: '', headers: {}, config })
  }
  if (failOnce[key]) {
    reply = failOnce[key]
    delete failOnce[key]
    if (method === 'POST') posted.push(JSON.parse(config.data))
    const response = { status: reply.status, statusText: '', headers: {}, config, data: reply.data }
    throw new AxiosError('Request failed', 'ERR_BAD_RESPONSE', config, null, response)
  }
  if (method === 'GET' && path === '/api/v1/subjects') reply = { status: 200, data: [SUBJECT] }
  if (method === 'GET' && path === '/api/v1/grades') reply = { status: 200, data: [GRADE] }
  if (method === 'POST' && path === '/api/v1/opportunities') {
    const body = JSON.parse(config.data)
    posted.push(body)
    reply = { status: 201, data: { ...body, id: '7c3a2b4e-5f6d-4e8c-8a1b-2c3d4e5f6071', learnerUserId: 'browser-learner', status: 'OPEN', feeNegotiable: false, timePreferences: body.timePreferences ?? [], createdAt: '2026-11-29T00:00:00Z', updatedAt: '2026-11-29T00:00:00Z' } }
  }
  const response = { status: reply.status, statusText: '', headers: {}, config, data: reply.data }
  if (reply.status >= 400) throw new AxiosError('Request failed', 'ERR_BAD_RESPONSE', config, null, response)
  return response
}

// A signed-in Learner session: the create form is offered only when the Identity token has LEARNER.
const b64url = value => btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
localStorage.setItem('access_token', `${b64url({ alg: 'RS256' })}.${b64url({ sub: 'browser-learner', roles: ['LEARNER'] })}.signature`)
// The token decides the account mode (Phase 2D): a Learner session gets the request entry point.
const account = { id: 'browser-learner', name: 'Browser Learner', initials: 'BL', roles: ['learner', 'tutor'], location: 'Da Nang' }
const queryClient = new QueryClient({ defaultOptions: { queries: { retry: false } } })
createRoot(document.getElementById('root')).render(<QueryClientProvider client={queryClient}><MemoryRouter><Composer user={account} /></MemoryRouter></QueryClientProvider>)

const pause = () => new Promise(resolve => setTimeout(resolve, 25))
async function waitFor(read, attempts = 200) {
  for (let attempt = 0; attempt < attempts; attempt++) {
    const value = read()
    if (value) return value
    await pause()
  }
  throw new Error('Timed out waiting for browser state: ' + read.toString())
}
const button = label => [...document.querySelectorAll('button')].find(item => item.textContent.trim() === label && !item.closest('dialog:not([open])'))
const assert = (value, message) => { if (!value) throw new Error(message) }
function setValue(element, value) {
  const prototype = element instanceof HTMLTextAreaElement ? HTMLTextAreaElement.prototype : element instanceof HTMLSelectElement ? HTMLSelectElement.prototype : HTMLInputElement.prototype
  Object.getOwnPropertyDescriptor(prototype, 'value').set.call(element, value)
  element.dispatchEvent(new Event(element instanceof HTMLSelectElement ? 'change' : 'input', { bubbles: true }))
}
function selectFile(label, file) {
  const input = document.querySelector('[aria-label="' + label + '"]')
  const transfer = new DataTransfer()
  transfer.items.add(file)
  input.files = transfer.files
  input.dispatchEvent(new Event('change', { bubbles: true }))
}

async function run() {
  const checks = []
  const start = await waitFor(() => [...document.querySelectorAll('button')].find(item => item.textContent.includes('Share what')))
  start.focus()
  const editor = await waitFor(() => document.querySelector('textarea'))
  setValue(editor, 'Draft study tips')
  await waitFor(() => button('Post'))
  editor.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true }))
  await waitFor(() => document.querySelector('dialog[open]'))
  assert(document.querySelector('dialog[open]').textContent.includes('Discard this post?'), 'Esc must ask about unsaved content')
  button('Keep editing').click()
  await waitFor(() => !document.querySelector('dialog[open]'))
  assert(document.querySelector('textarea').value === 'Draft study tips', 'Keep editing must preserve text')
  button('Cancel').click()
  await waitFor(() => button('Discard'))
  button('Discard').click()
  await waitFor(() => !document.querySelector('textarea'))
  checks.push('expand, Esc, unsaved confirm, keep editing, discard')

  const photoInput = document.querySelector('[aria-label="Choose photos"]')
  photoInput.focus()
  assert(document.activeElement === photoInput, 'File input must be keyboard reachable')
  selectFile('Choose photos', new File(['mock photo'], 'lesson.png', { type: 'image/png' }))
  await waitFor(() => document.querySelector('progress'))
  await waitFor(() => !document.querySelector('progress'))
  assert(document.querySelector('img[alt="lesson.png"]'), 'Photo preview must appear')
  const removePhoto = document.querySelector('[aria-label="Remove attachment: lesson.png"]')
  assert(removePhoto.getBoundingClientRect().height === 40, 'Photo remove hit area must be 40px')
  removePhoto.click()
  await waitFor(() => !document.querySelector('img[alt="lesson.png"]'))
  selectFile('Choose PDF documents', new File(['%PDF mock'], 'notes.pdf', { type: 'application/pdf' }))
  await waitFor(() => document.querySelector('progress'))
  await waitFor(() => !document.querySelector('progress'))
  const removeDocument = document.querySelector('[aria-label="Remove attachment: notes.pdf"]')
  assert(removeDocument && removeDocument.getBoundingClientRect().height === 40, 'Document remove hit area must be 40px')
  removeDocument.click()
  await waitFor(() => !document.querySelector('[aria-label="Remove attachment: notes.pdf"]'))
  checks.push('photo/document progress, previews, removal and keyboard input')

  const requestTrigger = document.querySelector('[aria-label="Create request"]')
  requestTrigger.focus()
  requestTrigger.click()
  const modal = await waitFor(() => document.querySelector('dialog[open]'))
  const outside = document.querySelector('[aria-label="Photo"]')
  outside.focus()
  assert(modal.contains(document.activeElement), 'Modal must trap focus')
  modal.dispatchEvent(new Event('cancel', { cancelable: true }))
  await waitFor(() => !document.querySelector('dialog[open]'))
  assert(document.activeElement === requestTrigger, 'Closing modal must restore trigger focus')
  queryClient.removeQueries()
  subjectsDown = 3
  requestTrigger.click()
  await waitFor(() => button('Try again'), 600) // the catalog read retries 5xx twice (1 s + 2 s) before failing
  assert(document.querySelector('[role="alert"]').textContent.includes('Could not load subjects'), 'A failed catalog read must be reported')
  assert(document.querySelector('#request-subject').disabled && button('Create request').disabled, 'Without a catalog nothing can be chosen or posted')
  button('Try again').click()
  await waitFor(() => document.querySelector('#request-subject option[value="' + SUBJECT.id + '"]'))
  assert(!button('Try again'), 'Retry must clear the catalog error')
  const localBefore = getOpportunities().length
  button('Create request').click()
  await waitFor(() => document.querySelector('#request-title[aria-invalid="true"]'))
  assert(posted.length === 0, 'An incomplete request must not be posted')
  assert(document.querySelector('#request-subject').getAttribute('aria-invalid') === 'true', 'Missing subject must be flagged under the field')
  setValue(document.querySelector('#request-subject'), SUBJECT.id)
  setValue(document.querySelector('#request-grade'), GRADE.id)
  setValue(document.querySelector('#request-title'), '   ')
  setValue(document.querySelector('#request-description'), 'Ôn thi học kỳ môn Toán')
  assert(document.querySelector('#budget-min').matches(':disabled') && document.querySelector('#budget-max').matches(':disabled'), 'Budget is disabled: it cannot be saved yet')
  button('Mon').click()
  button('Evening').click()
  button('Create request').click()
  await waitFor(() => document.querySelector('#request-title[aria-invalid="true"]'))
  assert(posted.length === 0, 'A whitespace-only title must not be posted')
  setValue(document.querySelector('#request-title'), 'Toán lớp 8')
  button('Create request').click()
  await waitFor(() => document.querySelector('#request-subject[aria-invalid="true"]') && document.querySelector('form [role="alert"]'))
  assert(document.querySelector('#request-subject-error').textContent.includes('no longer available'), 'Server `skill` error must appear under Subject')
  assert(document.querySelector('#request-title').value === 'Toán lớp 8' && document.querySelector('#request-description').value === 'Ôn thi học kỳ môn Toán', 'Entered data must survive an API failure')
  setValue(document.querySelector('#request-subject'), SUBJECT.id)
  await waitFor(() => !document.querySelector('#request-subject[aria-invalid="true"]'))
  const submit = button('Create request')
  submit.click()
  submit.click()
  submit.dispatchEvent(new MouseEvent('click', { bubbles: true }))
  await waitFor(() => document.querySelector('[role="status"]')?.textContent.includes('Toán lớp 8'))
  assert(posted.length === 2, 'A double click must post once (one failed + one successful post in total)')
  const body = posted[1]
  assert(body.subjectId === SUBJECT.id && body.gradeId === GRADE.id && body.teachingMode === 'ONLINE', 'Catalog ids and contract mode must be posted')
  assert(body.title === 'Toán lớp 8' && body.description === 'Ôn thi học kỳ môn Toán', 'Unicode text must be posted trimmed')
  assert(JSON.stringify(body.timePreferences) === JSON.stringify([{ dayOfWeek: 'MONDAY', startTime: '18:00:00', endTime: '20:00:00' }]), 'Preferred windows must be posted')
  assert(!('feeAmount' in body) && !('budgetMin' in body) && !('province' in body), 'Only contract fields for the mode may be posted')
  assert(getOpportunities().length === localBefore, 'A posted request must not be copied into local mock data')
  assert(account.roles.join(',') === 'learner,tutor', 'Creating a request preserves assigned roles')
  checks.push('request modal catalog retry, validation, server field errors, single submit and Marketplace create')

  setValue(document.querySelector('#post-content'), 'Browser study note')
  await waitFor(() => button('Post'))
  button('Post').click()
  await waitFor(() => getPostsForFeed()[0].content === 'Browser study note')
  await waitFor(() => !document.querySelector('textarea'))
  checks.push('social post at feed top and composer reset')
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
  output.textContent = JSON.stringify({ success: false, error: error.message })
  document.body.append(output)
})
