import '@/shared/ui/accountPresentation.css'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { useEffect, useRef, useState } from 'react'
import { useNavigate, useLocation } from 'react-router-dom'
import { logout } from '@/entities/session'
import { resetMockOnboarding } from '@/entities/onboarding'
import { initialsOf, useAvatarImage, useMyProfile } from '@/entities/profile'
import { Avatar, GraduationCapIcon, CheckIcon, ChevronDownIcon, SearchIcon } from '@/shared/ui'
import { NAV_IDS, LEARNER_PRIMARY_NAV, TUTOR_PRIMARY_NAV, SECONDARY_NAV } from '@/widgets/app-header/model/navItems'
import { ROUTES } from '@/shared/config'
import { HOME_LAYOUT_TOKENS } from '@/widgets/home-layout/layoutTokens'

const NAV_BUTTON_BASE =
  'relative flex h-11 min-w-11 flex-col items-center justify-center gap-0 rounded-lg px-2 py-1.5 text-xs motion-safe:transition-colors motion-safe:duration-200 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
// Narrower items below xl so five tutor items and the account icons fit without crowding.
const PRIMARY_NAV_BUTTON = 'w-11 md:w-[5.75rem] lg:w-28 xl:w-32'
const HEADER_REGION = 'shrink-0'

function CountBadge({ count }) {
  if (!count) return null
  return (
    <span className="absolute -right-2 -top-1.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-semibold text-white">
      {count}
    </span>
  )
}

function NavButton({ item, isActive, badgeCount, onClick, primary = false }) {
  const { Icon, label } = item
  const tone = isActive
    ? 'bg-primary/10 text-primary'
    : 'text-stone-500 hover:bg-stone-50 hover:text-stone-900'

  return (
    <button type="button" onClick={onClick} aria-label={label} aria-current={isActive ? 'page' : undefined} className={`${NAV_BUTTON_BASE} ${primary ? PRIMARY_NAV_BUTTON : 'sm:min-w-16'} ${tone}`}>
      <span className="relative">
        <Icon size="navigation" />
        <CountBadge count={badgeCount} />
        {badgeCount > 0 && <span className="sr-only">{badgeCount} {item.id === NAV_IDS.MESSAGING ? 'unread messages' : 'unread notifications'}</span>}
      </span>
      <span className={`${primary ? 'hidden md:block' : 'hidden sm:block'} max-w-full shrink-0 truncate whitespace-nowrap`}>{label}</span>
    </button>
  )
}

