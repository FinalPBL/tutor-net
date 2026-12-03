import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import '@/app/index.css'
const pause = () => new Promise(resolve => setTimeout(resolve, 120))
const assert = (value, message) => { if (!value) throw new Error(message) }
let requests = 0
// Every request is recorded and blocked. Real reads of integrated services (GET /profiles/me,
// /profiles/me/educations, /locations, Identity /users/me) are expected for a signed-in session;
// anything else — in particular any write from the local tutor workspace — is counted.
const PROFILE_READS = /^GET (\/api\/v1\/profiles\/me(\/educations)?|\/api\/v1\/locations|\/api\/v1\/users\/me)(\?|$)/
const record = (method, url) => { if (!PROFILE_READS.test(`${String(method).toUpperCase()} ${new URL(url, location.href).pathname}`)) requests++ }
window.fetch = (url, init) => { record(init?.method ?? 'GET', String(url)); throw new Error('Network forbidden') }
const open = XMLHttpRequest.prototype.open
XMLHttpRequest.prototype.open = function (method, url, ...rest) { this.__request = [method, url]; return open.call(this, method, url, ...rest) }
XMLHttpRequest.prototype.send = function () { record(...(this.__request ?? ['GET', ''])); throw new Error('Network forbidden') }
async function run() {
  const checks = []
  let workspaceRequests = 0
  // Real-session shape only (no demo login exists). The app never decodes the token. Built at run
  // time with a placeholder signature so the source holds no token-like literal.
  const b64url = value => btoa(JSON.stringify(value)).replace(/=+$/, '').replace(/\+/g, '-').replace(/\//g, '_')
  const REAL_LIKE_TOKEN = `${b64url({ alg: 'RS256' })}.${b64url({ sub: 'user' })}.signature`
  for (const width of [390, 768, 1440]) {
    localStorage.clear(); sessionStorage.clear(); requests = 0
    localStorage.setItem('access_token', REAL_LIKE_TOKEN); localStorage.setItem('refresh_token', 'r'.repeat(43))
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
    assert(button('My Profile') && button('Become a Tutor') && button('Log out'), 'learner menu items')
    assert(!button('Tutor Mode'), 'learner has no tutor mode')
    assert(!doc.body.textContent.includes('sample learner profile') && !doc.body.textContent.includes('Demo Mode'), 'F-1: a real session shows no demo label')
    const applicationIcon = button('Become a Tutor').querySelector('svg').getBoundingClientRect()
    assert(applicationIcon.width === 16 && applicationIcon.height === 16, 'application icon keeps compact size')
    const menu = doc.querySelector('[role="menu"]').getBoundingClientRect()
    const trigger = doc.querySelector('[aria-label="Me"]').getBoundingClientRect()
    assert(menu.top >= trigger.bottom && menu.right <= width + 1, `anchored dropdown fits viewport: width=${width}, menu.top=${menu.top}, menu.right=${menu.right}, trigger.bottom=${trigger.bottom}`)
    assert(button('Become a Tutor')?.textContent.includes('Not available yet'), 'FIX-12: the menu says registration is not available yet')
    button('Become a Tutor').click(); await pause(); await pause()
    assert(router.state.location.pathname === '/become-a-tutor', 'signed-in session opens Become a Tutor without Register/Verify')
    assert(doc.body.textContent.includes('Applications open soon. Nothing is sent from this page'), 'FIX-12 / FIX-16: honest notice')
    const apply = [...doc.querySelectorAll('button')].find(el => el.textContent.startsWith('Apply to Become a Tutor'))
    assert(apply?.disabled, 'FIX-12: no application can be submitted')
    assert(!/Application submitted|Under review|Demo Mode|Save Draft|Submit Application/.test(doc.body.textContent), 'FIX-12: no simulated application state')
    await router.navigate('/'); await pause(); await open()
    assert(!button('Tutor Mode') && !button('Learner Mode'), 'a learner session never gets Tutor mode')
    assert(localStorage.getItem('access_token') === REAL_LIKE_TOKEN, 'auth token untouched')
    assert(requests === 0, 'Become a Tutor never calls the backend (only real Profile reads)')
    workspaceRequests += requests
    // Log out is a real Identity call (network is blocked here, so it fails and clears locally).
    button('Log out').click(); await pause()
    assert(router.state.location.pathname === '/login' && !localStorage.getItem('access_token'), 'logout ends the session')
    localStorage.clear(); sessionStorage.clear()
    root.unmount(); router.dispose(); frame.remove(); checks.push(width)
  }
  return { success: true, checks, requests: workspaceRequests }
}
run().then(result => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify(result); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.stack }); document.body.append(pre) })
