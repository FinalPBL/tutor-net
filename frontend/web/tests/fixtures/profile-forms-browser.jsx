// Real-browser regression checks for My Profile and the Learner completion page: several open
// forms with one navigation guard, Save / Cancel / API failures, avatar upload / replace /
// delete, the 403 role answer, and the Edit Profile button at mobile and desktop widths.
// Only the Axios adapter is replaced (a scripted Profile/Identity backend); the app is real.
import { createRoot } from 'react-dom/client'
import { AxiosError } from 'axios'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { api } from '@/shared/api'
import { queryClient as appQueryClient } from '@/shared/api/queryClient'
import '@/app/index.css'

const USER = '11111111-1111-4111-8111-111111111111'
const LOCATION = { id: '33333333-3333-4333-8333-333333333333', province: 'Da Nang', district: 'Hai Chau' }
const b64url = value => btoa(JSON.stringify(value)).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
const TOKEN = `${b64url({ alg: 'RS256' })}.${b64url({ sub: USER, roles: ['LEARNER'], aud: 'tutornet-api' })}.signature`
const PNG = Uint8Array.from(atob('iVBORw0KGgoAAAANSUhEUgAAAAEAAAABCAYAAAAfFcSJAAAADUlEQVR42mNkYPhfDwAChwGA60e6kgAAAABJRU5ErkJggg=='), c => c.charCodeAt(0))
const assert = (value, message) => { if (!value) throw new Error(message) }
const sleep = ms => new Promise(resolve => setTimeout(resolve, ms))
// Headless Chrome runs on virtual time (--virtual-time-budget): while only real work (Blob
// reads, image decoding) is pending, virtual time jumps past timer-based waits. Waiting
// therefore yields through MessageChannel tasks, which do not advance virtual time, with an
// iteration bound instead of a clock. Decoding is covered by profile-validation.test.jsx, so
// here it resolves at once (the PNG signature check still runs).
window.createImageBitmap = async () => ({ width: 1, height: 1, close() {} })
const yieldTask = () => new Promise(resolve => { const channel = new MessageChannel(); channel.port1.onmessage = () => resolve(); channel.port2.postMessage(null) })
async function until(check, message, iterations = 400_000) {
  for (let attempt = 0; attempt < iterations; attempt += 1) {
    if (check()) return
    await (attempt % 50 === 49 ? sleep(1) : yieldTask())
  }
  throw new Error(`Timed out: ${message}`)
}

const profileOf = overrides => ({
  profileId: '44444444-4444-4444-8444-444444444444', userId: USER, fullName: 'Learner A', onboardingStatus: 'COMPLETED', bio: 'Algebra fan', avatarUrl: null,
  location: LOCATION, educations: [], learner: { currentGrade: 'Grade 9', visibility: 'PUBLIC', missingFields: [] }, tutor: null,
  createdAt: '2026-11-24T00:00:00Z', updatedAt: '2026-11-24T00:00:00Z', ...overrides,
})

