/* eslint-disable react-refresh/only-export-components */
// eslint-disable-next-line no-unused-vars
import React, { useState } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter, Link, useLocation } from 'react-router-dom'
import { HomeLayout } from '@/widgets/home-layout'
import { Workspace } from '@/widgets/profile-sidebar/ui/Workspace'
import { ApplicationOverview } from '@/widgets/profile-sidebar/ui/ApplicationOverview'
import { RequestHeading, RequestMetadata, RequestFooter } from '@/entities/opportunity'
import { Card, PillButton, OverflowMenu, ConfirmDialog } from '@/shared/ui'
import { useProfileWorkspaceState } from '@/features/edit-profile/model/useProfileWorkspaceState'
import { usePageScrollRestoration } from '@/shared/model/usePageScrollRestoration'
import '@/app/index.css'
import '@/pages/my-applications/ui/myApplications.css'

const pause = () => new Promise(resolve => setTimeout(resolve, 40))
const assert = (condition, text) => { if (!condition) throw new Error(text) }
let confirmed = 0
function MenuConfirmation() {
  const [open, setOpen] = useState(false)
  return <><OverflowMenu label="Post options" items={[{ label: 'Disabled action', disabled: true, onSelect: () => {} }, { label: 'Delete post', onSelect: () => setOpen(true) }]} /><ConfirmDialog open={open} title="Delete post?" confirmLabel="Delete post" cancelLabel="Keep post" onCancel={() => setOpen(false)} onConfirm={() => { confirmed++; setOpen(false) }} /></>
}
// Navigate within the same viewport/root so rail drift between route layouts cannot hide
// behind independent screenshots. No Backend requests or authentication fixtures are involved.
const paths = ['/', '/network', '/my-applications', '/find-requests', '/my-requests', '/my-learning', '/my-teaching', '/notifications']
function RouteLayout({ ownerDocument }) {
  const { pathname } = useLocation()
  usePageScrollRestoration(`${ownerDocument.defaultView.innerWidth}:${pathname}`, ownerDocument)
  const right = ['/', '/my-applications', '/my-requests', '/my-learning', '/my-teaching'].includes(pathname)
  return <HomeLayout header={<header className="h-16"><nav className="flex flex-wrap gap-2 text-xs">{paths.map((path, index) => <Link key={path} to={path} data-route={path}>Page {index + 1}</Link>)}</nav></header>}
    left={pathname === '/find-requests' ? <Card><h2>Filters</h2><button type="button">Location and schedule</button></Card> : <Workspace editable />}
    center={<section style={{ minHeight: 1800 }}><h1>{pathname}</h1><PillButton>View request</PillButton></section>}
    right={right && <ApplicationOverview applications={[]} />} />
}
function WorkspaceDestination() {
  const { pathname } = useLocation()
  const { editing, security } = useProfileWorkspaceState()
  return <output data-destination={pathname} data-editing={editing} data-security={security} />
}
async function workspaceChecks() {
  for (const learner of [false, true]) for (const label of [learner ? 'Create Request' : 'View My Profile', 'Edit Profile', 'Account Settings']) {
    const host = document.createElement('div'); document.body.append(host)
    const root = createRoot(host)
    function View() {
      const { pathname } = useLocation()
      return pathname === '/' ? <Workspace learner={learner} editable /> : <WorkspaceDestination />
    }
    root.render(<MemoryRouter><View /></MemoryRouter>); await pause()
    const link = [...host.querySelectorAll('a')].find(node => node.textContent === label)
    link.click(); await pause()
    const destination = host.querySelector('output')
    assert(destination?.dataset.destination === (label === 'Create Request' ? '/learn/create-request' : '/me'), `${label}: wrong destination`)
    if (label === 'Edit Profile') assert(destination.dataset.editing === 'true', 'Edit Profile must open existing editor')
    if (label === 'Account Settings') assert(destination.dataset.security === 'Account Settings', 'Account Settings must open existing settings')
    root.unmount(); host.remove()
  }
}
async function navigationChecks() {
  const checks = []
  for (const width of [768, 1024, 1440, 1920]) {
    const frame = document.createElement('iframe')
    frame.style.cssText = `width:${width}px;height:900px;border:0;display:block`
    document.body.append(frame)
    const doc = frame.contentDocument
    doc.open(); doc.write('<!doctype html><html><head></head><body><div id="root"></div></body></html>'); doc.close()
    document.querySelectorAll('style').forEach(style => doc.head.append(style.cloneNode(true)))
    const root = createRoot(doc.getElementById('root'))
    root.render(<MemoryRouter><RouteLayout ownerDocument={doc} /></MemoryRouter>)
    await pause()
    const home = doc.querySelector('[data-layout-slot="left"]').getBoundingClientRect()
    const mainStart = doc.querySelector('main').getBoundingClientRect().left
    for (const path of [...paths.slice(1), '/', '/network', '/']) {
      doc.querySelector(`[data-route="${path}"]`).click()
      await pause()
      const rail = doc.querySelector('[data-layout-slot="left"]').getBoundingClientRect()
      const main = doc.querySelector('main').getBoundingClientRect()
      const context = `${width}:${path}`
      for (const key of ['left', 'top', 'width']) assert(Math.abs(rail[key] - home[key]) < 1, `${context}: sidebar ${key} shifted (${home[key]} -> ${rail[key]})`)
      assert(Math.abs(main.left - mainStart) < 1, `${context}: main start shifted`)
      assert(doc.documentElement.scrollWidth <= width + 1, `${context}: horizontal overflow`)
      if (!doc.querySelector('[data-layout-slot="right"]')) {
        const container = doc.querySelector('.page-container')
        const box = container.getBoundingClientRect()
        const padding = parseFloat(frame.contentWindow.getComputedStyle(container).paddingRight)
        assert(Math.abs(main.right - (box.right - padding)) < 1, `${context}: two-column main does not fill the freed space`)
      }
    }
    if (width >= 1024) {
      doc.querySelector('[data-route="/my-applications"]').click(); await pause()
      doc.querySelector('main').scrollTop = 220
      assert(doc.querySelector('main').scrollTop === 220, `${width}: feed cannot scroll`)
      // dump-dom virtual time does not reliably deliver compositor scroll events.
      doc.querySelector('main').dispatchEvent(new frame.contentWindow.Event('scroll')); await pause()
      doc.querySelector('[data-route="/network"]').click(); await pause()
      assert(doc.querySelector('main').scrollTop === 0, `${width}: new route starts at top`)
      doc.querySelector('[data-route="/my-applications"]').click(); await pause()
      assert(doc.querySelector('main').scrollTop === 220, `${width}: route scroll position restored`)
      assert(frame.contentWindow.scrollY === 0, `${width}: document scrolls along with feed`)
      assert(doc.querySelector('header').getBoundingClientRect().top === 0, `${width}: navbar moved while feed scrolls`)
      assert(Math.abs(doc.querySelector('[data-layout-slot="left"]').getBoundingClientRect().top - home.top) < 1, `${width}: sidebar moved while feed scrolls`)
    }
    checks.push(width)
    root.unmount(); frame.remove()
  }
  return checks
}
async function run() {
  const checks = []
  for (const width of [390, 768, 1024, 1440, 1920]) for (const right of [true, false]) for (const learner of [false, true]) {
    const frame = document.createElement('iframe')
    frame.style.cssText = `width:${width}px;height:900px;border:0;display:block`
    document.body.append(frame)
    const doc = frame.contentDocument
    doc.open(); doc.write('<!doctype html><html><head></head><body><div id="root"></div></body></html>'); doc.close()
    document.querySelectorAll('style').forEach(style => doc.head.append(style.cloneNode(true)))
    const root = createRoot(doc.getElementById('root'))
    const view = { subject: { label: 'VeryLongSubject'.repeat(30) }, grade: { label: 'Grade 10' }, schedule: 'Mon 18:00–20:00', location: 'A long district and province', mode: 'Hybrid', created: '4 Dec 2026' }
    root.render(<MemoryRouter><HomeLayout left={<><Card padding="flush"><h2 className="p-4">Profile</h2><Workspace embedded learner={learner} editable /></Card><footer>Footer links</footer></>} center={<section className="my-applications-workspace"><div className="my-applications-list"><Card><h1>My Applications</h1></Card><div role="tabpanel"><Card><RequestHeading view={view} title={'LongTitle'.repeat(40)} status="OPEN" /><RequestMetadata view={view} /><RequestFooter view={view}><div className="flex gap-2"><PillButton>Go to My Teaching</PillButton><PillButton>View request</PillButton></div></RequestFooter></Card></div></div></section>} right={right && <ApplicationOverview applications={[{ status: 'PENDING' }, { status: 'ACCEPTED' }]} />} /></MemoryRouter>)
    await pause()
    const main = doc.querySelector('main').getBoundingClientRect()
    assert(doc.documentElement.scrollWidth <= width + 1, `${width}: horizontal page overflow`)
    assert(main.right <= width + 1, `${width}: main exceeds viewport`)
    const summary = doc.querySelector('[data-layout-slot="right"]')
    if (right && width >= 1024) assert(main.right <= summary.getBoundingClientRect().left + 1, `${width}: main overlaps summary`)
    for (const button of doc.querySelectorAll('main button')) {
      const box = button.getBoundingClientRect()
      assert(box.width > 0 && box.left >= main.left - 1 && box.right <= main.right + 1, `${width}: CTA outside main`)
    }
    for (const link of doc.querySelectorAll('[aria-label="Personal workspace actions"] a')) {
      assert(link.scrollWidth <= link.clientWidth + 1, `${width}: workspace action clips`)
      assert(['/me', ...(learner ? ['/learn/create-request'] : [])].includes(link.getAttribute('href')), `${width}: unsupported workspace route`)
    }
    for (const node of doc.querySelectorAll('.page-container, main, .page-sidebar, .my-applications-list')) {
      const overflow = frame.contentWindow.getComputedStyle(node).overflowY
      assert(node.tagName === 'MAIN' && width >= 1024 ? overflow === 'auto' : !['auto', 'scroll', 'hidden'].includes(overflow), `${width}: wrong scroll owner`)
    }
    const leftPanel = doc.querySelector('[data-layout-slot="left"]')
    assert(frame.contentWindow.getComputedStyle(leftPanel).backgroundColor === 'rgba(0, 0, 0, 0)', `${width}: rail has opaque background`)
    if (right) {
      assert(frame.contentWindow.getComputedStyle(summary).backgroundColor === 'rgba(0, 0, 0, 0)', `${width}: right rail has opaque background`)
      assert(summary.querySelector('section').getBoundingClientRect().height < 500, `${width}: right card stretched`)
    }
    const naturalCard = leftPanel.querySelector('section').getBoundingClientRect()
    const footerBox = leftPanel.querySelector('footer').getBoundingClientRect()
    assert(Math.abs(footerBox.top - naturalCard.bottom - 16) < 1, `${width}: footer must follow content immediately`)
    if (width >= 1024) {
      const box = leftPanel.getBoundingClientRect()
      assert(Math.abs(box.height - 852) < 1, `${width}: panel does not fill available height`)
      if (right) assert(Math.abs(summary.getBoundingClientRect().height - box.height) < 1, `${width}: unequal panel heights`)
      const footer = leftPanel.querySelector('footer').getBoundingClientRect()
      assert(footer.bottom < box.bottom - 100, `${width}: footer forced to viewport bottom`)
      assert(leftPanel.querySelector('.sidebar-panel-content').getBoundingClientRect().height < box.height - 100, `${width}: content stretched to rail height`)
    } else assert(leftPanel.getBoundingClientRect().height < 852, `${width}: full height forced on mobile/tablet`)
    // Expand a real section after mount, then shrink it again (e.g. async content).
    const extra = doc.createElement('div'); extra.style.height = '1400px'
    leftPanel.querySelector('.sidebar-panel-content').append(extra); await pause(); await pause()
    assert(doc.querySelector('.home-layout').dataset.scrollMode === 'document', `${width}: long panel must use document flow`)
    assert(leftPanel.getBoundingClientRect().height >= 1400, `${width}: long panel clipped`)
    assert(frame.contentWindow.getComputedStyle(doc.querySelector('main')).overflowY === 'visible', `${width}: long panel creates nested feed scroll`)
    frame.contentWindow.scrollTo(0, doc.documentElement.scrollHeight)
    assert(extra.getBoundingClientRect().bottom <= 901, `${width}: long sidebar end cannot be reached`)
    frame.contentWindow.scrollTo(0, 0)
    extra.remove(); await pause(); await pause()
    assert(doc.querySelector('.home-layout').dataset.scrollMode === 'feed', `${width}: fitting panel did not recover: ${leftPanel.querySelector(".sidebar-panel-content").scrollHeight}, ${doc.querySelector(".home-layout").dataset.scrollMode}`)
    checks.push(`${width}:${right ? 'three' : 'two'}:${learner ? 'learner' : 'tutor'}`)
    root.unmount(); frame.remove()
  }
  const host = document.createElement('div'); document.body.append(host)
  const root = createRoot(host); root.render(<MenuConfirmation />); await pause()
  const trigger = host.querySelector('[aria-haspopup="menu"]')
  trigger.click(); await pause()
  const item = host.querySelector('[role="menuitem"]:not(:disabled)')
  assert(document.activeElement === item, 'menu focuses first enabled action')
  item.dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true })); await pause()
  assert(!host.querySelector('[role="menu"]') && document.activeElement === trigger, 'Escape restores trigger focus')
  trigger.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true })); await pause()
  host.querySelector('[role="menuitem"]:not(:disabled)').click(); await pause()
  assert(host.querySelector('dialog').open && confirmed === 0, 'deletion requires confirmation')
  const cancel = [...host.querySelectorAll('dialog button')].find(button => button.textContent === 'Keep post')
  cancel.click(); await pause(); assert(confirmed === 0, 'cancel does not delete')
  trigger.click(); await pause(); host.querySelector('[role="menuitem"]:not(:disabled)').click(); await pause()
  const confirm = [...host.querySelectorAll('dialog button')].find(button => button.textContent === 'Delete post')
  confirm.click(); await pause(); assert(confirmed === 1, 'confirmed action runs exactly once')
  root.unmount(); host.remove()
  await workspaceChecks()
  const navigation = await navigationChecks()
  return { checks, navigation }
}
run().then(({ checks, navigation }) => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: true, checks, navigation }); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.message }); document.body.append(pre) })
