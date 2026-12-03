// eslint-disable-next-line no-unused-vars
import React, { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { isNotificationUnavailable, NOTIFICATION_TYPES, useMarkAllNotificationsRead, useMarkNotificationRead, useNotificationList } from '@/entities/notification'
import { chatPath } from '@/entities/chat'
import { relativeTime } from '@/entities/post'
import { BellIcon, CheckIcon, CloseIcon, FileIcon, MessageIcon } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { filterNotifications, NOTIFICATION_TABS, QUICK_ACCESS_PREVIEW } from '@/widgets/app-header/model/quickAccess'
import { QuickAccessPanel, quickRowClass, quickStateClass } from './QuickAccessPanel'

const TYPE_ICON = {
  [NOTIFICATION_TYPES.OFFER_RECEIVED]: FileIcon,
  [NOTIFICATION_TYPES.OFFER_ACCEPTED]: CheckIcon,
  [NOTIFICATION_TYPES.OFFER_REJECTED]: CloseIcon,
  [NOTIFICATION_TYPES.NEW_MESSAGE]: MessageIcon,
}

// Same list query as the Notifications page (one cache, one 10 s poll): opening a row marks it read
// and follows its link (request or chat), as the full page does.
export function NotificationQuickPanel({ id, style, onClose }) {
  const navigate = useNavigate()
  const list = useNotificationList()
  const markRead = useMarkNotificationRead()
  const markAll = useMarkAllNotificationsRead()
  const [tab, setTab] = useState('all')
  const items = (list.data?.pages ?? []).flat()
  const unread = items.some(item => !item.isRead)
  const shown = filterNotifications(items, tab).slice(0, QUICK_ACCESS_PREVIEW)
  const go = path => { onClose(); navigate(path) }
  const open = item => {
    if (!item.isRead) markRead.mutate(item.id)
    if (item.opportunityId) go(ROUTES.opportunityDetail(item.opportunityId))
    else if (item.conversationId) go(chatPath(item.conversationId))
  }

  let body
  if (list.isPending) body = <p role="status" className={quickStateClass}>Loading notifications…</p>
  else if (list.isError) {
    body = <div role="alert" className={quickStateClass}>{isNotificationUnavailable(list.error) ? 'Notifications are not available right now.' : 'Couldn’t load your notifications.'}{' '}
      <button type="button" onClick={() => list.refetch()} className="font-semibold text-primary hover:underline">Try again</button></div>
  } else if (!shown.length) body = <p className={quickStateClass}>{tab === 'unread' ? 'No unread notifications.' : 'No notifications yet.'}</p>
  else {
    body = <ul aria-label="Recent notifications">{shown.map(item => {
      const Icon = TYPE_ICON[item.type] ?? BellIcon
      const at = item.createdAt ? Date.parse(item.createdAt) : NaN
      const linked = Boolean(item.opportunityId || item.conversationId)
      const content = <>
        <span aria-hidden="true" className="mt-0.5 inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-primary/5 text-primary"><Icon className="h-4 w-4" /></span>
        <span className="min-w-0 flex-1">
          <span className={`block text-sm leading-5 [overflow-wrap:anywhere] ${item.isRead ? 'text-stone-700' : 'font-semibold text-stone-900'}`}>{item.title}</span>
          {item.body && <span className="line-clamp-2 block text-sm leading-5 text-stone-600 [overflow-wrap:anywhere]">{item.body}</span>}
          {Number.isFinite(at) && <time dateTime={new Date(at).toISOString()} className={`mt-0.5 block text-xs ${item.isRead ? 'text-stone-500' : 'font-semibold text-primary'}`}>{relativeTime(at)}</time>}
          <span className="sr-only">{item.isRead ? 'Read' : 'Unread'}</span>
        </span>
        {!item.isRead && <span aria-hidden="true" className="mt-3 h-2.5 w-2.5 shrink-0 rounded-full bg-primary" />}
      </>
      return <li key={item.id} data-notification-id={item.id} className="flex items-start gap-1">
        {linked ? <button type="button" onClick={() => open(item)} className={quickRowClass}>{content}</button> : <div className={quickRowClass}>{content}</div>}
        {!item.isRead && !linked && <button type="button" onClick={() => markRead.mutate(item.id)} className="mt-2 shrink-0 rounded px-2 py-1 text-xs font-semibold text-primary hover:bg-primary/5">Mark as read</button>}
      </li>
    })}</ul>
  }

  const toolbar = <div className="flex items-center justify-between gap-2 px-4 pb-2">
    <div role="tablist" aria-label="Show" className="flex gap-1">
      {NOTIFICATION_TABS.map(option => <button key={option.id} type="button" role="tab" aria-selected={tab === option.id} onClick={() => setTab(option.id)}
        className={`min-h-9 rounded-full px-3 text-sm font-semibold ${tab === option.id ? 'bg-primary/10 text-primary' : 'text-stone-600 hover:bg-stone-100'}`}>{option.label}</button>)}
    </div>
    {unread && <button type="button" onClick={() => markAll.mutate()} disabled={markAll.isPending} className="rounded px-2 py-1 text-xs font-semibold text-primary hover:bg-primary/5 disabled:opacity-60">{markAll.isPending ? 'Marking…' : 'Mark all as read'}</button>}
  </div>

  return <QuickAccessPanel id={id} style={style} title="Notifications" expandLabel="Open Notifications page" seeAllLabel="See all notifications" onOpenPage={() => go(ROUTES.notifications)} toolbar={<>
    {toolbar}
    {(markRead.isError || markAll.isError) && <p role="alert" className="px-4 pb-2 text-xs text-red-700">Couldn’t update your notifications. Please try again.</p>}
  </>}>{body}</QuickAccessPanel>
}