// Scripted backend. `next[key]` (if set) answers the next matching request once.
let server
let log
function resetServer(profile) {
  server = { profile, educations: [], next: {}, failing: {} }
  log = []
}
const problem = (status, code, fieldErrors) => ({ status, data: { type: 'urn:problem', title: 'x', status, detail: 'x', code, requestId: 'r', ...(fieldErrors ? { fieldErrors } : {}) } })
function answer(method, path, config) {
  const key = `${method} ${path}`
  if (server.next[key]) { const once = server.next[key]; delete server.next[key]; return once }
  if (server.failing[key]) return server.failing[key]
  if (key === 'GET /api/v1/profiles/me') return { status: 200, data: server.profile }
  if (key === 'GET /api/v1/users/me') return { status: 200, data: { userId: USER, email: 'learner@example.test', roles: ['LEARNER'] } }
  if (key === 'GET /api/v1/locations') return { status: 200, data: { items: [LOCATION], page: 0, size: 100, hasNext: false } }
  if (key === 'GET /api/v1/profiles/me/educations') return { status: 200, data: server.educations }
  if (key === 'PATCH /api/v1/profiles/me') {
    const patch = JSON.parse(config.data)
    const learner = patch.learner ? { currentGrade: patch.learner.currentGrade, visibility: 'HIDDEN', missingFields: server.profile.fullName ? [] : ['fullName'] } : server.profile.learner
    server.profile = { ...server.profile, ...('fullName' in patch ? { fullName: patch.fullName } : {}), ...('bio' in patch ? { bio: patch.bio } : {}), location: patch.locationId ? LOCATION : patch.locationId === null ? null : server.profile.location, learner, updatedAt: new Date().toISOString() }
    return { status: 200, data: server.profile }
  }
  if (key === 'POST /api/v1/profiles/me/educations') {
    const education = { ...JSON.parse(config.data), id: `ed-${server.educations.length + 1}`, createdAt: 'x', updatedAt: 'x' }
    server.educations = [...server.educations, education]
    return { status: 201, data: education }
  }
  if (key === 'PUT /api/v1/profiles/me/avatar') {
    server.profile = { ...server.profile, avatarUrl: `/api/v1/profiles/${USER}/avatar`, updatedAt: new Date().toISOString() }
    return { status: 200, data: { avatarUrl: server.profile.avatarUrl } }
  }
  if (key === 'DELETE /api/v1/profiles/me/avatar') {
    server.profile = { ...server.profile, avatarUrl: null, updatedAt: new Date().toISOString() }
    return { status: 204, data: '' }
  }
  if (key === `GET /api/v1/profiles/${USER}/avatar`) return problem(404, 'RESOURCE_NOT_FOUND')
  if (path.startsWith('/api/v1/client-logs')) return { status: 202, data: {} }
  return problem(404, 'RESOURCE_NOT_FOUND')
}
api.defaults.adapter = async config => {
  const method = config.method.toUpperCase()
  const path = new URL(config.url, 'http://app.test').pathname
  log.push(`${method} ${path}`)
  await sleep(10)
  const reply = answer(method, path, config)
  const response = { status: reply.status, statusText: '', headers: {}, config, data: reply.data }
  if (reply.status >= 400) throw new AxiosError('Request failed', 'ERR_BAD_RESPONSE', config, null, response)
  return response
}

async function mount(frame, path) {
  const doc = frame.contentDocument
  doc.body.innerHTML = '<div id="app"></div>'
  doc.head.innerHTML = '<style>' + document.querySelector('style').textContent + '</style>'
  appQueryClient.clear()
  const router = createMemoryRouter(routeConfig, { initialEntries: [path] })
  const root = createRoot(doc.getElementById('app'))
  root.render(<RouterProvider router={router} />)
  const win = frame.contentWindow
  const text = () => doc.body.textContent
  const buttons = () => [...doc.querySelectorAll('button')]
  const button = (label, scope = doc) => [...scope.querySelectorAll('button')].find(el => el.textContent.trim() === label)
  const link = label => [...doc.querySelectorAll('a')].find(el => el.textContent.trim() === label)
  const dialogs = () => [...doc.querySelectorAll('dialog[open]')]
  const dialog = title => dialogs().find(el => el.textContent.includes(title))
  const fill = (id, value) => {
    const input = doc.getElementById(id)
    const proto = input instanceof win.HTMLTextAreaElement ? win.HTMLTextAreaElement.prototype : win.HTMLInputElement.prototype
    Object.getOwnPropertyDescriptor(proto, 'value').set.call(input, value)
    input.dispatchEvent(new win.Event('input', { bubbles: true }))
  }
  const select = (id, value) => {
    const input = doc.getElementById(id)
    Object.getOwnPropertyDescriptor(win.HTMLSelectElement.prototype, 'value').set.call(input, value)
    input.dispatchEvent(new win.Event('change', { bubbles: true }))
  }
  const choosePhoto = name => {
    const input = doc.getElementById('learnerAvatar')
    const transfer = new win.DataTransfer()
    transfer.items.add(new win.File([PNG], name, { type: 'image/png' }))
    input.files = transfer.files
    input.dispatchEvent(new win.Event('change', { bubbles: true }))
  }
  const pathname = () => router.state.location.pathname
  const describe = () => `path=${pathname()} dialogs=[${dialogs().map(el => el.textContent.trim()).join(" | ")}] text=${text().slice(0, 400)}`
  const press = (label, scope = doc) => { const el = button(label, scope); if (!el) throw new Error(`No button "${label}": ${describe()}`); el.click() }
  const go = label => { const el = link(label); if (!el) throw new Error(`No link "${label}": ${describe()}`); el.click() }
  const close = () => { root.unmount(); router.dispose() }
  return { doc, win, text, buttons, button, link, press, go, dialogs, dialog, fill, select, choosePhoto, pathname, close, router }
}