export function AppHeader({ logoSrc, activeId, userInitials }) {
  // Same Profile cache as My Profile and the sidebar: a new photo or name shows here at once.
  const { profile } = useMyProfile()
  const avatar = useAvatarImage(profile)
  const headerInitials = initialsOf(profile?.fullName) || userInitials
  const account = useAccountMode()
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const [accountMenuOpen, setAccountMenuOpen] = useState(false)
  const accountMenuRef = useRef(null)
  const primaryNav = account.mode === 'tutor' ? TUTOR_PRIMARY_NAV : LEARNER_PRIMARY_NAV
  const routeActiveId = {
    [ROUTES.home]:           NAV_IDS.HOME,
    [ROUTES.network]:        NAV_IDS.NETWORK,
    [ROUTES.findRequests]:   NAV_IDS.REQUESTS,
    [ROUTES.myApplications]: NAV_IDS.MY_APPLICATIONS,
    [ROUTES.myRequests]:     NAV_IDS.MY_REQUESTS,
    [ROUTES.myLearning]:     NAV_IDS.MY_LEARNING,
    [ROUTES.myTeaching]:     NAV_IDS.MY_TEACHING,
    [ROUTES.messaging]:      NAV_IDS.MESSAGING,
    [ROUTES.notifications]:  NAV_IDS.NOTIFICATIONS,
    [ROUTES.me]:             NAV_IDS.ME,
  }[pathname] ?? activeId
  // No unread counts: Notification and Messaging are blocked (BE-027) and their local stores are
  // sample data, so the navbar shows the icons without numbers until a real unread-count API works.
  const resolvedBadgeCounts = {}

  useEffect(() => {
    if (!accountMenuOpen) return undefined
    const closeOnOutsideClick = event => {
      if (!accountMenuRef.current?.contains(event.target)) setAccountMenuOpen(false)
    }
    const closeOnEscape = event => {
      if (event.key === 'Escape') setAccountMenuOpen(false)
    }
    document.addEventListener('mousedown', closeOnOutsideClick)
    document.addEventListener('keydown', closeOnEscape)
    return () => {
      document.removeEventListener('mousedown', closeOnOutsideClick)
      document.removeEventListener('keydown', closeOnEscape)
    }
  }, [accountMenuOpen])

  return (
    <header className="sticky top-0 z-30 border-b border-stone-200 bg-white">
      <div className={`mx-auto flex h-[var(--home-header-height,4rem)] w-full ${HOME_LAYOUT_TOKENS.maxWidth} ${HOME_LAYOUT_TOKENS.outerPadding} items-center justify-between gap-1 sm:gap-4`}>
        <div className={`flex items-center gap-3 ${HEADER_REGION}`}>
          <img src={logoSrc} alt="TutorNET" className="h-9 w-9" />
          <label className="hidden items-center h-10 gap-2 rounded-full border border-stone-200 bg-stone-50 px-3 focus-within:border-primary xl:flex">
            <SearchIcon className="h-4 w-4 text-stone-700" />
            <input
              type="search"
              placeholder="Search TutorNET"
              title="Search people, requests, posts"
              className="h-10 w-44 bg-transparent text-sm outline-none placeholder:text-stone-400"
            />
          </label>
        </div>

        <nav className={`flex items-center gap-0 sm:gap-1 ${HEADER_REGION}`} aria-label="Primary">
          {primaryNav.map((item) => (
            <NavButton key={item.id} item={item} primary isActive={item.id === routeActiveId} onClick={() => navigate({
              [NAV_IDS.HOME]:            ROUTES.home,
              [NAV_IDS.NETWORK]:         ROUTES.network,
              [NAV_IDS.REQUESTS]:        ROUTES.findRequests,
              [NAV_IDS.MY_APPLICATIONS]: ROUTES.myApplications,
              [NAV_IDS.MY_REQUESTS]:     ROUTES.myRequests,
              [NAV_IDS.MY_LEARNING]:     ROUTES.myLearning,
              [NAV_IDS.MY_TEACHING]:     ROUTES.myTeaching,
            }[item.id])} />
          ))}
        </nav>

        <nav className={`flex items-center gap-0 sm:gap-1 ${HEADER_REGION}`} aria-label="Account">
          {SECONDARY_NAV.map((item) => (
            <NavButton
              key={item.id}
              item={item}
              isActive={item.id === routeActiveId}
              badgeCount={resolvedBadgeCounts[item.id]}
              onClick={() => navigate({
                [NAV_IDS.MESSAGING]: ROUTES.messaging,
                [NAV_IDS.NOTIFICATIONS]: ROUTES.notifications,
              }[item.id])}
            />
          ))}
          <div className="relative" ref={accountMenuRef}>
            <button
              type="button"
              aria-label="Me"
              aria-current={routeActiveId === NAV_IDS.ME ? 'page' : undefined}
              aria-expanded={accountMenuOpen}
              aria-haspopup="menu"
              onClick={() => setAccountMenuOpen(open => !open)}
              className={`${NAV_BUTTON_BASE} text-stone-500 hover:bg-stone-50 hover:text-stone-900`}
            >
              <Avatar initials={headerInitials} name={profile?.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="sm" />
              <span className="hidden items-center gap-1 sm:flex">Me <ChevronDownIcon size="small" /></span>
            </button>
            {accountMenuOpen && (
              <div role="menu" aria-label="Account menu" className="account-dropdown absolute right-0 top-full z-40 mt-2 w-60 max-w-[calc(100vw-2rem)] rounded-2xl border border-stone-200 bg-white p-2 shadow-lg">
                {account.localApplication && <p className="px-3 py-2 text-xs text-stone-500">Demo Mode — local application only</p>}
                <button
                  type="button"
                  role="menuitem"
                  onClick={() => { setAccountMenuOpen(false); navigate(ROUTES.me) }}
                  className="min-h-11 w-full rounded-lg px-3 py-2 text-left text-sm font-medium text-stone-700 hover:bg-stone-50 focus-visible:outline-2 focus-visible:outline-primary"
                >
                  My Profile
                </button>
                {account.applicationLabel && <button type="button" role="menuitem"
                  onClick={() => { setAccountMenuOpen(false); navigate(ROUTES.becomeTutor) }}
                  className="flex min-h-11 w-full items-center gap-2 rounded-lg bg-primary/5 px-3 py-2 text-left text-sm font-semibold text-primary hover:bg-primary/10 focus-visible:outline-2 focus-visible:outline-primary">
                  <GraduationCapIcon size="small" className="h-4 w-4 shrink-0" />
                  <span className="min-w-0">
                    <span className="block leading-5">{account.application === 'NONE' ? account.applicationLabel : 'Tutor Registration'}</span>
                    <span className="mt-0.5 block text-xs font-normal leading-4 text-stone-500">{{
                      NONE: 'Start registration', DRAFT: 'Continue registration',
                      SUBMITTED: 'Awaiting review', UNDER_REVIEW: 'Awaiting review',
                      REJECTED: 'Review feedback', APPROVED: 'View registration details',
                    }[account.application]}</span>
                  </span>
                </button>}
                {account.canSwitch && <div role="group" aria-label="Switch mode" className="mt-2 border-t border-stone-100 pt-2">
                  <p className="px-3 py-2 text-[11px] font-semibold uppercase tracking-wider text-stone-500">Switch Mode</p>
                  {['learner', 'tutor'].map(mode => <button key={mode} type="button" role="menuitemradio" aria-checked={account.mode === mode}
                    onClick={() => { account.setMode(mode); setAccountMenuOpen(false); navigate(ROUTES.home) }}
                    className={`flex min-h-11 w-full items-center justify-between gap-4 rounded-lg px-3 py-2 text-left text-sm font-medium focus-visible:outline-2 focus-visible:outline-primary ${account.mode === mode ? 'bg-primary/10 text-primary' : 'text-stone-700 hover:bg-stone-50'}`}>
                    {mode === 'learner' ? 'Learner Mode' : 'Tutor Mode'}
                    {account.mode === mode && <CheckIcon size="small" className="h-4 w-4 shrink-0 text-primary" />}
                  </button>)}
                </div>}
                <button type="button" role="menuitem"                 onClick={() => { logout(); resetMockOnboarding(); setAccountMenuOpen(false); navigate(ROUTES.login, { replace: true }) }}
                  className="mt-1 min-h-11 w-full rounded-lg border-t border-stone-200 px-3 py-2 text-left text-sm font-medium text-stone-700 hover:bg-stone-50 focus-visible:outline-2 focus-visible:outline-primary">Log out</button>
              </div>
            )}
          </div>
        </nav>
      </div>
    </header>
  )
}
