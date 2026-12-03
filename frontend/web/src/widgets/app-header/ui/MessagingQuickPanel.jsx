// eslint-disable-next-line no-unused-vars
import React, { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { isChatUnavailable, unreadLabel, useChatConnection, useConversationMessages, useConversations, useUnreadMessages } from '@/entities/chat'
import { personDisplayName, usePublicPerson, useSessionUserId } from '@/entities/profile'
import { relativeTime } from '@/entities/post'
import { Avatar, SearchIcon } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { useOpenChat } from '@/features/chat-dock'
import { matchesConversation, QUICK_ACCESS_PREVIEW } from '@/widgets/app-header/model/quickAccess'
import { QuickAccessPanel, quickRowClass, quickStateClass } from './QuickAccessPanel'

// One conversation: the peer and the last message, read with the same Firestore query as the
// Messaging page list (limit 1), only while the popover is open, and its unread count (opening the
// popover marks nothing read).
function QuickConversation({ conversation, kind, me, ready, search, unread, onOpen }) {
  const person = usePublicPerson(conversation.peerUserId, kind)
  const live = useConversationMessages(conversation.id, { enabled: ready, limit: 1 })
  const name = personDisplayName(person, kind === 'tutor' ? 'Tutor' : 'Learner')
  if (search && !matchesConversation(name, search)) return null
  const last = live.messages[0]
  const at = last?.sentAt || conversation.createdAt
  const preview = last ? `${last.senderId === me ? 'You: ' : ''}${last.text}` : !ready || live.error ? 'Messages unavailable' : !live.loaded ? 'Loading messages…' : 'No messages yet'
  return <li>
    <button type="button" onClick={() => onOpen(conversation.id)} className={quickRowClass}>
      <Avatar name={person.name ?? ''} userId={conversation.peerUserId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="md" />
      <span className="min-w-0 flex-1">
        <span className="block truncate text-sm font-semibold text-stone-900">{name}</span>
        <span className={`flex min-w-0 gap-1 text-sm ${unread ? 'font-semibold text-stone-900' : 'text-stone-600'}`}><span className="truncate">{preview}</span>{at && <span className="shrink-0 text-stone-500">· {relativeTime(at)}</span>}</span>
      </span>
      {unread > 0 && <span data-unread-count className="ml-auto shrink-0 self-center rounded-full bg-red-600 px-1.5 text-[11px] font-semibold leading-5 text-white">{unreadLabel(unread)}<span className="sr-only"> unread</span></span>}
    </button>
  </li>
}

// Conversations from the same REST query as the Messaging page; a row opens that conversation in a
// chat window (FIX-30), or on the Messaging page on mobile.
export function MessagingQuickPanel({ id, style, tutor, onClose }) {
  const navigate = useNavigate()
  const me = useSessionUserId()
  const kind = tutor ? 'learner' : 'tutor'
  const connection = useChatConnection()
  const configured = connection.status !== 'not-configured'
  const ready = connection.status === 'ready'
  const conversations = useConversations({ enabled: configured })
  const list = conversations.data ?? []
  const unread = useUnreadMessages().byConversation
  const [search, setSearch] = useState('')
  const query = search.trim()
  const openChat = useOpenChat()
  const go = path => { onClose(); navigate(path) }

  let body
  if (!configured) body = <p className={quickStateClass}>Messaging is not available yet.</p>
  else if (conversations.isPending) body = <p role="status" className={quickStateClass}>Loading conversations…</p>
  else if (conversations.isError) {
    body = <div role="alert" className={quickStateClass}>{isChatUnavailable(conversations.error) ? 'Chat isn’t available right now.' : 'Couldn’t load your conversations.'}{' '}
      <button type="button" onClick={() => conversations.refetch()} className="font-semibold text-primary hover:underline">Try again</button></div>
  } else if (!list.length) body = <p className={quickStateClass}>No conversations yet. Start one with Message on {tutor ? 'My Teaching' : 'My Learning'}.</p>
  else {
    // While searching every conversation is a candidate; otherwise the first few are shown.
    body = <ul aria-label="Recent conversations">
      {(query ? list : list.slice(0, QUICK_ACCESS_PREVIEW)).map(item => <QuickConversation key={item.id} conversation={item} kind={kind} me={me} ready={ready} search={query} unread={unread[item.id] ?? 0} onOpen={conversationId => { onClose(); openChat(conversationId) }} />)}
      {query && <li className="px-2 py-3 text-center text-xs text-stone-500">End of results for “{query}”.</li>}
    </ul>
  }

  const toolbar = <div className="px-4 pb-2">
    <label className="flex h-10 items-center gap-2 rounded-full bg-stone-100 px-3 focus-within:ring-2 focus-within:ring-primary">
      <SearchIcon className="h-4 w-4 text-stone-600" />
      <span className="sr-only">Search conversations</span>
      <input type="search" value={search} onChange={event => setSearch(event.target.value)} disabled={!configured || !list.length} placeholder="Search conversations"
        className="h-10 min-w-0 flex-1 bg-transparent text-sm outline-none placeholder:text-stone-500" />
    </label>
  </div>

  return <QuickAccessPanel id={id} style={style} title="Messaging" expandLabel="Open Messaging page" seeAllLabel="See all messages" onOpenPage={() => go(ROUTES.messaging)} toolbar={toolbar}>{body}</QuickAccessPanel>
}
