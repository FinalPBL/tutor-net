import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { resetMockOnboarding, getMockOnboarding } from '@/entities/onboarding'
import '@/app/index.css'

const pause = ms => new Promise(resolve => setTimeout(resolve, ms))
const assert = (value, message) => { if (!value) throw new Error(message) }
let requests = 0
window.fetch = () => { requests++; return Promise.reject(new Error('Network forbidden')) }
XMLHttpRequest.prototype.send = function () { requests++; throw new Error('Network forbidden') }

async function run() {
  const checks = []
  for (const width of [390, 768, 1440]) {
    resetMockOnboarding()
    const frame = document.createElement('iframe')
    frame.style.cssText = `width:${width}px;height:1000px;border:0`
    document.body.append(frame)
    const doc = frame.contentDocument
    doc.open()
    doc.write('<html><head><style>' + document.querySelector('style').textContent + '</style></head><body><div id="app"></div></body></html>')
    doc.close()
    let root = createRoot(doc.getElementById('app'))
    const client = new QueryClient()
    let router
    const mount = path => {
      router = createMemoryRouter(routeConfig, { initialEntries: [path] })
      root.render(<StrictMode><QueryClientProvider client={client}><RouterProvider router={router} /></QueryClientProvider></StrictMode>)
    }
    const remount = async path => { root.unmount(); router.dispose(); root = createRoot(doc.getElementById('app')); mount(path); await pause(120) }
    const text = () => doc.body.textContent
    const button = label => [...doc.querySelectorAll('button')].find(node => node.textContent.trim() === label)
    const link = label => [...doc.querySelectorAll('a')].find(node => node.textContent.trim() === label)
    const fill = (id, value) => {
      const input = doc.getElementById(id)
      Object.getOwnPropertyDescriptor(frame.contentWindow[input.tagName === 'SELECT' ? 'HTMLSelectElement' : 'HTMLInputElement'].prototype, 'value').set.call(input, value)
      input.dispatchEvent(new frame.contentWindow.Event(input.tagName === 'SELECT' ? 'change' : 'input', { bubbles: true }))
    }
    const submit = () => doc.querySelector('form').dispatchEvent(new frame.contentWindow.Event('submit', { bubbles: true, cancelable: true }))
    const checkPhotoUpload = async id => {
      const input = doc.getElementById(id)
      const uploader = input.parentElement
      const action = uploader.querySelector('button')
      if (id === 'tutorAvatar') {
        const basic = input.closest('section[aria-label="Basic information"]')
        const photo = input.closest('section[aria-label="Profile photo"]')
        assert(basic && basic.contains(doc.getElementById('application-fullName')) && basic.contains(doc.getElementById('application-location')), 'photo shares Basic Information card with text fields')
        const basicBounds = basic.getBoundingClientRect()
        const photoBounds = photo.getBoundingClientRect()
        assert(photoBounds.top >= doc.getElementById('application-location').getBoundingClientRect().bottom, 'photo below text fields')
        assert(photoBounds.left >= basicBounds.left && photoBounds.right <= basicBounds.right, 'photo fits inside card at ' + width)
        assert(frame.contentWindow.getComputedStyle(photo).borderTopWidth === '1px', 'subtle divider above photo')
        assert(doc.querySelectorAll('#tutorAvatar').length === 1, 'one tutor uploader')
      }
      assert(uploader.querySelectorAll('button').length === 1, 'one photo action without floating camera')
      const avatar = uploader.querySelector('span.grid')
      const bounds = avatar.getBoundingClientRect()
      assert(bounds.width >= 72 && bounds.width <= 76 && bounds.height === bounds.width, 'compact square avatar at ' + width)
      assert(action.getBoundingClientRect().height === 32, 'compact photo text action')
      assert(frame.contentWindow.getComputedStyle(action).borderTopWidth === '0px', 'photo action has no outlined button border')
      assert(action.querySelector('svg').getBoundingClientRect().width === 16, 'compact upload icon')
      let picked = false
      const originalClick = input.click
      input.click = () => { picked = true }
      action.click(); input.click = originalClick
      assert(picked, 'upload action opens the existing input')
      const choose = (name, type) => {
        Object.defineProperty(input, 'files', { configurable: true, value: [new frame.contentWindow.File(['preview'], name, { type })] })
        input.dispatchEvent(new frame.contentWindow.Event('change', { bubbles: true }))
      }
      choose('photo.png', 'image/png'); await pause(80)
      assert(uploader.querySelector('img[alt="Profile preview"]')?.src.startsWith('blob:'), 'photo preview preserved')
      assert(action.textContent === 'Change photo', 'single action allows replacing photo')
      choose('invalid.txt', 'text/plain'); await pause(80)
      assert(uploader.querySelector('[role="alert"]')?.textContent.includes('JPG or PNG'), 'existing upload validation preserved')
      choose('replacement.png', 'image/png'); await pause(80)
      assert(!uploader.querySelector('[role="alert"]'), 'valid replacement clears error')
    }

    const fits = label => assert(doc.documentElement.scrollWidth <= width + 1, label + ' responsive at ' + width)
    mount('/become-a-tutor'); await pause(150)
    assert(router.state.location.pathname === '/register', 'direct tutor entry without mock registration')
    assert(!doc.getElementById('fullName') && !doc.querySelector('input[type="radio"]'), 'Register only credentials')
    fill('identifier', 'student@example.com'); fill('password', 'password123'); fill('confirmPassword', 'password123')
    doc.querySelector('input[type="checkbox"]').click(); await pause(50)
    submit(); submit(); await pause(50)
    assert(button('Creating account...')?.disabled, 'registration loading')
    await pause(750)
    assert(router.state.location.pathname === '/verify', 'registration opens check email')
    assert(getMockOnboarding().role === 'learner', 'default Learner')
    await router.navigate('/'); await pause(80)
    assert(router.state.location.pathname === '/verify', 'unverified cannot enter Dashboard')
    fits('Check Email')
    assert((text().match(/student@example.com/g) ?? []).length === 1 && !doc.getElementById('verification-email'), 'email once without input')
    submit(); await pause(50); assert(button('Sending...')?.disabled, 'resend pending'); await pause(750)
    assert(text().includes('Verification email resent.'), 'resend success')
    const panel = doc.querySelector('details')
    assert(panel && !panel.open, 'demo panel collapsed')
    panel.querySelector('summary').click()
    doc.querySelector('input[type="checkbox"]').click(); await pause(50); submit(); await pause(750)
    assert(doc.querySelector('[role="alert"]')?.textContent.includes("couldn't resend"), 'resend failure')
    for (const [scenario, heading] of [['expired', 'Verification Link Expired'], ['invalid', 'Invalid Verification Link'], ['failed', 'Verification Failed']]) {
      await router.navigate('/verify/result?scenario=' + scenario); await pause(1100)
      assert(text().includes(heading), heading)
      assert(getMockOnboarding().status === 'REGISTERED_UNVERIFIED', 'failures never advance')
      if (scenario === 'failed') { button('Try again').click(); await pause(60); assert(button('Verifying...')?.disabled, 'retry loading'); await pause(1100) }
    }
    await router.navigate('/verify/result'); await pause(1100)
    assert(text().includes('Invalid Verification Link'), 'missing scenario invalid')
    await router.navigate('/verify'); await pause(80)
    doc.querySelector('details summary').click(); link('Open simulated verification link').click(); await pause(80)
    assert(button('Verifying...')?.disabled, 'verification loading')
    await pause(1100)
    assert(doc.activeElement.id === 'verification-title', 'result receives focus')
    link('Go to Dashboard').click(); await pause(150)
    assert(router.state.location.pathname === '/' && text().includes('Your Learner Dashboard'), 'verified goes directly to Dashboard')
    assert(!getMockOnboarding().learnerProfileCompleted, 'Dashboard needs no profile')
    fits('Dashboard')
    await remount('/')
    assert(text().includes('Your Learner Dashboard'), 'Dashboard survives refresh/remount')
    for (const old of ['/onboarding/role', '/onboarding/profile']) { await router.navigate(old); await pause(80); assert(router.state.location.pathname === '/', 'legacy route redirects Dashboard') }
    doc.querySelector('button[aria-label="Create request"]').click(); await pause(100)
    assert(text().includes('Complete your learner profile') && !doc.querySelector('dialog[open]'), 'composer gated before request')
    await router.navigate('/learn/find-tutors'); await pause(80)
    assert(text().includes('Complete your learner profile'), 'direct find tutor gated')
    link('Complete Learner Profile').click(); await pause(100)
    submit(); await pause(60); assert(doc.querySelector('[role="alert"]'), 'profile validation')
    link('Back to Dashboard').click(); await pause(80)
    assert(!getMockOnboarding().learnerProfileCompleted, 'can cancel completion')
    link('Post Learning Request').click(); await pause(80); link('Complete Learner Profile').click(); await pause(80)
    await checkPhotoUpload('learnerAvatar')
    fill('grade', '9'); fill('location', 'hai-chau'); doc.querySelector('#learner-subjects button').click(); await pause(80); submit(); await pause(100)
    assert(getMockOnboarding().learnerProfileCompleted && doc.querySelector('dialog[open]'), 'completed profile resumes request')
    button('Cancel').click(); await pause(100)
    link('Find Tutors').click(); await pause(100)
    assert(text().includes('Vinh Tan Huynh'), 'sample tutor search available')
    fits('Find Tutors')
    link('Back to Dashboard').click(); await pause(80)
    link('My Profile').click(); await pause(100)
    assert(text().includes('student@example.com') && text().includes('Personal Information'), 'profile uses onboarding identity')
    assert(doc.querySelector('[aria-current="page"]')?.textContent.includes('Me'), 'Me navigation active')
    fits('My Profile')
    button('Change Password').click(); await pause(60)
    assert(text().includes('No password has been changed.'), 'password UI does not fake success')
    button('Close').click(); await pause(60)
    button('Edit Profile').click(); await pause(80)
    fill('profile-name', 'Demo Learner'); fill('profile-phone', '0901234567'); await pause(80)
    button('Save Profile').click(); await pause(100)
    assert(text().includes('Demo Learner') && text().includes('Profile updated (mock).'), 'personal profile saved')
    button('Edit Profile').click(); await pause(60); fill('profile-name', 'Discard me'); await pause(60)
    button('Cancel').click(); await pause(60); button('Discard').click(); await pause(80)
    assert(!doc.getElementById('profile-name') && text().includes('Demo Learner'), 'Cancel keeps saved profile')
    button('Become a Tutor').click(); await pause(100)
    assert(getMockOnboarding().tutorApplication === 'DRAFT' && getMockOnboarding().role === 'learner', 'draft keeps Learner')
    await checkPhotoUpload('tutorAvatar')
    submit(); await pause(80); assert(doc.querySelector('[role="alert"]'), 'tutor profile validated')
    fill('headline', 'Math tutor'); fill('experienceYears', '2'); fill('application-location', 'Da Nang')
    await pause(80); button('Save Draft').click(); await pause(80)
    fill('headline', 'Unsaved change'); await pause(60)
    link('Back to My Profile').click(); await pause(80)
    assert(doc.querySelector('dialog[open]')?.textContent.includes('Leave without saving'), 'unsaved draft navigation warns')
    button('Keep editing').click(); await pause(60)
    button('Cancel').click(); await pause(80); button('Discard unsaved changes').click(); await pause(100)
    assert(router.state.location.pathname === '/me', 'Cancel returns to Profile after confirmation')
    button('Continue Tutor Registration').click(); await pause(80)
    await remount('/become-a-tutor')
    assert(doc.getElementById('headline').value === 'Math tutor' && doc.getElementById('application-fullName').value === 'Demo Learner', 'saved draft survives refresh')
    doc.querySelector('#tutor-subjects button').click(); doc.querySelector('#tutor-grades button').click(); await pause(80)
    fits('Tutor profile'); submit(); submit(); await pause(80)
    assert(button('Submitting…')?.disabled, 'application submission loading and disabled')
    await pause(650)
    assert(text().includes('Application submitted'), 'submission state')
    const resultCard = doc.querySelector('.tutor-application-result')
    const resultMain = resultCard.closest('main')
    const developerPanel = [...resultMain.querySelectorAll('details')].find(el => el.textContent.includes('Developer Demo Panel'))
    assert(resultCard.getBoundingClientRect().left === developerPanel.getBoundingClientRect().left && resultCard.getBoundingClientRect().right === developerPanel.getBoundingClientRect().right, 'confirmation and developer panel share margins')
    assert(Math.abs(resultMain.getBoundingClientRect().bottom - developerPanel.getBoundingClientRect().bottom) <= 1, 'content container has no empty tail')
    const branding = doc.querySelector('.tutor-onboarding-presentation > aside')
    if (width >= 1024) assert(branding.getBoundingClientRect().top === resultMain.getBoundingClientRect().top, 'desktop columns top aligned')
    assert(getMockOnboarding().tutorApplication === 'SUBMITTED' && getMockOnboarding().role === 'learner', 'no auto Tutor promotion')
    await remount('/become-a-tutor')
    assert(text().includes('Awaiting review (simulation)'), 'submission survives refresh')
    const reviewPanel = [...doc.querySelectorAll('details')].find(node => node.textContent.includes('Simulate Rejected'))
    reviewPanel.querySelector('summary').click(); button('Simulate Rejected').click(); await pause(100)
    assert(text().includes('Please clarify your teaching experience'), 'specific rejection feedback')
    button('Edit and Resubmit').click(); await pause(100)
    assert(doc.getElementById('headline').value === 'Math tutor', 'resubmit retains draft')
    submit(); await pause(650)
    const approvedPanel = [...doc.querySelectorAll('details')].find(node => node.textContent.includes('Simulate Approved'))
    approvedPanel.querySelector('summary').click(); button('Simulate Approved').click(); await pause(100)
    assert(text().includes('Tutor Application Approved'), 'approved demo state')
    link('Back to My Profile').click(); await pause(100)
    assert(text().includes('LEARNER') && text().includes('TUTOR (demo)'), 'approved retains Learner plus demo Tutor')
    assert(getMockOnboarding().role === 'learner', 'approval does not alter authentication role')
    link('Back to Dashboard').click(); await pause(100)
    assert(text().includes('Your Learner Dashboard') && text().includes('View tutor application'), 'Dashboard stays Learner')
    assert(!localStorage.getItem('access_token') && !localStorage.getItem('refresh_token'), 'no auth tokens')
    assert(requests === 0, 'zero backend requests')
    checks.push(width)
    root.unmount(); router.dispose(); client.clear(); frame.remove()
  }
  resetMockOnboarding()
  return checks
}
run().then(checks => {
  const output = document.createElement('pre'); output.id = 'browser-results'
  output.textContent = JSON.stringify({ success: true, checks, requests }); document.body.append(output)
}).catch(error => {
  const output = document.createElement('pre'); output.id = 'browser-results'
  output.textContent = JSON.stringify({ success: false, error: error.message }); document.body.append(output)
})
