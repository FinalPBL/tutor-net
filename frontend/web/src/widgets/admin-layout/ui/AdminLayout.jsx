import { NavLink, Outlet, useNavigate } from 'react-router-dom'
import { logout } from '@/entities/session'
import { ROUTES } from '@/shared/config'
import { PillButton } from '@/shared/ui'
import logo from '@/shared/assets/logo.png'
import { ADMIN_NAV } from '@/widgets/admin-layout/model/adminNav'


const linkClass = ({ isActive }) => `block rounded-lg px-3 py-2 text-sm focus-visible:outline-2 focus-visible:outline-primary ${isActive ? 'bg-primary/10 font-semibold text-primary' : 'text-stone-600 hover:bg-stone-50 hover:text-stone-900'}`

// Admin shell: its own header, sidebar and content area. Learner and tutor layouts are untouched.
export function AdminLayout() {
  const navigate = useNavigate()
  async function signOut() {
    await logout()
    navigate(ROUTES.login, { replace: true })
  }
  return <div className="min-h-screen bg-stone-100">
    <header className="sticky top-0 z-30 border-b border-stone-200 bg-white">
      <div className="mx-auto flex h-14 max-w-7xl items-center justify-between gap-3 px-4">
        <div className="flex items-center gap-2.5"><img src={logo} alt="TutorNET" className="size-8 rounded-lg" /><span className="font-semibold text-stone-900">TutorNET</span><span className="rounded-full bg-primary/10 px-2.5 py-0.5 text-xs font-semibold text-primary">Admin</span></div>
        <div className="flex items-center gap-2"><PillButton onClick={() => navigate(ROUTES.home)}>Back to TutorNET</PillButton><PillButton onClick={signOut}>Sign out</PillButton></div>
      </div>
    </header>
    <div className="mx-auto grid max-w-7xl gap-4 px-4 py-6 md:grid-cols-[220px_minmax(0,1fr)]">
      <nav aria-label="Admin" className="h-fit rounded-xl border border-stone-200 bg-white p-3 md:sticky md:top-20">
        {ADMIN_NAV.map(group => <div key={group.section} className="mb-3 last:mb-0">
          <p className="px-3 pb-1 text-xs font-semibold uppercase tracking-wide text-stone-400">{group.section}</p>
          <ul>{group.items.map(item => <li key={item.to}><NavLink to={item.to} className={linkClass}>{item.label}</NavLink></li>)}</ul>
        </div>)}
      </nav>
      <main className="min-w-0 space-y-4"><Outlet /></main>
    </div>
  </div>
}
