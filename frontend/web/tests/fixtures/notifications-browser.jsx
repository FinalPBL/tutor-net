import { createRoot } from 'react-dom/client'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { NotificationsPage } from '@/pages/notifications'
import { OpportunityDetailPage } from '@/pages/opportunity-detail'
import { getPostsForFeed } from '@/features/feed'
import { MessagingPage } from '@/pages/messaging'
import { getNotifications, resetNotifications, getFixtureUnreadNotificationCount } from '@/entities/notification'
import { getConversations, resetConversations, getUnreadMessageCount } from '@/entities/conversation/model/conversationStore'
import { resetMessagingView } from '@/pages/messaging/model/messagingViewState'
import '@/app/index.css'

const pause = () => new Promise(resolve => setTimeout(resolve, 100))
const assert = (value, message) => { if (!value) throw new Error(message) }
async function run() {
  const checks = []
  for (const width of [1440, 1280, 768, 390]) {
    resetNotifications()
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
      { path: '/notifications', element: <NotificationsPage /> },
      { path: '/messaging', element: <MessagingPage /> },
      { path: '/opportunity/:id', loader: ({ params }) => getPostsForFeed().find(post => post.request?.id === params.id), element: <OpportunityDetailPage /> },
    ], { initialEntries: ['/notifications'] })
    root.render(<RouterProvider router={router} />)
    await pause()
    const button = text => [...doc.querySelectorAll('button')].find(item => item.textContent.trim() === text)
    const rows = () => [...doc.querySelectorAll('[data-notification-id]')]
    const action = (row, text) => [...row.querySelectorAll('button')].find(item => item.textContent === text)
    assert(doc.documentElement.scrollWidth <= width, `No initial overflow ${width}`)
    assert(rows().length === 4, 'All notifications')
    assert(doc.querySelector('[aria-label="Notifications"]').getAttribute('aria-current') === 'page', 'Active nav')
    assert(doc.querySelector('[aria-label="Notifications"]').textContent.includes('3 unread notifications'), 'Notification badge')
    assert(doc.querySelector('[aria-label="Messaging"]').textContent.includes('4 unread messages'), 'Separate message badge')
    assert(!doc.body.textContent.includes('Trial lesson invitation') && !doc.body.textContent.includes('Plan your lessons'), 'Trial feature absent')
    const left = doc.querySelector('[data-layout-slot="left"]')
    const right = doc.querySelector('[data-layout-slot="right"]')
    assert((view.getComputedStyle(right).display !== 'none') === (width >= 1024), 'Right rail responsive')
    assert((view.getComputedStyle(left).display !== 'none') === (width >= 768), 'Left rail responsive')
    if (width >= 1280) {
      const main = doc.querySelector('main').getBoundingClientRect()
      assert(left.getBoundingClientRect().right <= main.left && main.right <= right.getBoundingClientRect().left, 'Three columns')
    }
    const tabs = [...doc.querySelectorAll('[role="tab"]')]
    const before = getNotifications()
    tabs[0].focus()
    tabs[0].dispatchEvent(new view.KeyboardEvent('keydown', { key: 'ArrowRight', bubbles: true }))
    await pause()
    assert(doc.activeElement === tabs[1] && tabs[1].getAttribute('aria-selected') === 'true', 'Keyboard activates Unread')
    assert(rows().length === 3 && getNotifications() === before, 'Filtering does not mark read')
    assert(parseFloat(view.getComputedStyle(tabs[1]).outlineWidth) >= 2, 'Visible tab focus')
    const messages = getUnreadMessageCount(getConversations())
    action(rows()[0], 'Mark as read').click()
    await pause()
    assert(rows().length === 2 && getFixtureUnreadNotificationCount(getNotifications(), 'u-1') === 2, 'Individual read in Unread')
    assert(doc.querySelector('[aria-label="Notifications"]').textContent.includes('2 unread notifications'), 'Badge updates')
    tabs[0].click()
    await pause()
    action(rows()[0], 'Mark as unread').click()
    await pause()
    assert(getFixtureUnreadNotificationCount(getNotifications(), 'u-1') === 3, 'Mark unread')
    const count = getConversations().length
    action(rows()[0], 'Message parent').click()
    await pause()
    assert(router.state.location.pathname === '/messaging' && doc.querySelector('.messaging-chat h2').textContent === 'Mai Tran', 'Correct matched conversation')
    assert(getConversations().length === count, 'No duplicate thread')
    await router.navigate('/notifications')
    await pause()
    action(rows()[0], 'View request').click()
    await pause()
    assert(router.state.location.pathname === '/opportunity/opportunity-feed-1', 'Correct request route')
    assert(button('Back to notifications'), 'Notifications origin label')
    const accepted = doc.querySelector('[aria-label="Accepted application"]')
    assert(accepted && doc.querySelector('h1').textContent === 'Your application was accepted', 'accepted outcome is primary')
    assert(accepted.textContent.includes('Accepted rate') && accepted.textContent.includes('150k ₫ / session'), 'accepted rate distinct from parent budget')
    assert(accepted.getBoundingClientRect().top < doc.querySelector('[data-post-header]').getBoundingClientRect().top, 'accepted summary precedes parent details')
    assert(!doc.body.textContent.includes('Request stats'), 'accepted request statistics are subdued')
    assert(doc.documentElement.scrollWidth <= width, 'accepted detail has no horizontal overflow')
    const messageAction = button('Message Parent')
    assert(messageAction && messageAction.getBoundingClientRect().height >= 44, 'primary parent messaging CTA')
    messageAction.click(); await pause()
    assert(router.state.location.pathname === '/messaging' && doc.querySelector('.messaging-chat h2').textContent === 'Mai Tran', 'detail message CTA uses existing parent thread')
    await router.navigate('/opportunity/opportunity-feed-1', { state: { origin: 'notifications' } }); await pause()
    button('Back to notifications').click()
    await pause()
    assert(router.state.location.pathname === '/notifications', 'Back returns to Notifications')
    await router.navigate('/notifications')
    await pause()
    const vinh = rows().find(row => row.dataset.notificationId === 'notification-message-vinh')
    action(vinh, 'Open conversation').click()
    await pause()
    assert(doc.querySelector('.messaging-chat h2').textContent.includes('Vinh'), 'Other-folder message target')
    await router.navigate('/notifications')
    await pause()
    button('Mark all as read').click()
    await pause()
    assert(getFixtureUnreadNotificationCount(getNotifications(), 'u-1') === 0 && !doc.querySelector('[aria-label="Notifications"]').textContent.includes('unread notifications'), 'Mark all updates navbar')
    assert(button('Mark all as read').disabled, 'No duplicate mark all action')
    assert(getUnreadMessageCount(getConversations()) <= messages, 'Opening Messaging manages its own state')
    const conversationSnapshot = getConversations()
    doc.querySelectorAll('[role="tab"]')[1].click()
    await pause()
    assert(doc.body.textContent.includes('No unread notifications.') && !rows().length, 'Unread empty state')
    assert(getConversations() === conversationSnapshot, 'Notification tabs do not change conversations')
    assert(doc.documentElement.scrollWidth <= width, `No final overflow ${width}`)
    assert([...doc.querySelectorAll('[role="tab"], button')].filter(item => item.textContent.includes('Mark all as read') || item.getAttribute('role') === 'tab').every(item => item.getBoundingClientRect().height >= 44), 'Touch target size')
    checks.push(width)
    root.unmount()
    router.dispose()
    frame.remove()
  }
  return checks
}
if (window.location.search === '?preview') {
  createRoot(document.getElementById('root')).render(<RouterProvider router={createMemoryRouter([{ path: '/notifications', element: <NotificationsPage /> }], { initialEntries: ['/notifications'] })} />)
} else run().then(checks => {
  const output = document.createElement('pre'); output.id = 'browser-results'; output.textContent = JSON.stringify({ success: true, checks }); document.body.append(output)
}).catch(error => {
  const output = document.createElement('pre'); output.id = 'browser-results'; output.textContent = JSON.stringify({ success: false, error: error.message }); document.body.append(output)
})