// Two forms open at once on My Profile; each one saves, cancels and fails on its own.
async function myProfileForms(frame) {
  resetServer(profileOf())
  const page = await mount(frame, '/me')
  const { doc, button, press, go, dialogs, dialog, fill, pathname } = page
  await until(() => button('Edit Profile') && button('Add education'), 'My Profile loaded')
  press('Edit Profile')
  await until(() => doc.getElementById('profile-name'), 'personal form open')
  fill('profile-name', 'Changed Name')
  press('Add education')
  await until(() => doc.getElementById('education-institution'), 'education form open')

  // A clean form opened later must not let the dirty personal form be discarded silently.
  go('Back to Dashboard')
  await until(() => dialogs().length === 1, 'one confirmation for the blocked navigation')
  assert(dialog('Discard unsaved profile changes?'), 'the dirty personal form confirms')
  assert(pathname() === '/me', 'navigation is held while confirming')
  press('Keep editing', dialog('Discard unsaved profile changes?'))
  await until(() => dialogs().length === 0, 'keep editing closes the confirmation')
  assert(pathname() === '/me' && doc.getElementById('profile-name').value === 'Changed Name', 'keep editing keeps the typed name')

  // Cancel one form: only that form is discarded.
  fill('education-institution', 'Da Nang University')
  press('Cancel', doc.querySelector('form[aria-label="Add education"]'))
  await until(() => dialog('Discard unsaved education changes?'), 'education cancel confirms')
  press('Discard', dialog('Discard unsaved education changes?'))
  await until(() => !doc.getElementById('education-institution'), 'education form closed')
  assert(doc.getElementById('profile-name').value === 'Changed Name', 'cancelling education leaves the personal form untouched')
  go('Back to Dashboard')
  await until(() => dialog('Discard unsaved profile changes?'), 'personal form still guarded after the other form was cancelled')
  press('Keep editing', dialog('Discard unsaved profile changes?'))
  await until(() => dialogs().length === 0, 'confirmation closed')

  // Save the education form while the personal form stays dirty.
  press('Add education')
  await until(() => doc.getElementById('education-institution'), 'education form reopened')
  fill('education-institution', 'Da Nang University')
  press('Save education')
  await until(() => page.text().includes('Education added.'), 'education saved')
  assert(log.includes('POST /api/v1/profiles/me/educations') && server.educations[0].institutionName === 'Da Nang University', 'education POST sent')
  assert(doc.getElementById('profile-name').value === 'Changed Name', 'saving education does not overwrite the open personal form')
  go('Back to Dashboard')
  await until(() => dialog('Discard unsaved profile changes?'), 'personal form still guarded after the education save')
  press('Keep editing', dialog('Discard unsaved profile changes?'))
  await until(() => dialogs().length === 0, 'confirmation closed')

  // A failed save keeps the form, its value and the guard.
  server.next['PATCH /api/v1/profiles/me'] = problem(422, 'VALIDATION_FAILED', [{ field: 'fullName', code: 'VALIDATION_FAILED', message: 'Blank or too long' }])
  press('Save Profile')
  await until(() => page.text().includes('Please check: Full name.'), 'API failure shown')
  assert(doc.getElementById('profile-name').value === 'Changed Name', 'value kept after the API failure')
  go('Back to Dashboard')
  await until(() => dialog('Discard unsaved profile changes?'), 'still unsaved after the API failure')
  press('Keep editing', dialog('Discard unsaved profile changes?'))
  await until(() => dialogs().length === 0, 'confirmation closed')

  // A successful save releases navigation.
  press('Save Profile')
  await until(() => page.text().includes('Profile updated.') && !doc.getElementById('profile-name'), 'personal form saved')
  const patch = log.filter(entry => entry === 'PATCH /api/v1/profiles/me').length
  assert(patch === 2 && server.profile.fullName === 'Changed Name', 'PATCH sent with the typed name')
  assert(page.text().includes('Changed Name'), 'saved name displayed')
  go('Back to Dashboard')
  await until(() => pathname() === '/', 'navigation is free once everything is saved')
  assert(dialogs().length === 0, 'no confirmation after saving')
  page.close()
}

