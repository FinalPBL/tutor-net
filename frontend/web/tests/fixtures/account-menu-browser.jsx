import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { registerMockAccount, verifyMockEmail, resetMockOnboarding, startMockTutorApplication, submitMockTutorApplication, reviewMockTutorApplication, getMockOnboarding, saveMockTutorDraft } from '@/entities/onboarding'
import '@/app/index.css'
const pause = () => new Promise(resolve => setTimeout(resolve, 120))
const assert = (value, message) => { if (!value) throw new Error(message) }
let requests = 0
window.fetch = () => { requests++; throw new Error('Network forbidden') }
XMLHttpRequest.prototype.send = function () { requests++; throw new Error('Network forbidden') }
async function run() {
  const checks = []
  for (const width of [390, 768, 1440]) {
    localStorage.clear(); resetMockOnboarding(); registerMockAccount('dropdown@example.com'); verifyMockEmail()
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
    const applicationIcon = button('Become a Tutor').querySelector('svg').getBoundingClientRect()
    assert(applicationIcon.width === 16 && applicationIcon.height === 16, 'application icon keeps compact size')
    const menu = doc.querySelector('[role="menu"]').getBoundingClientRect()
    const trigger = doc.querySelector('[aria-label="Me"]').getBoundingClientRect()
    assert(menu.top >= trigger.bottom && menu.right <= width + 1, `anchored dropdown fits viewport: width=${width}, menu.top=${menu.top}, menu.right=${menu.right}, trigger.bottom=${trigger.bottom}`)
    button('Become a Tutor').click(); await pause()
    assert(router.state.location.pathname === '/become-a-tutor' && button('Apply to Become a Tutor'), 'existing onboarding opens')
    startMockTutorApplication(); await router.navigate('/'); await pause(); await open()
    assert(button('Tutor Registration')?.textContent.includes('Continue registration'), 'draft registration subtitle')
    saveMockTutorDraft({ headline: 'Saved teaching draft' }); submitMockTutorApplication(); await pause()
    assert(button('Tutor Registration')?.textContent.includes('Awaiting review') && !button('Tutor Mode'), 'pending registration has clear subtitle and cannot switch')
    button('Tutor Registration').click(); await pause()
    assert(doc.body.textContent.includes('Under review') && doc.body.textContent.includes('View Application Details'), 'pending opens details')
    reviewMockTutorApplication('REJECTED'); await pause()
    await router.navigate('/me'); await pause()
    assert(doc.body.textContent.includes('Rejected (demo)'), 'profile rejection status')
    await open(); button('Tutor Registration').click(); await pause()
    assert(button('Edit and Resubmit'), 'rejected next action')
    button('Edit and Resubmit').click(); await pause()
    assert(getMockOnboarding().tutorDraft.headline === 'Saved teaching draft', 'reopening preserves saved draft')
    submitMockTutorApplication(); reviewMockTutorApplication('APPROVED')
    await router.navigate('/'); await pause(); await open()
    assert(button('Tutor Mode') && !button('Become a Tutor'), 'approved demo mode menu')
    assert(button('Learner Mode').getAttribute('aria-checked') === 'true', 'learner active')
    const modeIcon = button('Learner Mode').querySelector('svg').getBoundingClientRect()
    assert(modeIcon.width === 16 && modeIcon.height === 16, 'active mode check keeps compact size')
    const beforeModeSwitch = JSON.stringify(getMockOnboarding())
    button('Tutor Mode').click(); await pause()
    assert(doc.body.textContent.includes('Your tutor preview'), 'tutor dashboard updates')
    await open(); assert(button('Tutor Mode').getAttribute('aria-checked') === 'true', 'tutor active')
    button('My Profile').click(); await pause()
    assert(doc.body.textContent.includes('TUTOR (demo)') && !doc.body.textContent.includes('Become a Tutor'), 'profile consistent')
    await open(); button('Learner Mode').click(); await pause()
    assert(doc.body.textContent.includes('Your Learner Dashboard'), 'learner dashboard restored')
    assert(JSON.stringify(getMockOnboarding()) === beforeModeSwitch, 'switching preserves identity, profile, roles and application')
    await open(); button('Log out').click(); await pause()
    assert(router.state.location.pathname === '/login', 'logout exits preview')
    registerMockAccount('isolated@example.com'); verifyMockEmail(); startMockTutorApplication(); submitMockTutorApplication()
    localStorage.setItem('access_token', 'existing-auth-session')
    await router.navigate('/become-a-tutor'); await pause(); await pause()
    assert(doc.getElementById('application-fullName') && doc.body.textContent.includes('Demo Mode'), 'authenticated demo opens existing form')
    assert(getMockOnboarding().tutorApplication === 'DRAFT' && getMockOnboarding().tutorDraft.headline === '', 'anonymous application isolated')
    const fill = (id, value) => {
      const input = doc.getElementById(id)
      Object.getOwnPropertyDescriptor(frame.contentWindow.HTMLInputElement.prototype, 'value').set.call(input, value)
      input.dispatchEvent(new frame.contentWindow.Event('input', { bubbles: true }))
    }
    fill('application-fullName', 'Demo Teacher'); fill('application-location', 'Da Nang'); fill('headline', 'Local demo headline'); fill('experienceYears', '2')
    doc.querySelector('#tutor-subjects button').click(); doc.querySelector('#tutor-grades button').click(); await pause()
    button('Save Draft').click(); await pause()
    assert(getMockOnboarding().tutorDraft.headline === 'Local demo headline', 'signed-in demo saves local draft')
    await router.navigate('/me'); await pause(); await open()
    assert(button('Tutor Registration') && doc.body.textContent.includes('Draft (demo)'), 'signed-in menu and profile draft match')
    button('Tutor Registration').click(); await pause()
    assert(doc.getElementById('headline').value === 'Local demo headline', 'signed-in draft restored')
    button('Submit Application').click(); await new Promise(resolve => setTimeout(resolve, 750))
    assert(doc.body.textContent.includes('Under review'), 'signed-in demo submission')
    button('Simulate Approved').click(); await pause()
    await router.navigate('/me'); await pause(); await open()
    assert(doc.body.textContent.includes('Approved (demo)') && !button('Tutor Mode'), 'demo approval status never authorizes signed-in tutor')
    assert(localStorage.getItem('access_token') === 'existing-auth-session', 'auth token preserved')
    assert(requests === 0, 'demo never calls backend')
    localStorage.clear()
    root.unmount(); router.dispose(); frame.remove(); checks.push(width)
  }
  return { success: true, checks, requests }
}
run().then(result => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify(result); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.stack }); document.body.append(pre) })
