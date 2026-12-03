import '@/shared/ui/accountPresentation.css'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { useEffect, useRef, useState } from 'react'
import { useNavigate, useLocation } from 'react-router-dom'
import { logout } from '@/entities/session'
import { initialsOf, useAvatarImage, useMyProfile } from '@/entities/profile'
import { useUnreadNotificationCount } from '@/entities/notification'
import { unreadLabel, useUnreadMessages } from '@/entities/chat'
import { Avatar, GraduationCapIcon, CheckIcon, ChevronDownIcon, SearchIcon } from '@/shared/ui'
import { NAV_IDS, LEARNER_PRIMARY_NAV, TUTOR_PRIMARY_NAV, SECONDARY_NAV } from '@/widgets/app-header/model/navItems'
import { ROUTES } from '@/shared/config'
import { HOME_LAYOUT_TOKENS } from '@/widgets/home-layout/layoutTokens'
import { toggleQuickAccess, usesQuickAccess } from '@/widgets/app-header/model/quickAccess'
import { rightRailAnchor } from '@/shared/ui/molecules/rightRailAnchor'
import { MessagingQuickPanel } from './MessagingQuickPanel'
import { NotificationQuickPanel } from './NotificationQuickPanel'

const NAV_BUTTON_BASE =
  'relative flex h-11 min-w-11 flex-col items-center justify-center gap-0 rounded-lg px-2 py-1.5 text-xs motion-safe:transition-colors motion-safe:duration-200 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
// Narrower items below xl so five tutor items and the account icons fit without crowding.
const PRIMARY_NAV_BUTTON = 'w-11 md:w-[5.75rem] lg:w-28 xl:w-32'
const HEADER_REGION = 'shrink-0'

// Both popovers share one anchor: the right sidebar of the Shared Layout (the rendered rail when the
// page has one, else its standard position), below the navbar, never over the center column.
function quickAccessStyle(header) {
  const rail = document.querySelector('.home-layout [data-layout-slot="right"]')?.getBoundingClientRect() ?? null
  return rightRailAnchor({ viewportWidth: document.documentElement.clientWidth, viewportHeight: window.innerHeight, navbarBottom: header?.getBoundingClientRect().bottom ?? 64, rail })
}

function CountBadge({ count }) {
  if (!count) return null
  return (
    <span className="absolute -right-2 -top-1.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-semibold text-white">
      {unreadLabel(count)}
    </span>
  )
}

