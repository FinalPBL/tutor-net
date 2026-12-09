import { createRoot } from 'react-dom/client'
import { MemoryRouter } from 'react-router-dom'
import { Composer } from '@/widgets/home-feed/ui/Composer'
import { getPostsForFeed } from '@/features/feed'
import { getVisibleRequests, INITIAL_OPPORTUNITY_FILTERS } from '@/features/opportunity-filter'
import { api, tokenStore } from '@/shared/api'
import '@/app/index.css'

const account = { id: '123e4567-e89b-42d3-a456-426614174000', name: 'Browser Learner', initials: 'BL', roles: ['learner', 'tutor'], location: 'Da Nang' }
const subject = { id: '123e4567-e89b-42d3-a456-426614174001', name: 'Math' }
const grade = { id: '123e4567-e89b-42d3-a456-426614174002', name: 'Grade 8' }
const opportunityId = '123e4567-e89b-42d3-a456-426614174003'
const token = `fixture.${btoa(JSON.stringify({ sub: account.id }))}.fixture`
const writes = []
const unexpectedRequests = []
localStorage.clear()
tokenStore.set(token)
api.defaults.adapter = async config => {
  const request = `${config.method} ${config.url}`
  const response = (data, status = 200) => ({ data, status, headers: {}, config })
  if (request === 'get /api/v1/subjects') return response([subject])
  if (request === 'get /api/v1/grades') return response([grade])
  if (request === 'get /api/v1/users/me') return response({ userId: account.id, email: 'learner@example.test', roles: ['LEARNER'] })
  if (request === 'get /api/v1/profiles/me') return response({ userId: account.id, fullName: account.name })
  if (request === 'post /api/v1/opportunities' && config.headers.get('Authorization') === `Bearer ${token}`) {
    const data = JSON.parse(config.data)
    writes.push(data)
    const createdAt = '2026-12-09T00:00:00Z'
    return response({ ...data, id: opportunityId, learnerUserId: account.id, status: 'OPEN', createdAt, updatedAt: createdAt }, 201)
  }
  unexpectedRequests.push(request)
  throw new Error(`Unexpected composer request: ${request}`)
}
createRoot(document.getElementById('root')).render(<MemoryRouter><Composer user={account} /></MemoryRouter>)

const pause = () => new Promise(resolve => setTimeout(resolve, 25))
async function waitFor(read) {
  for (let attempt = 0; attempt < 200; attempt++) {
    const value = read()
    if (value) return value
    await pause()
  }
  throw new Error('Timed out waiting for browser state: ' + read.toString())
}
const button = label => [...document.querySelectorAll('button')].find(item => item.textContent.trim() === label && !item.closest('dialog:not([open])'))
const modalButton = label => [...document.querySelectorAll('dialog[open] button')].find(item => item.textContent.trim() === label)
const assert = (value, message) => { if (!value) throw new Error(message) }
function setValue(element, value) {
  assert(element, `Missing form control for value ${value}`)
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
  requestTrigger.click()
  await waitFor(() => document.querySelector(`#request-subject option[value="${subject.id}"]`))
  const submit = modalButton('Create request')
  assert(submit.disabled, 'Incomplete request must disable submit')
  setValue(document.querySelector('#request-subject'), subject.id)
  setValue(document.querySelector('#request-grade'), grade.id)
  setValue(document.querySelector('#request-fee'), '150000')
  button('Mon').click()
  button('Evening').click()
  await waitFor(() => !submit.disabled)
  submit.click()
  await waitFor(() => document.querySelector('[role="status"]')?.textContent.includes('Tutoring request created.'))
  assert(writes.length === 1 && writes[0].subjectId === subject.id && writes[0].gradeId === grade.id, 'One create uses the selected Skill UUIDs')
  assert(writes[0].feeAmount === 150000 && writes[0].feeUnit === 'SESSION', 'Create sends one fee per session')
  assert(!('province' in writes[0]) && !('district' in writes[0]), 'Location may be omitted')
  const requestPost = getPostsForFeed().find(post => post.request?.id === opportunityId)
  assert(requestPost?.request.status === 'OPEN' && requestPost.request.learnerUserId === account.id, 'The fixture feed retains the Marketplace ID and owner')
  assert(account.roles.join(',') === 'learner,tutor', 'Creating a request preserves assigned roles')
  const requests = getVisibleRequests(getPostsForFeed().filter(post => post.request), [], INITIAL_OPPORTUNITY_FILTERS)
  assert(requests.some(post => post.request.id === requestPost.request.id), 'Request must appear in Find Requests')
  checks.push('request modal validation, focus trap/restore, create and shared list')

  setValue(document.querySelector('#post-content'), 'Browser study note')
  await waitFor(() => button('Post'))
  button('Post').click()
  await waitFor(() => getPostsForFeed()[0].content === 'Browser study note')
  await waitFor(() => !document.querySelector('textarea'))
  checks.push('social post at feed top and composer reset')
  assert(unexpectedRequests.length === 0, `Unexpected API calls: ${unexpectedRequests.join(', ')}`)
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
  output.textContent = JSON.stringify({ success: false, error: error.stack })
  document.body.append(output)
})
