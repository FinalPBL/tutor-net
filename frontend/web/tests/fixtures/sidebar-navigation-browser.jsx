import { createRoot } from 'react-dom/client'
import { createHashRouter, RouterProvider } from 'react-router-dom'
import { MyApplicationsPage } from '@/pages/my-applications'
import { MyNetworkPage } from '@/pages/my-network'
import { api, tokenStore } from '@/shared/api'
import '@/app/index.css'
const pause = () => new Promise(resolve => setTimeout(resolve, 240))
const assert = (value, message) => { if (!value) throw new Error(message) }
const tutorId = '123e4567-e89b-42d3-a456-426614174000'
const token = `fixture.${btoa(JSON.stringify({ sub: tutorId, roles: ['TUTOR'] }))}.fixture`
const unexpectedRequests = []
tokenStore.set(token)
api.defaults.adapter = async config => {
  const responses = {
    '/api/v1/users/me': { userId: tutorId, email: 'tutor@example.test', roles: ['TUTOR'] },
    '/api/v1/profiles/me': { userId: tutorId, fullName: 'Browser Tutor', tutor: { verificationStatus: 'VERIFIED' } },
  }
  if (config.method === 'get' && config.headers.get('Authorization') === `Bearer ${token}` && Object.hasOwn(responses, config.url)) {
    return { data: responses[config.url], status: 200, headers: {}, config }
  }
  unexpectedRequests.push(`${config.method} ${config.url}`)
  throw new Error('Unexpected sidebar fixture request')
}
async function run() {
  const checks = []
  const visual = new URLSearchParams(location.search).get('visual')
  const widths = visual ? [Number(visual)] : [390, 640, 768, 1440]
  for (const width of widths) {
    window.history.replaceState(null, '', location.pathname + location.search + '#/network')
    const frame = document.createElement('iframe')
    frame.style.cssText = `width:${width}px;height:1200px;border:0;display:block`
    document.body.append(frame)
    const doc = frame.contentDocument
    doc.head.innerHTML = '<style>' + document.querySelector('style').textContent + '</style>'
    doc.body.innerHTML = '<div id="app"></div>'
    const root = createRoot(doc.getElementById('app'))
    const router = createHashRouter([
      { path: '/network', element: <MyNetworkPage /> },
      { path: '/my-applications', element: <MyApplicationsPage /> },
    ])
    root.render(<RouterProvider router={router} />); await pause()
    const link = path => doc.querySelector(`a[href="#${path}"]`)
    const style = path => {
      const card = link(path)?.querySelector('section')
      assert(card, `Missing sidebar card for ${path}`)
      return frame.contentWindow.getComputedStyle(card)
    }
    const inactiveBackground = style('/my-applications').backgroundColor
    const dimensions = link('/my-applications').getBoundingClientRect()
    const railWidth = link('/my-applications').closest('[data-layout-slot="left"]').clientWidth
    assert(link('/network').getAttribute('aria-current') === 'page', 'connections active from existing route')
    link('/my-applications').click(); await pause()
    const active = link('/my-applications')
    const activeStyle = style('/my-applications')
    assert(active.getAttribute('aria-current') === 'page' && !link('/network').hasAttribute('aria-current'), 'application route sets only matching card active')
    assert(activeStyle.backgroundColor !== inactiveBackground, 'visible burgundy background replaces white card')
    assert(activeStyle.borderLeftWidth === '3px' && activeStyle.borderLeftColor !== 'rgba(0, 0, 0, 0)', 'visible 3px accent')
    const title = [...active.querySelectorAll('span')].find(el => el.textContent === 'Your Applications')
    assert(Number(frame.contentWindow.getComputedStyle(title).fontWeight) >= 700, 'active title is stronger')
    assert(active.textContent.includes('3') && active.textContent.includes('1 pending'), 'counts and pending badge preserved')
    const activeDimensions = active.getBoundingClientRect()
    const activeRailWidth = active.closest('[data-layout-slot="left"]').clientWidth
    // Applications has its own scrolling rail. Compare the card within the available rail width.
    assert(activeDimensions.height === dimensions.height && activeRailWidth - activeDimensions.width === railWidth - dimensions.width,
      `selection does not shift the card: inactive=${dimensions.width}×${dimensions.height}/${railWidth}, active=${activeDimensions.width}×${activeDimensions.height}/${activeRailWidth}`)
    const overflow = [...doc.querySelectorAll('body *')].filter(node => node.getBoundingClientRect().right > width + 1)
    assert(doc.documentElement.scrollWidth <= width,
      `responsive sidebar fits width: frame=${width}, scroll=${doc.documentElement.scrollWidth}, overflowing=${overflow.slice(0, 5).map(node => `${node.tagName} ${node.getAttribute('aria-label') ?? node.getAttribute('data-layout-slot') ?? ''}`).join(', ')}`)
    window.history.back(); await pause()
    assert(router.state.location.pathname === '/network' && link('/network').getAttribute('aria-current') === 'page' && !link('/my-applications').hasAttribute('aria-current'), 'browser Back restores Connections highlight')
    window.history.forward(); await pause()
    assert(router.state.location.pathname === '/my-applications' && link('/my-applications').getAttribute('aria-current') === 'page', 'browser Forward restores Applications highlight')
    checks.push(width)
    if (visual) { link('/my-applications').scrollIntoView({ block: 'center' }); return { success: true, checks } }
    root.unmount(); router.dispose(); frame.remove()
  }
  assert(unexpectedRequests.length === 0, `Unexpected API calls: ${unexpectedRequests.join(', ')}`)
  return { success: true, checks }
}
run().then(result => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify(result); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.stack }); document.body.append(pre) })
