import { createRoot } from 'react-dom/client'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { MessagingPage } from '@/pages/messaging'
import { OpportunityDetailPage } from '@/pages/opportunity-detail'
import { RequestSidePanel } from '@/pages/messaging/ui/RequestSidePanel'
import { resetMessagingView } from '@/pages/messaging/model/messagingViewState'
import { getPostsForFeed } from '@/features/feed'
import { getConversations, replaceConversations, resetConversations, sendMessage, startConversation } from '@/entities/conversation/model/conversationStore'
import { NETWORK_PEOPLE } from '@/entities/user'
import { api } from '@/shared/api'
import '@/app/index.css'

const pause = () => new Promise(resolve => setTimeout(resolve, 100))
const assert = (value, message) => { if (!value) throw new Error(message) }
const actor = 'u-1'
const maiId = '123e4567-e89b-42d3-a456-426614174001'
const lanId = '123e4567-e89b-42d3-a456-426614174002'
const recipientId = '123e4567-e89b-42d3-a456-426614174003'
const ids = { 'mai-tran': maiId, 'lan-pham': lanId, 'p-1': recipientId }
const currentThread = id => getConversations().find(item => item.id === id)
const unexpectedRequests = []
function assignFixtureIds() {
  replaceConversations(getConversations().map(thread => {
    const id = ids[thread.participantId]
    return id && thread.id !== id ? { ...thread, id } : thread
  }))
}

api.defaults.adapter = async config => {
  const match = /^\/api\/v1\/conversations\/([^/]+)\/messages$/.exec(config.url)
  if (config.method !== 'post' || !match || !Object.values(ids).includes(match[1])) {
    unexpectedRequests.push(`${config.method} ${config.url}`)
    throw new Error('Unexpected Messaging fixture request')
  }
  const { messageId, text } = JSON.parse(config.data)
  const conversationId = match[1]
  const sentAt = new Date().toISOString()
  // Feed the fixture store the message that a Firestore subscription would deliver.
  assert(sendMessage(conversationId, text, actor, sentAt), 'The fixture server only accepts messages to existing threads')
  return { data: { messageId, conversationId, senderUserId: actor, sentAt }, status: 201, headers: {}, config }
}

