import { createRoot } from 'react-dom/client'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { QueryProvider } from '@/app/providers/QueryProvider'
import { routeConfig } from '@/app/router'
import { api, tokenStore } from '@/shared/api'
import '@/app/index.css'

const pause = () => new Promise(resolve => setTimeout(resolve, 40))
const assert = (value, message) => { if (!value) throw new Error(message) }
async function waitFor(read, message) {
  for (let attempt = 0; attempt < 100; attempt += 1) {
    const value = read()
    if (value) return value
    await pause()
  }
  throw new Error(message)
}

const learner = '123e4567-e89b-42d3-a456-426614174000'
const otherLearner = '123e4567-e89b-42d3-a456-426614174001'
const token = userId => `fixture.${btoa(JSON.stringify({ sub: userId }))}.fixture`
const refreshToken = 'r'.repeat(43)
const profilePath = '/api/v1/profiles/me'
const freshProfile = userId => ({ userId, fullName: 'Learner', bio: null, learner: null, tutor: null })
const writes = []
const unexpectedRequests = []
let profiles

api.defaults.adapter = async config => {
  const request = `${config.method} ${config.url}`
  const bearer = config.headers.get('Authorization')
  const userId = [learner, otherLearner].find(id => bearer === `Bearer ${token(id)}`)
  const response = (data, status = 200) => ({ data, status, headers: {}, config })
  if (request === 'post /api/v1/auth/logout' && !bearer && JSON.parse(config.data).refreshToken === refreshToken) {
    writes.push({ kind: 'logout' })
    return response(null, 204)
  }
  if (userId) {
    if (request === 'get /api/v1/users/me') return response({ userId, email: 'learner@example.test', roles: ['LEARNER'] })
    if (request === `get ${profilePath}`) return response(profiles.get(userId))
    if (request === 'get /api/v1/feed') return response({ items: [], nextCursor: null, hasMore: false })
    if (request === 'get /api/v1/notifications/unread-count') return response({ count: 0 })
    if (request === `get ${profilePath}/educations`) return response([])
    if (request === 'get /api/v1/locations') return response({ items: [], page: 0, size: 100, hasNext: false })
    if (request === `patch ${profilePath}` && config.headers.get('Content-Type') === 'application/merge-patch+json') {
      const patch = JSON.parse(config.data)
      const profile = profiles.get(userId)
      const tutor = { ...profile.tutor, ...patch.tutor, verificationStatus: profile.tutor?.verificationStatus ?? 'DRAFT' }
      const saved = { ...profile, ...patch, tutor }
      profiles.set(userId, saved)
      writes.push({ kind: 'save', userId, patch })
      return response(saved)
    }
    if (request === `post ${profilePath}/tutor/verification-requests` && profiles.get(userId)?.tutor?.verificationStatus === 'DRAFT') {
      const profile = profiles.get(userId)
      profiles.set(userId, { ...profile, tutor: { ...profile.tutor, verificationStatus: 'PENDING' } })
      writes.push({ kind: 'submit', userId })
      return response({ verificationStatus: 'PENDING' })
    }
  }
  unexpectedRequests.push(request)
  throw new Error(`Unexpected account request: ${request}`)
}