function NavButton({ item, isActive, badgeCount, onClick, primary = false, popup, expanded, buttonRef }) {
  const { Icon, label } = item
  const tone = isActive
    ? 'bg-primary/10 text-primary'
    : 'text-stone-500 hover:bg-stone-50 hover:text-stone-900'

  return (
    <button ref={buttonRef} type="button" onClick={onClick} aria-label={label} aria-current={isActive ? 'page' : undefined} aria-haspopup={popup ? 'dialog' : undefined} aria-expanded={popup ? expanded : undefined} aria-controls={popup && expanded ? popup : undefined} className={`${NAV_BUTTON_BASE} ${primary ? PRIMARY_NAV_BUTTON : 'sm:min-w-16'} ${expanded ? 'bg-primary/10 text-primary' : tone}`}>
      <span className="relative">
        <Icon size="navigation" />
        <CountBadge count={badgeCount} />
        {badgeCount > 0 && <span className="sr-only">{badgeCount} {item.id === NAV_IDS.MESSAGING ? 'unread messages' : 'unread notifications'}</span>}
      </span>
      <span className={`${primary ? 'hidden md:block' : 'hidden sm:block'} max-w-full shrink-0 truncate whitespace-nowrap`}>{label}</span>
      {isActive && <span aria-hidden="true" className="absolute inset-x-2 bottom-0 h-0.5 rounded bg-primary" />}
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
  // UI-11 Quick Access: Messaging or Notifications popover (desktop); one header popup at a time.
  const [quick, setQuick] = useState(null)
  const quickRef = useRef(null)
  const quickButtons = useRef({})
  const headerRef = useRef(null)
  const [quickStyle, setQuickStyle] = useState()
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
  // Unread notifications from the Notification service (GET /notifications/unread-count, PR #93
  // accepts Identity tokens). Messaging: unread chat messages from Firestore read state (FIX-26,
  // FR-MS-06), a separate count: NEW_MESSAGE notifications are not used for it.
  const unreadNotifications = useUnreadNotificationCount()
  const unreadMessages = useUnreadMessages().total
  const resolvedBadgeCounts = { [NAV_IDS.NOTIFICATIONS]: unreadNotifications, [NAV_IDS.MESSAGING]: unreadMessages }

  useEffect(() => {
    if (!quick) return undefined
    const closeOnOutsideClick = event => {
      if (!quickRef.current?.contains(event.target)) setQuick(null)
    }
    const closeOnEscape = event => {
      if (event.key !== 'Escape') return
      quickButtons.current[quick]?.focus()
      setQuick(null)
    }
    // The anchor follows the layout when the window is resized.
    const place = () => setQuickStyle(quickAccessStyle(headerRef.current))
    document.addEventListener('mousedown', closeOnOutsideClick)
    document.addEventListener('keydown', closeOnEscape)
    window.addEventListener('resize', place)
    return () => {
      document.removeEventListener('mousedown', closeOnOutsideClick)
      document.removeEventListener('keydown', closeOnEscape)
      window.removeEventListener('resize', place)
    }
  }, [quick])
  const openQuick = id => {
    const page = { [NAV_IDS.MESSAGING]: ROUTES.messaging, [NAV_IDS.NOTIFICATIONS]: ROUTES.notifications }[id]
    if (!usesQuickAccess()) { navigate(page); return }
    setAccountMenuOpen(false)
    setQuickStyle(quickAccessStyle(headerRef.current))
    setQuick(current => toggleQuickAccess(current, id))
  }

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
    <header ref={headerRef} className="sticky top-0 z-30 border-b border-stone-200 bg-white">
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
          {SECONDARY_NAV.map((item) => {
            const open = quick === item.id
            const panelId = `quick-access-${item.id}`
            return <div key={item.id} className="relative" ref={open ? quickRef : undefined}>
              <NavButton
                item={item}
                isActive={item.id === routeActiveId}
                badgeCount={resolvedBadgeCounts[item.id]}
                popup={panelId}
                expanded={open}
                buttonRef={node => { quickButtons.current[item.id] = node }}
                onClick={() => openQuick(item.id)}
              />
              {open && item.id === NAV_IDS.MESSAGING && <MessagingQuickPanel id={panelId} style={quickStyle} tutor={account.mode === 'tutor'} onClose={() => setQuick(null)} />}
              {open && item.id === NAV_IDS.NOTIFICATIONS && <NotificationQuickPanel id={panelId} style={quickStyle} onClose={() => setQuick(null)} />}
            </div>
          })}
          <div className="relative" ref={accountMenuRef}>
            <button
              type="button"
              aria-label="Me"
              aria-current={routeActiveId === NAV_IDS.ME ? 'page' : undefined}
              aria-expanded={accountMenuOpen}
              aria-haspopup="menu"
              onClick={() => { setQuick(null); setAccountMenuOpen(open => !open) }}
              className={`${NAV_BUTTON_BASE} sm:min-w-16 ${accountMenuOpen ? 'bg-stone-100 text-stone-900' : routeActiveId === NAV_IDS.ME ? 'text-stone-900 hover:bg-stone-50' : 'text-stone-500 hover:bg-stone-50 hover:text-stone-900'}`}
            >
              {/* UI-REG-08: no active underline or Burgundy fill on Me pages (aria-current stays); the
                  avatar is the 24px navigation icon size so avatar + "Me ⌄" fit the same 44px box as
                  Messaging and Notifications. Light fill only on hover or while the menu is open. */}
              <Avatar initials={headerInitials} name={profile?.fullName ?? ''} src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} size="sm" className="h-6! w-6! text-[10px]!" />
              <span className="hidden max-w-full items-center justify-center gap-0.5 whitespace-nowrap sm:flex">Me <ChevronDownIcon size="small" className="h-3.5 w-3.5 shrink-0" /></span>
            </button>
            {accountMenuOpen && (
              <div role="menu" aria-label="Account menu" className="account-dropdown absolute right-0 top-full z-40 mt-2 w-60 max-w-[calc(100vw-2rem)] rounded-2xl border border-stone-200 bg-white p-2 shadow-lg">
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
                    <span className="block leading-5">{account.applicationLabel}</span>
                    <span className="mt-0.5 block text-xs font-normal leading-4 text-stone-500">Not available yet</span>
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
                <button type="button" role="menuitem"                 onClick={() => { logout(); setAccountMenuOpen(false); navigate(ROUTES.login, { replace: true }) }}
                  className="mt-1 min-h-11 w-full rounded-lg border-t border-stone-200 px-3 py-2 text-left text-sm font-medium text-stone-700 hover:bg-stone-50 focus-visible:outline-2 focus-visible:outline-primary">Log out</button>
              </div>
            )}
          </div>
        </nav>
      </div>
    </header>
  )
}