// Remove photo: success and failure (My Profile).
async function removePhoto(frame) {
  resetServer(profileOf({ avatarUrl: `/api/v1/profiles/${USER}/avatar` }))
  const page = await mount(frame, '/me')
  const { button, press, dialog } = page
  await until(() => button('Remove photo'), 'Remove photo shown when an avatar exists')
  server.next['DELETE /api/v1/profiles/me/avatar'] = problem(503, 'STORAGE_UNAVAILABLE')
  press('Remove photo')
  await until(() => dialog('Remove your profile photo?'), 'remove confirmation')
  press('Remove photo', dialog('Remove your profile photo?'))
  await until(() => page.text().includes('Photo storage is unavailable right now.'), 'delete failure shown')
  assert(button('Remove photo') && server.profile.avatarUrl, 'photo kept after the failed delete')
  press('Remove photo')
  await until(() => dialog('Remove your profile photo?'), 'remove confirmation again')
  press('Remove photo', dialog('Remove your profile photo?'))
  await until(() => page.text().includes('Photo removed.') && !button('Remove photo'), 'photo removed')
  assert(log.filter(entry => entry === 'DELETE /api/v1/profiles/me/avatar').length === 2 && server.profile.avatarUrl === null, 'DELETE sent')
  page.close()
}

// Learner completion page: upload success / failure / replace, and the 403 role answer.
async function learnerPhoto(frame) {
  resetServer(profileOf({ fullName: null, onboardingStatus: 'PENDING', bio: null, location: null, learner: null }))
  const page = await mount(frame, '/learn/complete-profile?next=profile')
  const { doc, button, press, go, dialog, dialogs, select, choosePhoto, pathname } = page
  const photoButton = () => doc.querySelector('[aria-label="Change profile photo"], [aria-label="Choose profile photo"]')
  await until(() => doc.getElementById('grade') && button('Finish setup'), 'learner form loaded')
  await until(() => doc.querySelector('#location option[value="' + LOCATION.id + '"]'), 'locations loaded')

  // Upload succeeds while the profile stays incomplete (full name missing): nothing is unsaved.
  select('grade', '9'); select('location', LOCATION.id)
  choosePhoto('first.png')
  await until(() => photoButton()?.getAttribute('aria-label') === 'Change profile photo', 'photo selected')
  await until(() => button('Finish setup') && !button('Finish setup').disabled, 'Finish setup ready'); press('Finish setup')
  await until(() => page.text().includes('Learner details saved.'), 'learner details saved')
  assert(log.includes('PATCH /api/v1/profiles/me') && log.includes('PUT /api/v1/profiles/me/avatar'), 'PATCH then PUT avatar')
  await until(() => photoButton()?.getAttribute('aria-label') === 'Choose profile photo', 'uploaded photo is no longer pending')
  assert(doc.getElementById('grade').value === '9' && doc.getElementById('location').value === LOCATION.id, 'form shows the saved values')
  go('Back to Dashboard')
  await until(() => pathname() === '/', 'no unsaved-changes prompt after a successful upload')
  assert(dialogs().length === 0, 'no confirmation after a successful upload')
  await page.router.navigate('/learn/complete-profile?next=profile')
  await until(() => doc.getElementById('grade')?.value === '9' && button('Finish setup'), 'learner form reloaded')

  // Upload fails: the details are saved, the photo stays selected and unsaved.
  choosePhoto('second.png')
  await until(() => photoButton()?.getAttribute('aria-label') === 'Change profile photo', 'second photo selected')
  server.next['PUT /api/v1/profiles/me/avatar'] = problem(503, 'STORAGE_UNAVAILABLE')
  const puts = log.filter(entry => entry === 'PUT /api/v1/profiles/me/avatar').length
  await until(() => button('Finish setup') && !button('Finish setup').disabled, 'Finish setup ready'); press('Finish setup')
  await until(() => page.text().includes('Learner details saved, but the photo was not uploaded.'), 'upload failure shown')
  assert(log.filter(entry => entry === 'PUT /api/v1/profiles/me/avatar').length === puts + 1, 'upload attempted once')
  assert(photoButton()?.getAttribute('aria-label') === 'Change profile photo', 'failed photo stays selected')
  go('Back to Dashboard')
  await until(() => dialog('Discard unsaved learner profile changes?'), 'a failed upload is still unsaved')
  press('Keep editing', dialog('Discard unsaved learner profile changes?'))
  await until(() => dialogs().length === 0 && pathname() === '/learn/complete-profile', 'stayed on the page')

  // Replace: choosing another photo and saving it clears the pending state again.
  choosePhoto('third.png')
  await until(() => photoButton()?.getAttribute('aria-label') === 'Change profile photo', 'replacement selected')
  await until(() => button('Finish setup') && !button('Finish setup').disabled, 'Finish setup ready'); press('Finish setup')
  await until(() => photoButton()?.getAttribute('aria-label') === 'Choose profile photo', 'replacement uploaded')
  assert(log.filter(entry => entry === 'PUT /api/v1/profiles/me/avatar').length === puts + 2, 'replacement uploaded once')

  // 403 (account without the LEARNER role): message from the contract, no upload, still unsaved.
  choosePhoto('fourth.png')
  await until(() => photoButton()?.getAttribute('aria-label') === 'Change profile photo', 'photo selected before 403')
  server.next['PATCH /api/v1/profiles/me'] = problem(403, 'FORBIDDEN', [{ field: 'learner', code: 'FORBIDDEN', message: 'Role required' }])
  const before = log.length
  await until(() => button('Finish setup') && !button('Finish setup').disabled, 'Finish setup ready'); press('Finish setup')
  await until(() => page.text().includes('Learner details can only be saved by an account with the Learner role. Nothing was saved.'), '403 role message')
  assert(!log.slice(before).includes('PUT /api/v1/profiles/me/avatar'), 'no upload after the 403')
  assert(photoButton()?.getAttribute('aria-label') === 'Change profile photo', 'photo stays selected after the 403')
  go('Back to Dashboard')
  await until(() => dialog('Discard unsaved learner profile changes?'), 'still unsaved after the 403')
  press('Discard', dialog('Discard unsaved learner profile changes?'))
  await until(() => pathname() === '/', 'discard leaves the page')
  page.close()
}