async function run() {
  const checks = []
  for (const width of [1440, 1280, 768, 390]) {
    resetConversations()
    resetMessagingView()
    const frame = document.createElement('iframe')
    frame.style.cssText = `width:${width}px;height:900px;border:0`
    document.body.append(frame)
    const doc = frame.contentDocument
    doc.open()
    doc.write(`<html><head><style>${document.querySelector('style').textContent}</style></head><body><div id="app"></div></body></html>`)
    doc.close()
    const view = frame.contentWindow
    const root = createRoot(doc.getElementById('app'))
    const router = createMemoryRouter([
      { path: '/messaging', element: <MessagingPage /> },
      ...['/', '/notifications', '/find-requests', '/my-applications'].map(path => ({ path, element: <h1>Return destination</h1> })),
      { path: '/opportunity/:opportunityId', loader: ({ params }) => getPostsForFeed().find(post => post.request?.id === params.opportunityId) ?? null, element: <OpportunityDetailPage /> },
    ], { initialEntries: ['/messaging'] })
    root.render(<RouterProvider router={router} />)
    await pause()
    assignFixtureIds()
    await pause()
    const button = text => [...doc.querySelectorAll('button')].find(item => item.textContent.trim() === text)
    const setValue = (element, value) => {
      const prototype = element.tagName === 'TEXTAREA' ? view.HTMLTextAreaElement.prototype : element.tagName === 'SELECT' ? view.HTMLSelectElement.prototype : view.HTMLInputElement.prototype
      Object.getOwnPropertyDescriptor(prototype, 'value').set.call(element, value)
      element.dispatchEvent(new view.Event(element.tagName === 'SELECT' ? 'change' : 'input', { bubbles: true }))
    }
    const select = name => [...doc.querySelectorAll('.messaging-conversation')].find(item => item.textContent.includes(name))
    assert(doc.documentElement.scrollWidth <= width, `Initial overflow ${width}`)
    for (const icon of doc.querySelectorAll('nav button:not([aria-label="Me"]) > span > svg')) {
      const rect = icon.getBoundingClientRect()
      assert(rect.width === 24 && rect.height === 24, 'Navbar icon is 24px')
      assert(icon.getAttribute('aria-hidden') === 'true' && icon.getAttribute('focusable') === 'false', 'Decorative nav icon')
      assert(icon.getAttribute('stroke-width') === '1.8', 'Shared outline stroke')
    }
    const activeNav = doc.querySelector('[aria-label="Messaging"]')
    const maroon = doc.createElement('span')
    maroon.style.color = 'var(--color-primary)'
    doc.body.append(maroon)
    assert(view.getComputedStyle(activeNav).color === view.getComputedStyle(maroon).color, 'Active uses maroon token')
    maroon.remove()
    activeNav.focus()
    assert(doc.activeElement === activeNav && parseFloat(view.getComputedStyle(activeNav).outlineWidth) >= 2, 'Navbar keyboard focus')
    assert(doc.querySelector('.messaging-compose svg').getAttribute('stroke-width') === '1.8', 'Compose matches outline system')
    assert(doc.querySelector('[aria-label="Messaging"]').getAttribute('aria-current') === 'page', 'Active route')
    assert(!doc.querySelector('dialog') && !doc.querySelector('#message-recipient'), 'Recipient picker hidden by default')
    assert(doc.querySelector('.messaging-compose svg'), 'Compose icon')
    assert(doc.querySelector('.messaging-compose').getAttribute('aria-label') === 'New message', 'Compose label')
    assert(doc.querySelector('.messaging-conversation').classList.contains('is-unread'), 'Unread styling')
    assert(doc.querySelector('[aria-label="Messaging"]').textContent.includes('4 unread messages'), 'Total across folders')
    assert(view.getComputedStyle(doc.querySelector('.messaging-preview')).textOverflow === 'ellipsis', 'Preview ellipsis')
    const search = doc.querySelector('#conversation-search')
    setValue(search, 'missing person')
    await pause()
    assert(doc.body.textContent.includes('No matching conversations'), 'Search empty state')
    setValue(search, 'mai')
    await pause()
    assert(select('Mai Tran') && !select('Lan Pham'), 'Search by name')
    setValue(search, '')
    await pause()
    button('Other conversations').click()
    await pause()
    assert(select('Vinh Tan Huynh') && !select('Mai Tran'), 'Other folder')
    button('Focused conversations').click()
    await pause()
    select('Mai Tran').click()
    await pause()
    assert(getConversations()[0].unread === 0, 'Unread cleared')
    assert(doc.querySelector('[aria-label="Messaging"]').textContent.includes('2 unread messages'), 'Navbar updates')
    assert(!select('Mai Tran').classList.contains('is-unread') && select('Mai Tran').classList.contains('is-selected'), 'Selected read state')
    assert((view.getComputedStyle(doc.querySelector('.messaging-back')).display !== 'none') === (width < 768), 'Back is mobile only')
    assert(doc.querySelector('.messaging-chat h2').textContent === 'Mai Tran', 'Selection updates chat')
    const viewRequest = button('View request')
    viewRequest.focus()
    viewRequest.click()
    await new Promise(resolve => setTimeout(resolve, 260))
    let panel = doc.querySelector('.messaging-request-panel')
    // Chrome virtual time does not advance compositor animations reliably in iframes.
    for (const animation of panel.getAnimations()) {
      assert(animation.effect.getTiming().duration === 225, 'Subtle drawer animation timing')
      animation.finish()
    }
    assert(panel.open && router.state.location.pathname === '/messaging', 'View request opens panel without leaving chat')
    assert(panel.querySelector('[data-request-id]').dataset.requestId === 'opportunity-feed-1', 'Panel uses conversation opportunity ID')
    assert(panel.textContent.includes('Math Tutor') && panel.textContent.includes('Mai Tran') && !panel.textContent.includes('English Tutor'), 'Correct request and poster')
    assert(panel.textContent.includes('Your application') && panel.textContent.includes('Accepted'), 'Shared offer status')
    assert(!panel.textContent.includes('Send an offer'), 'No duplicate offer form')
    const panelRect = panel.getBoundingClientRect()
    assert(panelRect.right <= width + 1 && panelRect.left >= 0 && panel.scrollWidth <= panel.clientWidth, `Panel fits ${width}: left=${panelRect.left}, right=${panelRect.right}, scroll=${panel.scrollWidth}, client=${panel.clientWidth}`)
    const viewportWidth = doc.documentElement.clientWidth
    assert(width < 768 ? Math.abs(panelRect.width - viewportWidth) < 1 : panelRect.width < viewportWidth * .65,
      `Responsive panel width: frame=${width}, viewport=${viewportWidth}, panel=${panelRect.width}`)
    assert(panel.contains(doc.activeElement), 'Panel receives focus')
    doc.querySelector('[aria-label="Close dialog"]').click()
    await pause()
    assert(!doc.querySelector('.messaging-request-panel') && doc.activeElement === viewRequest, 'Close restores trigger focus')
    assert(doc.querySelector('.messaging-context').textContent.includes('Accepted offer: 150k ₫ / session'), 'Accepted application price format')
    assert(!doc.querySelector('.messaging-trial') && !button('Propose a trial lesson') && !button('Schedule a regular session'), 'Dedicated lesson UI removed')
    assert(doc.querySelector('.messaging-context').textContent.includes('Matched') && doc.body.textContent.includes('You and Mai Tran are connected'), 'Matched relationship preserved')
    assert(doc.querySelectorAll('.messaging-message').length === 3 && doc.querySelector('.messaging-history').textContent.includes('trial lesson'), 'Ordinary message history preserved')
    assert(!doc.querySelector('.messaging-history section'), 'No leftover lesson containers')
    if (width < 768) { button('Back').click(); await pause() }
    select('Lan Pham').click()
    await pause()
    assert(doc.querySelector('.messaging-chat h2').textContent === 'Lan Pham', 'Switching conversation')
    assert(currentThread(lanId).unread === 0, 'Switch clears unread')
    button('View request').click()
    await pause()
    panel = doc.querySelector('.messaging-request-panel')
    assert(panel.querySelector('[data-request-id]').dataset.requestId === 'opportunity-feed-3' && panel.textContent.includes('English Tutor') && panel.textContent.includes('Pending'), 'Switch binds different request and offer')
    panel.dispatchEvent(new view.Event('cancel', { cancelable: true }))
    await pause()
    assert(!doc.querySelector('.messaging-request-panel'), 'Escape cancel closes panel')
    if (width < 768) { button('Back').click(); await pause() }
    select('Mai Tran').click()
    await pause()
    let input = doc.querySelector('#message-draft')
    const initialHeight = input.getBoundingClientRect().height
    const initialComposer = doc.querySelector('.messaging-composer').getBoundingClientRect()
    assert(initialHeight <= 48, `Compact initial input ${width}`)
    setValue(input, 'Line one\nLine two\nLine three')
    await pause()
    assert(input.getBoundingClientRect().height > initialHeight, 'Textarea grows with lines')
    setValue(input, 'Long line\n'.repeat(30))
    await pause()
    assert(input.getBoundingClientRect().height <= parseFloat(view.getComputedStyle(input).maxHeight) + 1, 'Textarea height capped')
    assert(input.scrollHeight > input.clientHeight, 'Long draft scrolls internally')
    setValue(input, '')
    await pause()
    assert(input.getBoundingClientRect().height === initialHeight, 'Textarea shrinks on deletion')
    assert(button('Send').disabled, 'Empty send disabled')
    setValue(input, '   ')
    await pause()
    assert(button('Send').disabled, 'Whitespace send disabled')
    setValue(input, 'Hello from browser')
    await pause()
    button('View request').click()
    await pause()
    doc.querySelector('.messaging-panel-full').click()
    await pause()
    assert(router.state.location.pathname === '/opportunity/opportunity-feed-1', 'Full details uses existing route')
    assert(button('Back to messaging'), 'Full details provides Messaging return')
    button('Back to messaging').click()
    await pause()
    assignFixtureIds()
    await pause()
    input = doc.querySelector('#message-draft')
    assert(doc.querySelector('.messaging-chat h2').textContent === 'Mai Tran' && input.value === 'Hello from browser', 'Full details round trip preserves conversation and draft')
    if (width < 768) { button('Back').click(); await pause() }
    const beforeCompose = getConversations()
    const compose = doc.querySelector('.messaging-compose')
    assert(compose.disabled && compose.title.includes('server peer lookup'), 'New message requires server peer lookup')
    compose.click()
    assert(!doc.querySelector('dialog') && getConversations() === beforeCompose, 'Disabled compose neither opens a picker nor creates a thread')
    select('Lan Pham').click()
    await pause()
    if (width < 768) { button('Back').click(); await pause() }
    select('Mai Tran').click()
    await pause()
    input = doc.querySelector('#message-draft')
    assert(input.value === 'Hello from browser', 'Draft survives blocked compose, Back and conversation switching')
    if (width < 768) { button('Back').click(); await pause() }
    button('Other conversations').click()
    await pause()
    button('Focused conversations').click()
    await pause()
    select('Mai Tran').click()
    await pause()
    input = doc.querySelector('#message-draft')
    assert(input.value === 'Hello from browser', 'Folder switch preserves draft')
    input.dispatchEvent(new view.KeyboardEvent('keydown', { key: 'Enter', isComposing: true, bubbles: true, cancelable: true }))
    assert(currentThread(maiId).messages.length === 3, 'IME Enter does not send')
    const shifted = new view.KeyboardEvent('keydown', { key: 'Enter', shiftKey: true, bubbles: true, cancelable: true })
    input.dispatchEvent(shifted)
    assert(!shifted.defaultPrevented, 'Shift Enter keeps newline behavior')
    assert(currentThread(maiId).messages.length === 3, 'Shift Enter does not send')
    input.dispatchEvent(new view.KeyboardEvent('keydown', { key: 'Enter', bubbles: true, cancelable: true }))
    await pause()
    assert(currentThread(maiId).messages.length === 4, 'Enter sends exactly once')
    assert(input.value === '', 'Send clears composer')
    assert(input.getBoundingClientRect().height === initialHeight, 'Send restores compact input')
    const afterSend = doc.querySelector('.messaging-composer').getBoundingClientRect()
    assert(Math.abs(initialComposer.height - afterSend.height) < 1 && Math.abs(initialComposer.bottom - afterSend.bottom) < 1, 'No success feedback layout shift')
    assert(!doc.body.textContent.includes('Message added to this demo conversation') && !doc.body.textContent.includes('reset on reload'), 'No technical UI copy')
    const longText = 'Long message '.repeat(80) + 'x'.repeat(300)
    setValue(input, longText)
    await pause()
    button('Send').click()
    await pause()
    assert(currentThread(maiId).messages.length === 5, 'Button sends exactly once')
    const history = doc.querySelector('.messaging-history')
    assert(history.scrollWidth <= history.clientWidth, `Message wrapping ${width}`)
    assert(history.scrollHeight - history.scrollTop - history.clientHeight < 2, 'Sent message visible')
    const headerTop = doc.querySelector('.messaging-chat-header').getBoundingClientRect().top
    history.scrollTop = 0
    history.dispatchEvent(new view.Event('scroll', { bubbles: true }))
    sendMessage(maiId, 'Scroll preservation test', 'mai-tran')
    await pause()
    assert(history.scrollTop === 0, 'Reading old messages preserves scroll')
    assert(doc.querySelector('.messaging-chat-header').getBoundingClientRect().top === headerTop, 'History scroll keeps header fixed')
    const composer = doc.querySelector('.messaging-composer').getBoundingClientRect()
    assert(composer.bottom <= view.innerHeight + 1, `Composer reachable ${width}`)
    assert(doc.documentElement.scrollWidth <= width, `Chat overflow ${width}`)
    input.focus()
    assert(doc.activeElement === input, 'Composer keyboard focus')
    assert(parseFloat(view.getComputedStyle(input).outlineWidth) >= 2, 'Visible composer focus')
    if (width < 768) {
      assert(view.getComputedStyle(doc.querySelector('.messaging-list')).display === 'none', 'Mobile chat only')
      button('Back').click()
      await pause()
      assert(view.getComputedStyle(doc.querySelector('.messaging-list')).display !== 'none', 'Mobile back to list')
    }
    startConversation('p-1', NETWORK_PEOPLE)
    assignFixtureIds()
    await pause()
    select('Ba Khang Huynh').click()
    await pause()
    assert(doc.querySelector('.messaging-chat h2').textContent === 'Ba Khang Huynh', 'New recipient')
    assert(doc.body.textContent.includes('Start the conversation'), 'Empty chat state')
    setValue(doc.querySelector('#message-draft'), 'hi')
    await pause()
    button('Send').click()
    await pause()
    const bubble = doc.querySelector('.messaging-bubble')
    assert(bubble.getBoundingClientRect().width >= 96, 'Short bubble has comfortable width')
    assert(parseFloat(view.getComputedStyle(bubble.querySelector('.messaging-timestamp')).fontSize) >= 12, 'Readable timestamp')
    if (width < 768) { button('Back').click(); await pause() }
    const threadCount = getConversations().length
    select('Ba Khang Huynh').click()
    await pause()
    assert(getConversations().length === threadCount && doc.querySelector('.messaging-bubble').textContent.includes('hi'), 'Existing conversation reused with messages intact')
    for (const person of NETWORK_PEOPLE) startConversation(person.id, NETWORK_PEOPLE)
    await pause()
    const list = doc.querySelector('.messaging-list-scroll')
    if (width < 768) { button('Back').click(); await pause() }
    assert(view.getComputedStyle(list).overflowY === 'auto', 'List scrolls independently')
    const headingTop = doc.querySelector('.messaging-list-heading').getBoundingClientRect().top
    list.scrollTop = list.scrollHeight
    assert(doc.querySelector('.messaging-list-heading').getBoundingClientRect().top === headingTop, 'List heading remains fixed')
    await router.navigate('/messaging')
    await pause()
    if (width < 768 && button('Back')) { button('Back').click(); await pause() }
    button('Focused conversations').click()
    await pause()
    select('Mai Tran').click()
    await pause()
    button('View request').click()
    await pause()
    doc.querySelector('.messaging-panel-full').click()
    await pause()
    assert(button('Back to messaging'), 'Messaging origin label')
    assert(router.state.location.state.conversationId === maiId, 'Conversation ID in history state')
    resetMessagingView()
    button('Back to messaging').click()
    await pause()
    assignFixtureIds()
    await pause()
    assert(doc.querySelector('.messaging-chat h2').textContent === 'Mai Tran', 'Back retains conversation')
    for (const [state, label, target, search] of [
      [{ origin: 'home' }, 'Back to home', '/', ''],
      [{ requestsReturnTo: '/find-requests?search=Math&sort=rate' }, 'Back to requests', '/find-requests', '?search=Math&sort=rate'],
      [{ applicationsReturnTo: '/my-applications?status=ACCEPTED' }, 'Back to applications', '/my-applications', '?status=ACCEPTED'],
      [null, 'Back to requests', '/find-requests', ''],
      [{ origin: 'invalid' }, 'Back to requests', '/find-requests', ''],
      [{ origin: 'applications', applicationsReturnTo: 'https://example.com' }, 'Back to applications', '/my-applications', ''],
    ]) {
      await router.navigate('/opportunity/opportunity-feed-1', { state })
      await pause()
      const back = button(label)
      back.focus()
      assert(doc.activeElement === back && parseFloat(view.getComputedStyle(back).outlineWidth) >= 2, 'Back keyboard focus')
      assert((doc.querySelector('main').textContent.match(/150k ₫ \/ session/g) ?? []).length === 1, 'Accepted price displayed once')
      assert(doc.documentElement.scrollWidth <= width, 'Detail has no horizontal overflow')
      back.click()
      await pause()
      assert(router.state.location.pathname === target && router.state.location.search === search, 'Safe Back destination and filters')
    }
    const countBeforeMessage = getConversations().length
    await router.navigate('/opportunity/opportunity-feed-1')
    await pause()
    assert(doc.body.textContent.includes('Parent’s budget:') && doc.body.textContent.includes('Accepted rate'), 'Detail distinguishes prices')
    button('Message Parent').click()
    await pause()
    assignFixtureIds()
    await pause()
    assert(router.state.location.pathname === '/messaging' && doc.querySelector('.messaging-chat h2').textContent === 'Mai Tran', 'Detail Message opens correct participant')
    assert(getConversations().length === countBeforeMessage && doc.body.textContent.includes('Accepted offer: 150k ₫ / session'), 'Message reuses contextual conversation and accepted price')
    checks.push(width)
    root.unmount()
    router.dispose()
    const unavailableRoot = createRoot(doc.getElementById('app'))
    unavailableRoot.render(<RequestSidePanel onClose={() => unavailableRoot.unmount()} />)
    await pause()
    assert(doc.querySelector('.messaging-request-panel').textContent.includes('Request unavailable'), 'Missing request unavailable state')
    assert(!doc.querySelector('.messaging-panel-full'), 'Unavailable request has no detail link')
    unavailableRoot.unmount()
    frame.remove()
  }
  assert(unexpectedRequests.length === 0, `Unexpected API calls: ${unexpectedRequests.join(', ')}`)
  return checks
}
run().then(checks => {
  const output = document.createElement('pre'); output.id = 'browser-results'; output.textContent = JSON.stringify({ success: true, checks }); document.body.append(output)
}).catch(error => {
  const output = document.createElement('pre'); output.id = 'browser-results'; output.textContent = JSON.stringify({ success: false, error: error.stack }); document.body.append(output)
})
