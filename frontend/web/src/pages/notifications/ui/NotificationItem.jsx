// eslint-disable-next-line no-unused-vars
import React from 'react'
import { BellIcon, CheckIcon, CloseIcon, FileIcon, MessageIcon } from '@/shared/ui'
import { NOTIFICATION_TYPES } from '@/entities/notification'
import { relativeTime } from '@/entities/post'

const TYPES = {
  [NOTIFICATION_TYPES.OFFER_RECEIVED]: { Icon: FileIcon, label: 'Offer received', color: 'bg-primary/5 text-primary' },
  [NOTIFICATION_TYPES.OFFER_ACCEPTED]: { Icon: CheckIcon, label: 'Offer accepted', color: 'bg-green-50 text-green-700' },
  [NOTIFICATION_TYPES.OFFER_REJECTED]: { Icon: CloseIcon, label: 'Offer closed', color: 'bg-stone-100 text-stone-600' },
  [NOTIFICATION_TYPES.NEW_MESSAGE]: { Icon: MessageIcon, label: 'Message', color: 'bg-primary/5 text-primary' },
}
const FOCUS = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
export function NotificationItem({ item, onOpen }) {
  const type = TYPES[item.type] ?? { Icon: BellIcon, label: 'Notification', color: 'bg-stone-100 text-stone-600' }
  const at = item.createdAt ? Date.parse(item.createdAt) : NaN
  return <li data-notification-id={item.id} className={`notification-row ${item.isRead ? '' : 'is-unread'}`}>
    <span title={type.label} aria-hidden="true" className={`inline-flex h-9 w-9 shrink-0 items-center justify-center rounded-lg ${type.color}`}><type.Icon className="h-4 w-4" /></span>
    <div className="min-w-0 flex-1">
      <p className={`[overflow-wrap:anywhere] text-sm leading-5 ${item.isRead ? 'text-stone-700' : 'font-semibold text-stone-900'}`}>{item.title}</p>
      {item.body && <p className="mt-0.5 whitespace-pre-wrap text-sm leading-5 text-stone-600 [overflow-wrap:anywhere]">{item.body}</p>}
      <div className="mt-1 flex flex-wrap items-center gap-x-3 gap-y-1 text-xs text-stone-500">
        {Number.isFinite(at) && <time dateTime={new Date(at).toISOString()} title={new Date(at).toLocaleString()}>{relativeTime(at)}</time>}
        <span className="sr-only">{item.isRead ? 'Read' : 'Unread'}</span>
        {item.opportunityId && <button type="button" onClick={() => onOpen(item)} className={`rounded-sm font-semibold text-primary hover:underline ${FOCUS}`}>View request</button>}
        {!item.opportunityId && item.conversationId && <button type="button" onClick={() => onOpen(item)} className={`rounded-sm font-semibold text-primary hover:underline ${FOCUS}`}>Open chat</button>}
        {!item.opportunityId && !item.conversationId && !item.isRead && <button type="button" onClick={() => onOpen(item)} className={`rounded-sm font-semibold text-primary hover:underline ${FOCUS}`}>Mark as read</button>}
      </div>
    </div>
    {!item.isRead && <span aria-hidden="true" className="mt-3 h-2 w-2 shrink-0 rounded-full bg-primary" />}
  </li>
}
