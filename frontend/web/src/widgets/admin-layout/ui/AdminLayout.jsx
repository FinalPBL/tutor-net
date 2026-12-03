import { useEffect, useId, useRef, useState } from 'react'
import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { logout } from '@/entities/session'
import { useCurrentAccount } from '@/entities/profile'
import { ChangePasswordForm } from '@/features/account-security'
import { ROUTES } from '@/shared/config'
import { Avatar, ChevronDownIcon, Dialog, PillButton } from '@/shared/ui'
import logo from '@/shared/assets/logo.png'
import { ADMIN_NAV } from '@/widgets/admin-layout/model/adminNav'


const linkClass = ({ isActive }) => `block rounded-lg px-3 py-2 text-sm focus-visible:outline-2 focus-visible:outline-primary ${isActive ? 'bg-primary/10 font-semibold text-primary' : 'text-stone-600 hover:bg-stone-50 hover:text-stone-900'}`

// Admin shell: its own header, sidebar and content area. Learner and tutor layouts are untouched,
// and an admin session never reaches them (UserWorkspace sends it here).
export function AdminLayout() {
  return <AdminShell />
}

function AccountMenu() {
  const navigate = useNavigate()
  const account = useCurrentAccount()
  const [open, setOpen] = useState(false)
  const [dialog, setDialog] = useState('')
  const menu = useRef(null)
  const trigger = useRef(null)
  const menuId = useId()
  useEffect(() => {
    if (!open) return
    menu.current.querySelector('[role="menuitem"]')?.focus()
    const close = event => { if (!menu.current?.contains(event.target)) setOpen(false) }
    const escape = event => { if (event.key === 'Escape') { setOpen(false); trigger.current?.focus() } }
    const owner = menu.current.ownerDocument
    owner.addEventListener('pointerdown', close)
    owner.addEventListener('keydown', escape)
    return () => { owner.removeEventListener('pointerdown', close); owner.removeEventListener('keydown', escape) }
  }, [open])
  async function signOut() {
    setOpen(false)
    await logout()
    navigate(ROUTES.login, { replace: true })
  }
  const email = account.data?.email ?? ''
  const item = 'min-h-11 w-full rounded-lg px-3 py-2 text-left text-sm font-medium text-stone-700 hover:bg-stone-50 focus-visible:outline-2 focus-visible:outline-primary'
  return <div className="relative" ref={menu} onKeyDown={event => {
    if (event.key === 'Tab' && open) { setOpen(false); trigger.current?.focus(); return }
    if (!['ArrowDown', 'ArrowUp', 'Home', 'End'].includes(event.key)) return
    event.preventDefault()
    if (!open) { setOpen(true); return }
    const items = [...menu.current.querySelectorAll('[role="menuitem"]')]
    const index = items.indexOf(event.target)
    items[event.key === 'Home' ? 0 : event.key === 'End' ? items.length - 1 : (index + (event.key === 'ArrowUp' ? -1 : 1) + items.length) % items.length]?.focus()
  }}>
    <button ref={trigger} type="button" aria-haspopup="menu" aria-controls={open ? menuId : undefined} aria-expanded={open} aria-label="Admin account" onClick={() => setOpen(value => !value)} className="flex items-center gap-2 min-h-10 rounded-lg px-2 py-1 text-sm text-stone-700 hover:bg-stone-50 focus-visible:outline-2 focus-visible:outline-primary">
      <Avatar name={email} size="sm" /><span className="hidden max-w-48 truncate sm:inline">{email || 'Account'}</span><ChevronDownIcon size="small" />
    </button>
    {open && <div id={menuId} role="menu" aria-label="Admin account menu" className="absolute right-0 top-full z-40 mt-2 w-60 rounded-2xl border border-stone-200 bg-white p-2 shadow-lg">
      <button type="button" role="menuitem" className={item} onClick={() => { trigger.current?.focus(); setOpen(false); setDialog('account') }}>Account information</button>
      <button type="button" role="menuitem" className={item} onClick={() => { trigger.current?.focus(); setOpen(false); setDialog('password') }}>Change password</button>
      <button type="button" role="menuitem" className={item} onClick={signOut}>Sign out</button>
    </div>}
    <Dialog open={dialog === 'account'} title="Account information" onClose={() => setDialog('')} size="sm">
      {account.isPending ? <p role="status" className="text-sm text-stone-500">Loading…</p> : account.isError ? <p role="alert" className="text-sm text-red-700">Account details are unavailable right now.</p> : <dl className="space-y-3 text-sm">
        <div><dt className="text-xs text-stone-500">Email</dt><dd className="mt-1 break-all">{account.data?.email}</dd></div>
        <div><dt className="text-xs text-stone-500">Roles</dt><dd className="mt-1">{(account.data?.roles ?? []).join(', ')}</dd></div>
        <div><dt className="text-xs text-stone-500">User ID</dt><dd className="mt-1 break-all font-mono text-xs">{account.data?.userId}</dd></div>
      </dl>}
      <div className="mt-5 flex justify-end"><PillButton onClick={() => setDialog('')}>Close</PillButton></div>
    </Dialog>
    <Dialog open={dialog === 'password'} title="Change password" onClose={() => setDialog('')} size="sm">
      <ChangePasswordForm onCancel={() => setDialog('')} />
    </Dialog>
  </div>
}

function AdminShell() {
  return <div className="min-h-screen bg-stone-100">
    <header className="sticky top-0 z-30 border-b border-stone-200 bg-white">
      <div className="mx-auto flex h-14 max-w-7xl items-center justify-between gap-3 px-4">
        <div className="flex items-center gap-2.5"><img src={logo} alt="TutorNET" className="size-8 rounded-lg" /><span className="font-semibold text-stone-900">TutorNET</span><span className="rounded-full bg-primary/10 px-2.5 py-0.5 text-xs font-semibold text-primary">Admin</span></div>
        <AccountMenu />
      </div>
    </header>
    <div className="mx-auto grid max-w-7xl gap-4 px-4 py-6 md:grid-cols-[220px_minmax(0,1fr)]">
      <nav aria-label="Admin" className="h-fit rounded-xl border border-stone-200 bg-white p-3 md:sticky md:top-20 md:max-h-[calc(100dvh-6rem)] md:overflow-y-auto md:overscroll-contain [scrollbar-width:thin]">
        {ADMIN_NAV.map(group => <div key={group.section} className="mb-3 last:mb-0">
          <p className="px-3 pb-1 text-xs font-semibold uppercase tracking-wide text-stone-400">{group.section}</p>
          <ul>{group.items.map(item => <li key={item.to}><NavLink to={item.to} className={linkClass}>{item.label}</NavLink></li>)}</ul>
        </div>)}
      </nav>
      <main className="min-w-0 space-y-4"><Outlet /></main>
    </div>
  </div>
}