// Edit Profile button: visible with its pencil icon, inside the viewport, right of the name on
// wider screens; it never appears while the Profile cannot be loaded.
async function editButtonLayout(frame, width) {
  resetServer(profileOf())
  const page = await mount(frame, '/me')
  const { doc, button } = page
  await until(() => button('Edit Profile'), 'Edit Profile shown for the loaded own profile')
  const edit = button('Edit Profile')
  const icon = edit.querySelector('svg')
  const rect = edit.getBoundingClientRect()
  const name = [...doc.querySelectorAll('h2')].find(el => el.textContent === 'Learner A').getBoundingClientRect()
  assert(icon && icon.getAttribute('aria-hidden') === 'true', 'decorative pencil icon')
  assert(Math.round(icon.getBoundingClientRect().width) === 16, 'pencil icon is 16px')
  assert(rect.left >= 0 && rect.right <= width + 1 && rect.height >= 44, `button fits the viewport and keeps the 44px target: width=${width} left=${rect.left} right=${rect.right} height=${rect.height}`)
  if (width >= 768) assert(rect.left >= name.right, `right of the name on wide screens: name.right=${name.right} button.left=${rect.left}`)
  assert(doc.documentElement.scrollWidth <= width + 1, `no horizontal overflow at ${width}px`)
  page.close()

  resetServer(profileOf())
  server.failing['GET /api/v1/profiles/me'] = problem(503, 'DEPENDENCY_UNAVAILABLE')
  const failed = await mount(frame, '/me')
  await until(() => failed.text().includes('The profile service is temporarily unavailable.'), 'load failure shown')
  assert(!failed.button('Edit Profile') && failed.button('Try again'), 'no Edit Profile while the Profile is unavailable; retry offered')
  failed.close()
}

async function run() {
  localStorage.clear(); sessionStorage.clear()
  localStorage.setItem('access_token', TOKEN); localStorage.setItem('refresh_token', 'r'.repeat(43))
  const checks = []
  for (const width of [390, 768, 1440]) {
    const frame = document.createElement('iframe'); frame.style.cssText = `width:${width}px;height:1000px;border:0`; document.body.append(frame)
    await editButtonLayout(frame, width)
    if (width !== 768) {
      await myProfileForms(frame)
      await removePhoto(frame)
      await learnerPhoto(frame)
    }
    frame.remove(); checks.push(width)
  }
  localStorage.clear()
  return { success: true, checks }
}
run().then(result => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify(result); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.stack }); document.body.append(pre) })
