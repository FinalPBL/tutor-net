import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { resetMockOnboarding, startMockTutorApplication, submitMockTutorApplication, reviewMockTutorApplication, getMockOnboarding, saveMockTutorDraft } from '@/entities/onboarding'
import '@/app/index.css'
const pause = () => new Promise(resolve => setTimeout(resolve, 120))
const assert = (value, message) => { if (!value) throw new Error(message) }
let requests = 0
let profileReads = 0
// Every request is recorded and blocked. Real reads of integrated services (GET /profiles/me,
// /profiles/me/educations, /locations, Identity /users/me) are expected for a signed-in session;
// anything else — in particular any write from the local tutor workspace — is counted.
const PROFILE_READS = /^GET (\/api\/v1\/profiles\/me(\/educations)?|\/api\/v1\/locations|\/api\/v1\/users\/me)(\?|$)/
const record = (method, url) => {
  const request = `${String(method).toUpperCase()} ${new URL(url, location.href).pathname}`
  if (PROFILE_READS.test(request)) profileReads++
  else requests++
}
window.fetch = (url, init) => { record(init?.method ?? 'GET', String(url)); throw new Error('Network forbidden') }
const open = XMLHttpRequest.prototype.open
XMLHttpRequest.prototype.open = function (method, url, ...rest) { this.__request = [method, url]; return open.call(this, method, url, ...rest) }
XMLHttpRequest.prototype.send = function () { record(...(this.__request ?? ['GET', ''])); throw new Error('Network forbidden') }
async function run() {
  const checks = []
  let workspaceRequests = 0
  let integratedReads = 0
  const base64Url = value => btoa(value).replace(/\+/g, '-').replace(/\//g, '_').replace(/=+$/, '')
  const SESSION_TOKEN = `${base64Url(JSON.stringify({ alg: 'none', typ: 'JWT' }))}.${base64Url(JSON.stringify({ sub: '123e4567-e89b-42d3-a456-426614174000' }))}.synthetic`
  for (const width of [390, 768, 1440]) {
    localStorage.clear(); sessionStorage.clear(); resetMockOnboarding(); requests = 0; profileReads = 0
    localStorage.setItem('access_token', SESSION_TOKEN); localStorage.setItem('refresh_token', 'r'.repeat(43))
    const frame = document.createElement('iframe'); frame.style.cssText = `width:${width}px;height:1000px`; document.body.append(frame)
    const doc = frame.contentDocument
    doc.body.innerHTML = '<div id="app"></div>'
    doc.head.innerHTML = '<style>' + document.querySelector('style').textContent + '</style>'
    const router = createMemoryRouter(routeConfig, { initialEntries: ['/'] })
    const root = createRoot(doc.getElementById('app'))
    root.render(<QueryClientProvider client={new QueryClient()}><RouterProvider router={router} /></QueryClientProvider>)
    await pause()
    const button = text => [...doc.querySelectorAll('button')].find(el => el.textContent.trim() === text || el.querySelector(':scope > span > span:first-child')?.textContent.trim() === text)
    const open = async () => { doc.querySelector('[aria-label="Me"]').click(); await pause() }
    await open()
    assert(profileReads > 0, 'F-1: a real session reads Profile or Identity data')
    integratedReads += profileReads
    assert(button('My Profile') && button('Become a Tutor') && button('Log out'), 'learner menu items')
    assert(!button('Tutor Mode'), 'learner has no tutor mode')
    assert(!doc.body.textContent.includes('sample learner profile') && !doc.body.textContent.includes('Demo Mode'), 'F-1: a real session shows no demo label')
    const applicationIcon = button('Become a Tutor').querySelector('svg').getBoundingClientRect()
    assert(applicationIcon.width === 16 && applicationIcon.height === 16, 'application icon keeps compact size')
    const menu = doc.querySelector('[role="menu"]').getBoundingClientRect()
    const trigger = doc.querySelector('[aria-label="Me"]').getBoundingClientRect()
    assert(menu.top >= trigger.bottom && menu.right <= width + 1, `anchored dropdown fits viewport: width=${width}, menu.top=${menu.top}, menu.right=${menu.right}, trigger.bottom=${trigger.bottom}`)
    button('Become a Tutor').click(); await pause(); await pause()
    assert(router.state.location.pathname === '/become-a-tutor' && button('Apply to Become a Tutor'), 'signed-in session opens the tutor application without Register/Verify')
    startMockTutorApplication(); await router.navigate('/'); await pause(); await open()
    assert(button('Tutor Registration')?.textContent.includes('Continue registration'), 'draft registration subtitle')
    assert(doc.body.textContent.includes('Demo Mode — local application only'), 'local application is labelled')
    saveMockTutorDraft({ headline: 'Saved teaching draft' }); submitMockTutorApplication(); await pause()
    assert(button('Tutor Registration')?.textContent.includes('Awaiting review') && !button('Tutor Mode'), 'pending registration has clear subtitle and cannot switch')
    button('Tutor Registration').click(); await pause()
    assert(doc.body.textContent.includes('Under review') && doc.body.textContent.includes('View Application Details'), 'pending opens details')
    assert(!button('Simulate Approved') && reviewMockTutorApplication('APPROVED') === false, 'approval cannot be simulated')
    reviewMockTutorApplication('REJECTED'); await pause()
    await router.navigate('/me'); await pause()
    assert(doc.body.textContent.includes('Rejected (demo)') && !doc.body.textContent.includes('TUTOR'), 'profile rejection status, no Tutor badge')
    await open(); button('Tutor Registration').click(); await pause()
    assert(button('Edit and Resubmit'), 'rejected next action')
    button('Edit and Resubmit').click(); await pause()
    assert(getMockOnboarding().tutorDraft.headline === 'Saved teaching draft', 'reopening preserves saved draft')
    const fill = (id, value) => {
      const input = doc.getElementById(id)
      Object.getOwnPropertyDescriptor(frame.contentWindow.HTMLInputElement.prototype, 'value').set.call(input, value)
      input.dispatchEvent(new frame.contentWindow.Event('input', { bubbles: true }))
    }
    assert(doc.getElementById('application-fullName'), 'draft form opens')
    fill('application-fullName', 'Local Teacher'); fill('application-location', 'Da Nang'); fill('headline', 'Local demo headline'); fill('experienceYears', '2')
    doc.querySelector('#tutor-subjects button').click(); doc.querySelector('#tutor-grades button').click(); await pause()
    button('Save Draft').click(); await pause()
    assert(getMockOnboarding().tutorDraft.headline === 'Local demo headline', 'signed-in session saves local draft')
    await router.navigate('/me'); await pause(); await open()
    assert(button('Tutor Registration') && doc.body.textContent.includes('Draft (demo)'), 'menu and profile draft match')
    button('Tutor Registration').click(); await pause()
    assert(doc.getElementById('headline').value === 'Local demo headline', 'draft restored')
    button('Submit Application').click(); await new Promise(resolve => setTimeout(resolve, 750))
    assert(doc.body.textContent.includes('Under review'), 'local submission')
    await router.navigate('/'); await pause(); await open()
    assert(!button('Tutor Mode') && !button('Learner Mode'), 'a submitted local application never authorizes Tutor mode')
    assert(localStorage.getItem('access_token') === SESSION_TOKEN, 'auth token untouched by the workspace')
    assert(requests === 0, 'the local workspace never calls the backend (only real Profile reads)')
    workspaceRequests += requests
    // Log out is a real Identity call (network is blocked here, so it fails and clears locally).
    button('Log out').click(); await pause()
    assert(router.state.location.pathname === '/login' && !localStorage.getItem('access_token'), 'logout ends the session')
    assert(getMockOnboarding() === null, 'logout ends the workspace')
    localStorage.setItem('access_token', SESSION_MARKER)
    await router.navigate('/become-a-tutor'); await pause(); await pause()
    assert(button('Apply to Become a Tutor') && getMockOnboarding().tutorApplication === 'NONE', 'a new session does not inherit the previous workspace')
    localStorage.clear(); sessionStorage.clear(); resetMockOnboarding()
    root.unmount(); router.dispose(); frame.remove(); checks.push(width)
  }
  return { success: true, checks, requests: workspaceRequests, profileReads: integratedReads }
}
run().then(result => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify(result); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.stack }); document.body.append(pre) })
