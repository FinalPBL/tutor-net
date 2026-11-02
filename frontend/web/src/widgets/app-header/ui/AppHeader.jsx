// eslint-disable-next-line no-unused-vars
import React from 'react'
import { useNavigate, useLocation } from 'react-router-dom'
import { useConversations, getUnreadMessageCount } from '@/entities/conversation'
import { useNotifications, getUnreadNotificationCount } from '@/entities/notification'
import { getCurrentUser } from '@/entities/user'
import { Avatar, SearchIcon } from '@/shared/ui'
import { NAV_IDS, PRIMARY_NAV, SECONDARY_NAV } from '@/widgets/app-header/model/navItems'
import { ROUTES } from '@/shared/config'
import { HOME_LAYOUT_TOKENS } from '@/widgets/home-layout/layoutTokens'

const NAV_BUTTON_BASE =
  'relative flex min-h-11 min-w-11 sm:min-w-16 flex-col items-center gap-0 rounded-lg px-2 sm:px-3 py-1.5 text-xs motion-safe:transition-colors motion-safe:duration-200 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

function CountBadge({ count }) {
  if (!count) return null
  return (
    <span className="absolute -right-2 -top-1.5 flex h-4 min-w-4 items-center justify-center rounded-full bg-red-600 px-1 text-[10px] font-semibold text-white">
      {count}
    </span>
  )
}

function NavButton({ item, isActive, badgeCount, onClick }) {
  const { Icon, label } = item
  const tone = isActive
    ? 'bg-primary/10 text-primary'
    : 'text-stone-500 hover:bg-stone-50 hover:text-stone-900'

  return (
    <button type="button" onClick={onClick} aria-label={label} aria-current={isActive ? 'page' : undefined} className={`${NAV_BUTTON_BASE} ${tone}`}>
      <span className="relative">
        <Icon size="navigation" />
        <CountBadge count={badgeCount} />
        {badgeCount > 0 && <span className="sr-only">{badgeCount} {item.id === NAV_IDS.MESSAGING ? 'unread messages' : 'unread notifications'}</span>}
      </span>
      <span className="hidden sm:block">{label}</span>
    </button>
  )
}

export function AppHeader({ logoSrc, activeId, badgeCounts, userInitials }) {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const routeActiveId = {
    [ROUTES.home]: NAV_IDS.HOME,
    [ROUTES.network]: NAV_IDS.NETWORK,
    [ROUTES.findRequests]: NAV_IDS.REQUESTS,
    [ROUTES.messaging]: NAV_IDS.MESSAGING,
    [ROUTES.notifications]: NAV_IDS.NOTIFICATIONS,
    [ROUTES.me]: NAV_IDS.ME,
  }[pathname] ?? activeId
  const currentUser = getCurrentUser()
  const conversations = useConversations()
  const notifications = useNotifications()
  const resolvedBadgeCounts = {
    ...badgeCounts,
    [NAV_IDS.NOTIFICATIONS]: getUnreadNotificationCount(notifications, currentUser.id),
    [NAV_IDS.MESSAGING]: getUnreadMessageCount(conversations),
  }

  return (
    <header className="sticky top-0 z-30 border-b border-stone-200 bg-white">
      <div className={`mx-auto flex h-[var(--home-header-height,4rem)] w-full ${HOME_LAYOUT_TOKENS.maxWidth} ${HOME_LAYOUT_TOKENS.outerPadding} items-center justify-between gap-1 sm:gap-4`}>
        <div className="flex items-center gap-3">
          <img src={logoSrc} alt="TutorNET" className="h-9 w-9" />
          <label className="hidden items-center h-10 gap-2 rounded-full border border-stone-200 bg-stone-50 px-3 focus-within:border-primary md:flex">
            <SearchIcon className="h-4 w-4 text-stone-700" />
            <input
              type="search"
              placeholder="Search TutorNET"
              title="Search people, requests, posts"
              className="h-10 w-44 bg-transparent text-sm outline-none placeholder:text-stone-400"
            />
          </label>
        </div>

        <nav className="flex items-center gap-0 sm:gap-1" aria-label="Primary">
          {PRIMARY_NAV.map((item) => (
            <NavButton key={item.id} item={item} isActive={item.id === routeActiveId} onClick={() => navigate({
              [NAV_IDS.HOME]: ROUTES.home,
              [NAV_IDS.NETWORK]: ROUTES.network,
              [NAV_IDS.REQUESTS]: ROUTES.findRequests,
            }[item.id])} />
          ))}
        </nav>

        <nav className="flex items-center gap-0 sm:gap-1" aria-label="Account">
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
          <button
            type="button"
            aria-label="My profile"
            aria-current={routeActiveId === NAV_IDS.ME ? 'page' : undefined}
            onClick={() => navigate(ROUTES.me)}
            className={`${NAV_BUTTON_BASE} text-stone-500 hover:bg-stone-50 hover:text-stone-900`}
          >
            <Avatar initials={userInitials} size="sm" />
            <span className="hidden sm:block">Me ▾</span>
          </button>
        </nav>
      </div>
    </header>
  )
}
