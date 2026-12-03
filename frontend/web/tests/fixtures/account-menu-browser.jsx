import { createRoot } from 'react-dom/client'
import { QueryClientProvider } from '@tanstack/react-query'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { api, tokenStore } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import '@/app/index.css'

const pause = () => new Promise(resolve => setTimeout(resolve, 60))
const assert = (value, message) => { if (!value) throw new Error(message) }
const scrollWidths = [390, 768, 1440]
const token = 'eyJhbGciOiJSUzI1NiJ9.' + btoa(JSON.stringify({ sub: 'user', roles: ['LEARNER'] })) + '.signature'

async function wait(check, description) {
  for (let attempt = 0; attempt < 40; attempt++) {
    const result = check()
    if (result) return result
    await pause()
  }
  throw new Error(description)
}

async function run() {
  const checks = []
  let writes = 0
  for (const width of scrollWidths) {
    let profile = { userId: 'user', fullName: 'Tutor applicant', tutor: null, educations: [] }
    tokenStore.clear()
    queryClient.clear()
    tokenStore.set(token, 'r'.repeat(43))
    api.defaults.adapter = async config => {
      const path = config.url?.split('?')[0]
      const method = config.method
      let data
      if (method === 'patch' && path === '/api/v1/profiles/me') {
        const body = JSON.parse(config.data)
        profile = { ...profile, ...body, tutor: { ...body.tutor, verificationStatus: 'DRAFT' } }
        data = profile
        writes++
      } else if (method === 'post' && path === '/api/v1/profiles/me/tutor/verification-requests') {
        profile = { ...profile, tutor: { ...profile.tutor, verificationStatus: 'PENDING' } }
        data = { verificationStatus: 'PENDING' }
        writes++
      } else if (path === '/api/v1/profiles/me') {
        data = profile
      } else if (path === '/api/v1/users/me') {
        data = { userId: 'user', roles: ['LEARNER'], email: 'learner@example.test' }
      } else {
        data = { items: [], hasNext: false }
      }
      return { data, status: 200, statusText: 'OK', headers: {}, config }
    }
    const frame = document.createElement('iframe')
    frame.style.cssText = 'width:' + width + 'px;height:1000px'
    document.body.append(frame)
    const doc = frame.contentDocument
    doc.body.innerHTML = '<div id="app"></div>'
    doc.head.innerHTML = '<style>' + document.querySelector('style').textContent + '</style>'
    const router = createMemoryRouter(routeConfig, { initialEntries: ['/'] })
    const root = createRoot(doc.getElementById('app'))
    root.render(<QueryClientProvider client={queryClient}><RouterProvider router={router} /></QueryClientProvider>)
    const button = name => [...doc.querySelectorAll('button')].find(el => el.textContent.trim() === name ||
      el.querySelector(':scope > span > span:first-child')?.textContent.trim() === name)
    const trigger = await wait(() => doc.querySelector('[aria-label="Me"]'), 'Account menu trigger')
    trigger.click()
    const registration = await wait(() => button('Become a Tutor'), 'Learner account menu')
    assert(button('My Profile') && button('Log out') && !button('Tutor Mode'), 'Learner menu items')
    const icon = registration.querySelector('svg').getBoundingClientRect()
    assert(icon.width === 16 && icon.height === 16, 'Application icon dimensions')
    const menu = doc.querySelector('[role="menu"]').getBoundingClientRect()
    assert(menu.top >= trigger.getBoundingClientRect().bottom && menu.right <= width + 1, 'Anchored menu fits viewport')
    registration.click()
    await wait(() => button('Save draft'), 'Real application form')
    assert(!doc.body.textContent.includes('Demo Mode'), 'Application comes from Profile')
    doc.querySelector('input[name=years]').value = '2'
    doc.querySelector('select[name=mode]').value = 'ONLINE'
    button('Submit for review').click()
    await wait(() => doc.body.textContent.includes('Under review'), 'Submitted application')
    await router.navigate('/')
    const homeMenu = await wait(() => doc.querySelector('[aria-label="Me"]'), 'Home menu trigger')
    homeMenu.click()
    const pending = await wait(() => button('Tutor Registration'), 'Pending registration menu entry')
    assert(pending.textContent.includes('Awaiting review') && !button('Tutor Mode'), 'Pending never authorizes Tutor mode')
    assert(tokenStore.access === token, 'Submission does not change the token')
    button('Log out').click()
    await wait(() => router.state.location.pathname === '/login' && !tokenStore.access, 'Logout clears the session')
    root.unmount()
    router.dispose()
    frame.remove()
    checks.push(width)
  }
  return { success: true, checks, writes }
}
run().then(result => {
  const pre = document.createElement('pre')
  pre.id = 'browser-results'
  pre.textContent = JSON.stringify(result)
  document.body.append(pre)
}).catch(error => {
  const pre = document.createElement('pre')
  pre.id = 'browser-results'
  pre.textContent = JSON.stringify({ success: false, error: error.stack })
  document.body.append(pre)
})
