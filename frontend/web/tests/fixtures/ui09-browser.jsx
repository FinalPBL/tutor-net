/* eslint-disable react-refresh/only-export-components */
// eslint-disable-next-line no-unused-vars
import React, { useState } from 'react'
import { createRoot } from 'react-dom/client'
import { MemoryRouter, Routes, Route } from 'react-router-dom'
import { QueryClient, QueryClientProvider } from '@tanstack/react-query'
import { AuthLayout } from '@/widgets/auth-layout'
import { AdminLayout } from '@/widgets/admin-layout/ui/AdminLayout'
import { LearnerProfileForm } from '@/features/learner-profile-setup'
import { ProfileAccountMenu, ProfilePageShell, ProfileSection, ProfileHero, ProfileRoleBadges } from '@/widgets/profile-page'
import { ConversationSearch } from '@/pages/messaging/ui/ConversationSearch'
import { PostPhoto } from '@/widgets/home-feed/ui/PostPhoto'
import { Avatar, Dialog, FormActions, TextField, PillButton } from '@/shared/ui'
import '@/app/index.css'
import '@/pages/messaging/ui/messaging.css'

// Layout/accessibility checks only. No login, API adapter, service calls or authorization grants.
const pause = () => new Promise(resolve => setTimeout(resolve, 40))
const assert = (value, message) => { if (!value) throw new Error(message) }
const photo = 'data:image/svg+xml,' + encodeURIComponent('<svg xmlns="http://www.w3.org/2000/svg" width="600" height="1200"><rect width="600" height="1200" fill="#e7e5e4" /></svg>')
function ModalExample() {
  const [open, setOpen] = useState(false)
  return <><PillButton data-trigger onClick={() => setOpen(true)}>Edit details</PillButton><Dialog open={open} onClose={() => setOpen(false)} title="Long modal title for accessible editing" lockScroll footer={<PillButton onClick={() => setOpen(false)}>Done</PillButton>}><TextField label="Display name" /><p>{'Long content '.repeat(500)}</p></Dialog></>
}
function Example({ kind }) {
  if (kind === 'admin') return <QueryClientProvider client={new QueryClient({ defaultOptions: { queries: { enabled: false } } })}><MemoryRouter initialEntries={['/admin']}><Routes><Route path="/admin" element={<AdminLayout />}><Route index element={<><h1>Admin overview</h1><TextField label="Search email" /><PillButton>Search</PillButton></>} /></Route></Routes></MemoryRouter></QueryClientProvider>
  if (kind === 'auth') return <AuthLayout step={1} totalSteps={3} headline="Welcome to TutorNET" description="Create your account." footer="TutorNET"><h1 className="text-2xl font-semibold">Register</h1><form><TextField label="Email" type="email" /><FormActions primaryLabel="Continue" onSkip={() => {}} /></form></AuthLayout>
  if (kind === 'completion') return <AuthLayout step={1} totalSteps={1} headline="Your learner profile" description="Complete your details." footer="TutorNET"><LearnerProfileForm initialValues={{ grade: '', location: '', photo: null }} locations={{ options: [], pending: false }} onSuccess={() => {}} /></AuthLayout>
  if (kind === 'search') return <ConversationSearch value="" onChange={() => {}} disabled unavailable />
  if (kind === 'photo') return <PostPhoto src={photo} />
  if (kind === 'modal') return <ModalExample />
  return <ProfileExample kind={kind} />
}
function ProfileExample({ kind }) {
  const [security, setSecurity] = useState('')
  const publicProfile = kind.startsWith('public-')
  return <ProfilePageShell header={<header className="h-16">Navbar</header>}><ProfileHero name={'Long Profile Name '.repeat(12)} avatar={<Avatar name="Name" size="profile" />} badges={<ProfileRoleBadges roles={[kind.replace('public-', '').toUpperCase()]} />} actions={!publicProfile && <><PillButton>View public profile</PillButton><PillButton variant="solid">Edit Profile</PillButton><ProfileAccountMenu onSelect={setSecurity} /></>} /><ProfileSection title="Personal information"><p>{'Profile details '.repeat(20)}</p></ProfileSection><ProfileSection title="Education"><p>Education details</p></ProfileSection><Dialog open={Boolean(security)} onClose={() => setSecurity('')} title={security || 'Account'}>Existing account action</Dialog></ProfilePageShell>
}
async function run() {
  const checks = []
  for (const width of [390, 768, 1024, 1440, 1920]) {
    const frame = document.createElement('iframe'); frame.style.cssText = `width:${width}px;height:900px;border:0;display:block`; document.body.append(frame)
    const doc = frame.contentDocument; doc.open(); doc.write('<!doctype html><html><head></head><body><div id="root"></div></body></html>'); doc.close()
    document.querySelectorAll('style').forEach(style => doc.head.append(style.cloneNode(true)))
    const root = createRoot(doc.getElementById('root'))
    for (const kind of ['learner', 'tutor', 'public-learner', 'public-tutor', 'auth', 'completion', 'admin', 'search', 'photo', 'modal']) {
      root.render(<Example key={kind} kind={kind} />); await pause()
      assert(doc.documentElement.scrollWidth <= width + 1, `${width}/${kind}: horizontal overflow`)
      if (['learner', 'tutor', 'public-learner', 'public-tutor'].includes(kind)) {
        const container = doc.querySelector('.profile-page-container').getBoundingClientRect()
        assert(container.width <= 1000 && Math.abs(container.left - (doc.documentElement.clientWidth - container.width) / 2) < 1, `${width}/${kind}: profile column not centered/bounded`)
        const sections = [...doc.querySelectorAll('main > section')].map(node => node.getBoundingClientRect())
        assert(sections.length === 3 && sections.every(box => Math.abs(box.left - sections[0].left) < 1 && Math.abs(box.width - sections[0].width) < 1), `${width}/${kind}: section alignment`)
        assert(!doc.querySelector('aside'), `${width}/${kind}: separate profile sidebar remains`)
        if (!kind.startsWith('public-')) {
          const trigger = doc.querySelector('[aria-label="Account options"]')
          for (const label of ['Account Settings', 'Change Password']) {
            trigger.click(); await pause()
            const item = [...doc.querySelectorAll('[role="menuitem"]')].find(node => node.textContent === label)
            const box = item.getBoundingClientRect()
            assert(doc.elementFromPoint(box.left + 5, box.top + 5)?.closest('[role="menuitem"]') === item, `${width}/${kind}: account action clipped`)
            item.click(); await pause()
            const dialog = doc.querySelector('dialog[open]')
            assert(dialog?.textContent.includes(label), `${width}/${kind}: account action inaccessible`)
            dialog.dispatchEvent(new Event('cancel', { bubbles: true, cancelable: true })); await pause()
          }
        } else assert(!doc.querySelector('[aria-label="Account options"]'), `${width}: public profile has private actions`)
      }
      if (kind === 'auth'  || kind === 'completion') assert(doc.querySelectorAll('h1').length === 1, `${width}/${kind}: main heading hierarchy`)
      if (kind === 'search') assert(doc.querySelector('input').disabled && doc.getElementById(doc.querySelector('input').getAttribute('aria-describedby')), `${width}: disabled search lacks explanation`)
      if (kind === 'photo') { const box = doc.querySelector('img').getBoundingClientRect(); assert(box.height <= 480 && Math.abs(box.width / box.height - .5) < .01, `${width}: portrait photo sizing`); assert(doc.querySelector('a').target === '_blank', `${width}: full image action`) }
      if (kind === 'modal') {
        const dialog = doc.querySelector('dialog'); assert(dialog.getClientRects().length === 0, `${width}: closed footer modal visible`)
        const trigger = doc.querySelector('[data-trigger]'); trigger.focus(); trigger.click(); await pause()
        const box = dialog.getBoundingClientRect(); assert(dialog.open && box.width <= width && box.height <= 900, `${width}: modal overflow`)
        assert(dialog.contains(doc.activeElement), `${width}: modal initial focus`)
        dialog.dispatchEvent(new Event('cancel', { bubbles: true, cancelable: true })); await pause()
        assert(!dialog.open && doc.activeElement === trigger, `${width}: modal Escape/focus return`)
      }
      if (kind === 'admin') {
        const trigger = doc.querySelector('[aria-label="Admin account"]'); trigger.focus(); trigger.dispatchEvent(new KeyboardEvent('keydown', { key: 'ArrowDown', bubbles: true })); await pause()
        let items = [...doc.querySelectorAll('[role="menuitem"]')]; assert(doc.activeElement === items[0], `${width}: Admin menu initial focus`)
        items[0].dispatchEvent(new KeyboardEvent('keydown', { key: 'End', bubbles: true })); await pause(); assert(doc.activeElement === items.at(-1), `${width}: Admin menu End`)
        items.at(-1).dispatchEvent(new KeyboardEvent('keydown', { key: 'Escape', bubbles: true })); await pause(); assert(doc.activeElement === trigger && !doc.querySelector('[role="menu"]'), `${width}: Admin Escape`)
        trigger.click(); await pause(); items = [...doc.querySelectorAll('[role="menuitem"]')]; items[0].click(); await pause()
        const dialog = doc.querySelector('dialog[open]'); assert(dialog, `${width}: Admin account dialog`)
        dialog.dispatchEvent(new Event('cancel', { bubbles: true, cancelable: true })); await pause(); assert(doc.activeElement === trigger, `${width}: Admin dialog returns focus`)
      }
    }
    checks.push(width); root.unmount(); frame.remove()
  }
  return checks
}
run().then(checks => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: true, checks }); document.body.append(pre) }).catch(error => { const pre = document.createElement('pre'); pre.id = 'browser-results'; pre.textContent = JSON.stringify({ success: false, error: error.message }); document.body.append(pre) })