async function run() {
  const checks = []
  for (const width of [390, 768, 1440]) {
    profiles = new Map([learner, otherLearner].map(id => [id, freshProfile(id)]))
    const firstWrite = writes.length
    localStorage.clear()
    sessionStorage.clear()
    tokenStore.set(token(learner), refreshToken)
    const frame = document.createElement('iframe')
    frame.style.cssText = `width:${width}px;height:1000px`
    document.body.append(frame)
    const doc = frame.contentDocument
    doc.body.innerHTML = '<div id="app"></div>'
    doc.head.innerHTML = '<style>' + document.querySelector('style').textContent + '</style>'
    const router = createMemoryRouter(routeConfig, { initialEntries: ['/'] })
    const root = createRoot(doc.getElementById('app'))
    root.render(<QueryProvider><RouterProvider router={router} /></QueryProvider>)

    const button = text => [...doc.querySelectorAll('button')].find(el => el.textContent.trim() === text || el.querySelector(':scope > span > span:first-child')?.textContent.trim() === text)
    const open = async () => {
      const activePage = router.state.location.pathname === '/' ? 'Home' : 'Me'
      await waitFor(() => doc.querySelector(`[aria-label="${activePage}"][aria-current="page"]`), `Header did not render at ${router.state.location.pathname}`)
      const trigger = await waitFor(() => doc.querySelector('[aria-label="Me"]'), 'Account trigger is missing')
      if (trigger.getAttribute('aria-expanded') !== 'true') trigger.click()
      await waitFor(() => doc.querySelector('[role="menu"]'), `Account menu did not open at ${router.state.location.pathname} (${width}px)`)
    }
    await open()
    assert(button('My Profile') && button('Become a Tutor') && button('Log out'), 'learner menu items')
    assert(!button('Tutor Mode'), 'learner has no tutor mode')
    assert(!doc.body.textContent.includes('sample learner profile') && !doc.body.textContent.includes('Demo Mode'), 'signed-in account shows no demo label')
    const icon = button('Become a Tutor').querySelector('svg').getBoundingClientRect()
    assert(icon.width === 16 && icon.height === 16, 'application icon keeps compact size')
    const menu = doc.querySelector('[role="menu"]').getBoundingClientRect()
    const trigger = doc.querySelector('[aria-label="Me"]').getBoundingClientRect()
    assert(menu.top >= trigger.bottom && menu.right <= width + 1, `anchored dropdown fits viewport: width=${width}, menu.right=${menu.right}`)

    button('Become a Tutor').click()
    await waitFor(() => button('Save draft'), 'signed-in learner did not reach the Profile-backed editor')
    assert(router.state.location.pathname === '/become-a-tutor', 'application opens without Register/Verify')
    doc.querySelector('[name="fullName"]').value = 'Browser Teacher'
    doc.querySelector('[name="bio"]').value = 'Saved teaching draft'
    doc.querySelector('[name="years"]').value = '2'
    doc.querySelector('[name="mode"]').value = 'ONLINE'
    button('Save draft').click()
    await waitFor(() => doc.body.textContent.includes('Draft saved.'), 'draft save was not acknowledged')
    const saved = writes[firstWrite]
    assert(saved?.kind === 'save' && saved.userId === learner && saved.patch.fullName === 'Browser Teacher' &&
      saved.patch.bio === 'Saved teaching draft' && saved.patch.tutor.experienceYears === 2 &&
      saved.patch.tutor.teachingMode === 'ONLINE', 'draft sends the Profile merge patch for this learner')

    await router.navigate('/me')
    await waitFor(() => doc.body.textContent.includes('Application: Draft'), 'profile did not show the saved draft')
    await open()
    assert(button('Tutor Registration')?.textContent.includes('Continue registration'), 'draft registration subtitle')
    button('Tutor Registration').click()
    const bio = await waitFor(() => doc.querySelector('[name="bio"]'), 'draft editor did not reopen')
    assert(bio.value === 'Saved teaching draft', 'reopening restores the saved draft')
    button('Submit for review').click()
    await waitFor(() => doc.body.textContent.includes('Application submitted'), 'submission did not reach pending review')
    assert(doc.body.textContent.includes('Under review') && !button('Save draft') && !button('Switch to Tutor mode'), 'pending application cannot be edited or grant Tutor access')

    await router.navigate('/')
    await open()
    const pendingItem = await waitFor(() => {
      const item = button('Tutor Registration')
      return item?.textContent.includes('Awaiting review') && item
    }, 'pending registration subtitle is missing')
    assert(!button('Tutor Mode') && !button('Learner Mode'), 'pending application never authorizes Tutor mode')
    pendingItem.click()
    await waitFor(() => doc.body.textContent.includes('Application submitted'), 'pending registration opens its status')
    const pendingProfile = profiles.get(learner)
    profiles.set(learner, { ...pendingProfile, tutor: { ...pendingProfile.tutor, verificationStatus: 'REJECTED' } })
    button('Check application status').click()
    await waitFor(() => button('Resubmit for review'), 'server rejection must reopen the editor for resubmission')
    assert(doc.querySelector('[name="bio"]').value === 'Saved teaching draft', 'a rejected application retains the saved details')
    await router.navigate('/me')
    await waitFor(() => doc.body.textContent.includes('Application: Rejected'), 'profile did not show the rejected application')
    await router.navigate('/')
    await open()
    assert(button('Tutor Registration')?.textContent.includes('Review feedback') && !button('Tutor Mode'), 'rejection keeps Tutor mode unavailable')
    assert(tokenStore.access === token(learner), 'application leaves the Identity session intact')
    button('Log out').click()
    await waitFor(() => router.state.location.pathname === '/login' && !tokenStore.access, 'logout must clear the session and route to login')
    await waitFor(() => writes.slice(firstWrite).some(write => write.kind === 'logout'), 'Identity logout did not reach the fixture server')
    assert(writes.slice(firstWrite).map(write => write.kind).join(',') === 'save,save,submit,logout',
      'one draft save, one submission save, one explicit verification request and one logout')
    assert(writes[firstWrite + 1].userId === learner && writes[firstWrite + 2].userId === learner, 'submission is scoped to the signed-in learner')

    tokenStore.set(token(otherLearner), refreshToken)
    await router.navigate('/become-a-tutor')
    const newBio = await waitFor(() => doc.querySelector('[name="bio"]'), 'the next account did not reach its editor')
    assert(newBio.value === '' && doc.querySelector('[name="fullName"]').value === 'Learner', 'a different account never inherits the previous draft')
    root.unmount()
    router.dispose()
    frame.remove()
    tokenStore.clear()
    checks.push(width)
  }
  assert(unexpectedRequests.length === 0, `Unexpected API calls: ${unexpectedRequests.join(', ')}`)
  return { success: true, checks, writes: writes.filter(write => write.kind !== 'logout').length }
}

run().then(result => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify(result); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.stack }); document.body.append(pre) })
