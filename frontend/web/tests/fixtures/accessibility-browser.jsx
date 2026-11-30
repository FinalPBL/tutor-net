import { useState } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { createMemoryRouter, RouterProvider } from 'react-router-dom'
import { HomeFeed } from '@/widgets/home-feed/ui/HomeFeed'
import { MyApplicationsPage } from '@/pages/my-applications'
import { PlaceholderPage } from '@/pages/placeholder'
import { YourApplications } from '@/widgets/home-sidebar/ui/YourApplications'
import { OpportunityFilters, INITIAL_OPPORTUNITY_FILTERS } from '@/features/opportunity-filter'
import { TextField, TextAreaField, PillButton, OpportunityActionButton } from '@/shared/ui'
import { getPostsForFeed } from '@/features/feed'
import { FEED_ITEM_TYPES, OFFER_STATUS } from '@/shared/constants'
import '@/app/index.css'

const pause = () => new Promise(resolve => setTimeout(resolve, 120))
const assert = (value, message) => { if (!value) throw new Error(message) }
let disabledClicks = 0
export function Fields() {
  const [invalid, setInvalid] = useState(false)
  return <div>
    <p id="external-hint">External description</p>
    <TextField label="Name" hint="Name hint" error={invalid ? 'Name required' : ''} aria-describedby="external-hint" />
    <TextAreaField label="Notes" hint="Notes hint" error={invalid ? 'Notes required' : ''} aria-describedby="external-hint" />
    <TextField label="Password" type="password" />
    <PillButton onClick={() => setInvalid(!invalid)}>Validate</PillButton>
    <PillButton disabled onClick={() => disabledClicks++}>Disabled</PillButton>
    <OpportunityActionButton action={{ type: 'button', label: 'Closed', disabled: true, variant: 'muted' }} onApply={() => disabledClicks++} />
  </div>
}
export function Filters() {
  const [filters, setFilters] = useState(INITIAL_OPPORTUNITY_FILTERS)
  return <OpportunityFilters filters={filters} onChange={setFilters} onClear={() => setFilters(INITIAL_OPPORTUNITY_FILTERS)} resultCount={3} />
}
async function run() {
  const checks = []
  const posts = getPostsForFeed()
  const social = posts.find(post => post.type === FEED_ITEM_TYPES.SOCIAL_POST)
  const request = posts.find(post => post.request)
  const demoPosts = [{ ...social, content: 'A long teaching note. '.repeat(30) }, request]
  for (const width of [1440, 1280, 768, 390]) {
    const frame = document.createElement('iframe')
    frame.style.cssText = `width:${width}px;height:1000px;border:0`
    document.body.append(frame)
    const doc = frame.contentDocument
    doc.open()
    doc.write('<html><head><style>' + document.querySelector('style').textContent + '</style></head><body><div id="app"></div></body></html>')
    doc.close()
    const view = frame.contentWindow
    const root = createRoot(doc.getElementById('app'))
    const router = createMemoryRouter([
      { path: '/', element: <HomeFeed userInitials="MT" posts={demoPosts} applications={[]} onApply={() => {}} /> },
      { path: '/fields', element: <Fields /> },
      { path: '/my-applications', element: <MyApplicationsPage /> },
      { path: '/filters', element: <Filters /> },
      { path: '/notifications', element: <PlaceholderPage title="Notifications" /> },
      { path: '/yourapps', element: <YourApplications applications={[]} /> },
    ], { initialEntries: ['/fields'] })
    root.render(<QueryClientProvider client={new QueryClient()}><RouterProvider router={router} /></QueryClientProvider>)
    await pause()
    const button = text => [...doc.querySelectorAll('button')].find(node => node.textContent.trim() === text)
    const key = (node, value, shiftKey = false) => node.dispatchEvent(new view.KeyboardEvent('keydown', { key: value, shiftKey, bubbles: true, cancelable: true }))
    const go = async path => { await router.navigate(path); await pause() }
    const fieldIds = [...doc.querySelectorAll('input, textarea')].map(node => node.id)
    assert(new Set(fieldIds).size === fieldIds.length, 'Generated field IDs unique')
    for (const field of doc.querySelectorAll('input, textarea')) {
      assert([...doc.querySelectorAll('label')].some(label => label.htmlFor === field.id), 'Label connects to field')
    }
    const name = doc.querySelector('input')
    const notes = doc.querySelector('textarea')
    const description = field => field.getAttribute('aria-describedby').split(' ').map(id => doc.getElementById(id)?.textContent).join(' ')
    assert(description(name).includes('Name hint') && description(notes).includes('Notes hint'), 'Hints connected')
    button('Validate').focus()
    assert(parseFloat(view.getComputedStyle(button('Validate')).outlineWidth) >= 2, 'PillButton keyboard outline')
    button('Disabled').click()
    button('Closed').click()
    assert(disabledClicks === 0, 'Disabled actions do not run handlers')
    button('Validate').click()
    await pause()
    assert(doc.querySelector('input').id === fieldIds[0] && doc.querySelector('textarea').id === fieldIds[1], 'IDs stable across validation')
    assert(name.getAttribute('aria-invalid') === 'true' && notes.getAttribute('aria-invalid') === 'true', 'Invalid exposed')
    assert(description(name).includes('External description') && description(name).includes('Name required'), 'External plus error descriptions')
    assert(description(notes).includes('Notes required'), 'Textarea error association')
    button('Validate').click()
    await pause()
    assert(name.getAttribute('aria-invalid') === 'false' && description(name).includes('Name hint'), 'Validation clears without losing hint')

    await go('/')
    let tabs = [...doc.querySelectorAll('[role="tab"]')]
    const expanded = [...doc.querySelectorAll('button')].find(node => node.textContent === 'more')
    expanded.click()
    await pause()
    const socialArticle = expanded.closest('article')
    const like = socialArticle.querySelector('[aria-label="Like"]')
    like.click()
    await pause()
    const liked = like.getAttribute('aria-pressed')
    tabs[0].focus()
    key(tabs[0], 'ArrowRight')
    await pause()
    assert(doc.activeElement === tabs[1] && tabs[1].getAttribute('aria-selected') === 'true', 'Feed arrow activates and focuses')
    assert(!socialArticle.checkVisibility(), 'Filtered posts are hidden')
    key(tabs[1], 'End')
    await pause()
    assert(doc.activeElement === tabs[2] && socialArticle.checkVisibility(), 'Feed End selects community')
    assert(socialArticle.contains(expanded) && expanded.textContent.trim() === 'less', 'Post expansion survives hiding')
    assert(like.getAttribute('aria-pressed') === liked, 'Like state survives tabs')
    key(tabs[2], 'Home')
    await pause()
    assert(tabs[0].getAttribute('aria-selected') === 'true' && tabs.filter(node => node.tabIndex === 0).length === 1, 'Feed Home and roving tabindex')
    key(tabs[0], 'ArrowLeft')
    await pause()
    assert(doc.activeElement === tabs[2], 'Feed wrap left')
    const panel = doc.getElementById(tabs[2].getAttribute('aria-controls'))
    assert(panel?.getAttribute('role') === 'tabpanel', 'Feed controls panel')
    const reduced = view.matchMedia('(prefers-reduced-motion: reduce)').matches
    assert(view.getComputedStyle(panel).animationName === (reduced ? 'none' : 'feed-content-enter'), 'Feed respects motion preference beyond small containers')
    assert(view.getComputedStyle(tabs[2], '::after').animationName === (reduced ? 'none' : 'feed-tab-indicator'), 'Tab indicator respects motion preference')
    const pulse = doc.createElement('span')
    pulse.className = 'save-pulse'
    doc.body.append(pulse)
    assert(view.getComputedStyle(pulse).animationName === (reduced ? 'none' : 'save-pulse'), 'Save pulse respects motion preference')
    pulse.remove()

    await go('/my-applications')
    tabs = [...doc.querySelectorAll('[role="tab"]')]
    tabs[0].focus()
    key(tabs[0], 'ArrowRight')
    await pause()
    assert(doc.activeElement === tabs[1] && tabs[1].getAttribute('aria-selected') === 'true', 'Applications arrow activates')
    assert(new URLSearchParams(router.state.location.search).get('status') === OFFER_STATUS.PENDING, 'Existing application filter updated')
    key(tabs[1], 'End')
    await pause()
    assert(doc.activeElement === tabs[3] && tabs[3].getAttribute('aria-selected') === 'true', 'Applications End')
    key(tabs[3], 'Home')
    await pause()
    assert(doc.activeElement === tabs[0] && !router.state.location.search, 'Applications Home uses existing All filter')
    assert(tabs.every(tab => !tab.hasAttribute('aria-pressed')) && tabs.filter(tab => tab.tabIndex === 0).length === 1, 'Applications tab semantics')
    assert(doc.documentElement.scrollWidth <= width, 'Applications no horizontal overflow')

    await go('/filters')
    const trigger = doc.querySelector('[aria-haspopup="dialog"]')
    trigger.focus()
    trigger.click()
    await pause()
    let dialog = doc.querySelector('dialog')
    assert(dialog.open && dialog.matches(':modal') && dialog.contains(doc.activeElement), 'Drawer is modal and receives focus')
    const ids = [...doc.querySelectorAll('[id]')].map(node => node.id)
    assert(new Set(ids).size === ids.length, 'Drawer and desktop IDs unique')
    trigger.focus()
    assert(dialog.contains(doc.activeElement), 'Native modal prevents background focus')
    const controls = [...dialog.querySelectorAll('button:not(:disabled), input:not(:disabled), select:not(:disabled)')].filter(node => node.getClientRects().length)
    controls.at(-1).focus()
    key(controls.at(-1), 'Tab')
    assert(doc.activeElement === controls[0], 'Drawer Tab wraps')
    key(controls[0], 'Tab', true)
    assert(doc.activeElement === controls.at(-1), 'Drawer Shift Tab wraps')
    const math = [...dialog.querySelectorAll('button')].find(node => node.textContent.trim() === 'Math')
    assert(math, 'Math filter exists')
    math.click()
    await pause()
    dialog.dispatchEvent(new view.Event('cancel', { cancelable: true }))
    await pause()
    assert(!doc.querySelector('dialog') && doc.activeElement === trigger, 'Escape cancel restores trigger')
    trigger.click()
    await pause()
    dialog = doc.querySelector('dialog')
    const selectedMath = [...dialog.querySelectorAll('button')].find(node => node.textContent.trim() === 'Math')
    assert(selectedMath.getAttribute('aria-pressed') === 'true', 'Filter preserved across close and reopen')
    if (width < 1024) {
      const results = [...dialog.querySelectorAll('button')].find(node => node.textContent.trim() === 'Show 3 results')
      results.click()
      await pause()
      assert(!doc.querySelector('dialog') && doc.activeElement === trigger, 'Results closes and restores focus')
      trigger.click()
      await pause()
      dialog = doc.querySelector('dialog')
    }
    dialog.click()
    await pause()
    assert(!doc.querySelector('dialog') && doc.activeElement === trigger, 'Backdrop close restores focus')

    for (const [path, label, href] of [['/notifications', 'Back to Home', '/'], ['/yourapps', 'View all applications', '/my-applications']]) {
      await go(path)
      const link = [...doc.querySelectorAll('a')].find(node => node.textContent.trim() === label)
      assert(link && !link.querySelector('button') && link.getAttribute('href') === href, 'One valid navigation target')
      link.focus()
      assert(doc.activeElement === link && parseFloat(view.getComputedStyle(link).outlineWidth) >= 2, 'Link keyboard focus')
      link.click()
      await pause()
      assert(router.state.location.pathname === href, 'CTA navigation preserved')
    }
    checks.push(width)
    root.unmount()
    router.dispose()
    frame.remove()
  }
  return checks
}
run().then(checks => {
  const output = document.createElement('pre')
  output.id = 'browser-results'
  output.textContent = JSON.stringify({ success: true, checks })
  document.body.append(output)
}).catch(error => {
  const output = document.createElement('pre')
  output.id = 'browser-results'
  output.textContent = JSON.stringify({ success: false, error: error.stack })
  document.body.append(output)
})
