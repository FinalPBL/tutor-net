import { useEffect, useId, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { getCurrentUser, NETWORK_PEOPLE, useInboxActorId } from '@/entities/user'
import { useNotifications, useNotificationPageState, useNotificationUnreadCount, selectNotifications, setNotificationRead, markAllNotificationsRead, loadRemoteNotifications, loadMoreNotifications } from '@/entities/notification'
import { getApplications, getRecommendedOpportunities, useOffers } from '@/entities/opportunity'
import { useConversations, openOpportunityConversation } from '@/entities/conversation'
import { useFeedPosts } from '@/features/feed'
import { Avatar, BellIcon, Card, CheckIcon, MessageIcon, PillButton } from '@/shared/ui'
import { handleTabKeyDown } from '@/shared/utils/tabKeyboard'
import { formatMessageDate, formatMessageTime, formatConversationDate } from '@/shared/utils/messageDate'
import { ROUTES } from '@/shared/config'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import { RecommendedOpportunities } from '@/widgets/home-sidebar/ui/RecommendedOpportunities'
import { YourApplications } from '@/widgets/home-sidebar/ui/YourApplications'
import { getMessagingView, rememberMessagingView } from '@/pages/messaging/model/messagingViewState'
import { groupNotifications, presentNotification } from '../model/notificationPresentation'
import { allowsFixtureNotificationReadMutations } from '../model/notificationReadPolicy'
import logoSrc from '@/shared/assets/logo.png'
import './notifications.css'
import { WebPushControl } from '@/features/notification-push/ui/WebPushControl'

export function NotificationsPage() {
  const actorId = useInboxActorId()
  return <NotificationInbox key={actorId} actorId={actorId} />
}

function NotificationInbox({ actorId }) {
  const user = getCurrentUser()
  const notifications = useNotifications()
  const pageState = useNotificationPageState()
  const unreadState = useNotificationUnreadCount(actorId)
  const [loadError, setLoadError] = useState('')
  useEffect(() => {
    if (!actorId) return undefined
    let active = true
    loadRemoteNotifications({ actorId })
      .then(() => { if (active) setLoadError('') })
      .catch(() => { if (active) setLoadError('Notifications are temporarily unavailable.') })
    return () => { active = false }
  }, [actorId, pageState.revision])
  const applications = useOffers(getApplications())
  const posts = useFeedPosts()
  const conversations = useConversations()
  const [tab, setTab] = useState('all')
  const tabsId = useId()
  const navigate = useNavigate()
  const unread = unreadState.status === 'ready' ? unreadState.count : null
  const fixtureReadMutationsEnabled = allowsFixtureNotificationReadMutations(import.meta.env?.MODE)
  const context = { user, people: NETWORK_PEOPLE, posts, applications, conversations }
  const visible = actorId ? selectNotifications(notifications, actorId, tab === 'unread') : []
  function changeTab(value) {
    if (value === tab) return
    setTab(value)
    setLoadError('')
  }
  function openConversation(item, view) {
    const id = view.conversation?.id ?? openOpportunityConversation(view.post, NETWORK_PEOPLE)
    if (!id) return
    const conversation = conversations.find(conversation => conversation.id === id)
    rememberMessagingView({ ...getMessagingView(), activeId: id, folder: conversation?.folder ?? 'focused', search: '' })
    if (fixtureReadMutationsEnabled) setNotificationRead(item.id, actorId)
    navigate(ROUTES.messaging)
  }
  function open(item, view) {
    if (view.conversation) openConversation(item, view)
    else if (view.post) {
      if (fixtureReadMutationsEnabled) setNotificationRead(item.id, actorId)
      navigate(ROUTES.opportunityDetail(view.post.request.id), { state: { origin: 'notifications' } })
    } else if (fixtureReadMutationsEnabled) setNotificationRead(item.id, actorId)
  }

  return <div className="notifications-page">
    <HomeLayout
      header={<AppHeader logoSrc={logoSrc} userInitials={user.initials} />}
      left={<ProfileSidebar user={user} applications={applications} />}
      right={<div className="space-y-4">
        <RecommendedOpportunities opportunities={getRecommendedOpportunities(posts, applications)} applications={applications} showPricingContext onApply={request => navigate(ROUTES.opportunityDetail(request.id), { state: { origin: 'notifications' } })} />
        <YourApplications applications={applications} />
      </div>}
      center={<Card padding="flush" className="overflow-hidden">
        <WebPushControl />
        <header className="notifications-heading">
          <h1 className="text-xl font-semibold text-stone-900">Notifications</h1>
          {fixtureReadMutationsEnabled && <button type="button" className="notifications-mark-all" disabled={unread == null || unread === 0} onClick={() => markAllNotificationsRead(actorId)}>Mark all as read</button>}
        </header>
        {loadError && <p role="alert" className="px-5 py-3 text-sm text-red-700">{loadError}</p>}
        {unreadState.status === 'error' && <p role="alert" className="px-5 py-3 text-sm text-red-700">Unread notification count is temporarily unavailable.</p>}
        <div className="notifications-tabs" role="tablist" aria-label="Notification filters" onKeyDown={handleTabKeyDown}>
          {['all', 'unread'].map(value => <button type="button" key={value} role="tab" id={`${tabsId}-${value}`} aria-controls={`${tabsId}-panel`} aria-selected={tab === value} tabIndex={tab === value ? 0 : -1} onClick={() => changeTab(value)}>{value === 'all' ? 'All' : unread == null ? 'Unread' : `Unread (${unread})`}</button>)}
        </div>
        <div id={`${tabsId}-panel`} role="tabpanel" aria-labelledby={`${tabsId}-${tab}`} tabIndex={0} className="notifications-panel">
          {!actorId ? <p role="status" className="p-5">Your notification session is unavailable.</p>
            : !pageState.hasLoadedPage && import.meta.env?.MODE !== 'test' ? (
              !loadError && <p role="status" className="p-5">Loading notifications…</p>
            ) : !visible.length ? <div className="px-5 py-12 text-center"><span className="inline-flex rounded-full bg-primary/10 p-4 text-primary"><BellIcon /></span><h2 className="mt-4 font-semibold">You’re all caught up</h2><p role="status" className="mt-2 text-sm text-stone-500">{tab === 'unread' ? 'No unread notifications.' : 'No notifications yet.'}</p></div> :
            groupNotifications(visible).map(([label, items]) => <section key={label} aria-label={label}>
              <h2 className="notifications-group-heading">{label}</h2>
              <ul>{items.map(item => {
                const view = presentNotification(item, context)
                return <li key={item.id} data-notification-id={item.id} className={`notification-row ${!item.isRead ? 'is-unread' : ''}`}>
                  <div className="notification-avatar">
                    {!item.isRead && <span className="notification-unread-dot" aria-hidden="true" />}
                    {view ? <Avatar initials={view.actor.initials} name={view.actor.name} userId={view.actor.id} /> : <span className="text-stone-500"><BellIcon /></span>}
                    {view && <span className={`notification-type-icon ${view.post ? 'is-accepted' : ''}`} aria-hidden="true">{view.post ? <CheckIcon size="small" /> : <MessageIcon size="small" />}</span>}
                  </div>
                  <div className="min-w-0 flex-1">
                    {view ? <button type="button" className="notification-content" onClick={() => open(item, view)}>{view.remote
                      ? view.text
                      : view.post
                        ? <>Your application for <strong>{view.post.request.title}</strong> was accepted by <strong>{view.actor.name}</strong>.</>
                      : <><strong>{view.actor.name}</strong> sent you a message.</>}</button> : <p className="text-sm text-stone-600">This notification’s content is no longer available.</p>}
                    <div className="mt-1 flex flex-wrap items-center gap-2 text-xs text-stone-500">
                      <time dateTime={item.createdAt} title={`${formatMessageDate(item.createdAt)} · ${formatMessageTime(item.createdAt)} (Vietnam time)`}>{formatConversationDate(item.createdAt)}</time>
                      {!item.isRead && <span className="font-semibold text-primary">Unread</span>}
                    </div>
                    <div className="notification-actions">
                      {view?.action && <PillButton variant={view.post ? 'solid' : 'outline'} className="min-h-11" onClick={() => open(item, view)}>{view.action}</PillButton>}
                      {view?.canMessage && <PillButton className="min-h-11" onClick={() => openConversation(item, view)}>Message parent</PillButton>}
                      {fixtureReadMutationsEnabled && (!item.remote || !item.isRead) && <button type="button" className="notification-read-action" onClick={() => setNotificationRead(item.id, actorId, !item.isRead)}>{item.isRead ? 'Mark as unread' : 'Mark as read'}</button>}
                    </div>
                  </div>
                </li>
              })}</ul>
            </section>)}
          {actorId && pageState.hasMore && pageState.hasLoadedPage && <div className="px-5 py-4 text-center"><button type="button" className="notifications-read-action" disabled={pageState.isLoading || pageState.isLoadingMore} onClick={() => loadMoreNotifications({ actorId }).then(() => setLoadError('')).catch(() => setLoadError('Notifications are temporarily unavailable.'))}>{pageState.isLoadingMore ? 'Loading…' : 'Load more'}</button></div>}
          {actorId && loadError && !pageState.hasLoadedPage && !pageState.isLoading && <div className="px-5 py-4 text-center"><button type="button" className="notifications-read-action" onClick={() => loadRemoteNotifications({ actorId }).then(() => setLoadError('')).catch(() => setLoadError('Notifications are temporarily unavailable.'))}>Retry</button></div>}
        </div>
      </Card>}
    />
  </div>
}
