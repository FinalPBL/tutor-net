import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { Link, useNavigate } from 'react-router-dom'
import { getCurrentUser } from '@/entities/user'
import { isNotificationUnavailable, useMarkAllNotificationsRead, useMarkNotificationRead, useNotificationList } from '@/entities/notification'
import { NotificationItem } from './NotificationItem'
import { Card, FeatureUnavailable, PageHeaderCard, PillButton } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'
import { AppHeader } from '@/widgets/app-header'
import { chatPath } from '@/entities/chat'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logoSrc from '@/shared/assets/logo.png'
import './notifications.css'

// Notifications from the Notification service (PR #93 accepts Identity tokens): newest first,
// mark one or all as read (no "mark as unread" in the API), open the related request. When the
// service is not reachable the page says so and shows nothing invented.
export function NotificationsPage() {
  const user = getCurrentUser()
  const tutor = useAccountMode().mode === 'tutor'
  const navigate = useNavigate()
  const list = useNotificationList()
  const markRead = useMarkNotificationRead()
  const markAll = useMarkAllNotificationsRead()
  const items = (list.data?.pages ?? []).flat()
  const unread = items.filter(item => !item.isRead).length
  const open = item => {
    if (!item.isRead) markRead.mutate(item.id)
    if (item.opportunityId) navigate(ROUTES.opportunityDetail(item.opportunityId))
    else if (item.conversationId) navigate(chatPath(item.conversationId))
  }
  const fallback = <Link to={tutor ? ROUTES.myApplications : ROUTES.myRequests} className={getPillButtonClassName({ variant: 'solid' })}>{tutor ? 'Check My Applications' : 'Check My Requests'}</Link>

  let content
  if (list.isPending) content = <Card padding="compact"><p role="status" className="text-sm text-stone-500">Loading notifications…</p></Card>
  else if (list.isError && isNotificationUnavailable(list.error)) {
    content = <FeatureUnavailable compact showBadge={false} title="Notifications are not available right now" action={<div className="flex flex-wrap gap-2"><PillButton onClick={() => list.refetch()} disabled={list.isFetching}>{list.isFetching ? 'Retrying…' : 'Try again'}</PillButton>{fallback}</div>}>
      Check {tutor ? 'My Applications and My Teaching' : 'My Requests and My Learning'} for offers and matches.
    </FeatureUnavailable>
  } else if (list.isError) {
    content = <Card padding="compact" className="text-sm"><p role="alert" className="text-red-700">Couldn’t load your notifications.</p><PillButton className="mt-3" onClick={() => list.refetch()}>Try again</PillButton></Card>
  } else if (!items.length) {
    content = <Card padding="compact" className="text-center"><p className="text-sm text-stone-600">No notifications yet. Updates about your requests, offers and matches will appear here.</p></Card>
  } else {
    content = <Card padding="flush">
      <div className="flex flex-wrap items-center justify-between gap-2 border-b border-stone-200 px-4 py-3">
        <p className="text-sm text-stone-600">{unread ? `${unread} unread` : 'All read'}</p>
        {unread > 0 && <PillButton onClick={() => markAll.mutate()} disabled={markAll.isPending}>{markAll.isPending ? 'Marking…' : 'Mark all as read'}</PillButton>}
      </div>
      {(markRead.isError || markAll.isError) && <p role="alert" className="px-4 pt-3 text-xs text-red-700">Couldn’t update your notifications. Please try again.</p>}
      <ul aria-label="Notification list">{items.map(item => <NotificationItem key={item.id} item={item} onOpen={open} />)}</ul>
      {list.hasNextPage && <div className="border-t border-stone-100 p-3"><PillButton className="w-full" onClick={() => list.fetchNextPage()} disabled={list.isFetchingNextPage}>{list.isFetchingNextPage ? 'Loading…' : 'Load more'}</PillButton></div>}
    </Card>
  }

  return <div className="notifications-page">
    <HomeLayout
      header={<AppHeader logoSrc={logoSrc} userInitials={user.initials} />}
      left={<ProfileSidebar user={user} />}
      center={<section className="space-y-4" aria-label="Notifications">
        <PageHeaderCard title="Notifications" subtitle="Updates about your requests, offers and matches." />
        {content}
      </section>}
    />
  </div>
}
