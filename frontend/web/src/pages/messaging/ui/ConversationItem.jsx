// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Avatar } from '@/shared/ui'
import { unreadLabel } from '@/entities/chat'
import { iso, listTime } from './messageTime'

// Unread messages (FIX-26): a red count and a bold preview until the conversation is read.
export function ConversationItem({ conversation, person, name, preview, at, selected, unread = 0, onSelect }) {
  return <li>
    <button type="button" onClick={() => onSelect(conversation.id)} aria-current={selected ? 'true' : undefined} className={`messaging-conversation ${selected ? 'is-selected' : ''} ${unread ? 'is-unread' : ''}`}>
      <Avatar name={person.name ?? ''} userId={conversation.peerUserId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="md" />
      <span className="min-w-0 text-left"><span className="messaging-person-name">{name}</span><span className="messaging-preview">{preview}</span></span>
      <span className="messaging-list-meta">{at && <time dateTime={iso(at)} title={new Date(at).toLocaleString()}>{listTime(at)}</time>}{unread > 0 && <span data-unread-count className="messaging-unread">{unreadLabel(unread)}<span className="sr-only"> unread</span></span>}</span>
    </button>
  </li>
}
