import { ConversationSearch } from './ConversationSearch'
import { ConversationItem } from './ConversationItem'
import { OfferContext } from './OfferContext'
import { useState } from 'react'
import { ChatThread, MessagingState } from '@/features/chat-thread'
import { Link, useSearchParams } from 'react-router-dom'
import { getCurrentUser } from '@/entities/user'
import { usePublicPerson, personDisplayName, ProfileLink, useSessionUserId } from '@/entities/profile'
import { isChatUnavailable, useChatConnection, useConversationMessages, useConversations, useConversationsLive, useUnreadMessages } from '@/entities/chat'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { ArrowLeftIcon, Avatar } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'
import { AppHeader } from '@/widgets/app-header'
import logoSrc from '@/shared/assets/logo.png'
import './messaging.css'

function ConversationRow({ conversation, kind, me, selected, search, ready, unread, onSelect }) {
  const person = usePublicPerson(conversation.peerUserId, kind)
  const live = useConversationMessages(conversation.id, { enabled: ready, limit: 1 })
  const last = live.messages[0]
  const name = personDisplayName(person, kind === 'tutor' ? 'Tutor' : 'Learner')
  if (search && !name.toLowerCase().includes(search.toLowerCase())) return null
  const at = last?.sentAt || conversation.createdAt
  const preview = last ? `${last.senderId === me ? 'You: ' : ''}${last.text}` : !ready || live.error ? 'Messages unavailable' : !live.loaded ? 'Loading messages…' : 'No messages yet'
  return <ConversationItem conversation={conversation} person={person} name={name} preview={preview} at={at} selected={selected} unread={unread} onSelect={onSelect} />
}

function ChatPane({ conversation, kind, me, ready, connection, onBack }) {
  const person = usePublicPerson(conversation.peerUserId, kind)
  const name = personDisplayName(person, kind === 'tutor' ? 'Tutor' : 'Learner')
  return (
    <section className="messaging-chat" aria-label={`Conversation with ${name}`}>
      <header className="messaging-chat-header">
        <button type="button" onClick={onBack} title="Back to conversations" className="messaging-back rounded-lg text-sm font-semibold text-primary"><ArrowLeftIcon className="h-4 w-4" />Back</button>
        <Avatar name={person.name ?? ''} userId={conversation.peerUserId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="sm" />
        <h2 className="min-w-0 flex-1 text-base font-semibold">{name}</h2>
        <ProfileLink userId={conversation.peerUserId} kind={kind} variant="text" />
      </header>
      <OfferContext me={me} peerUserId={conversation.peerUserId} />
      <ChatThread conversation={conversation} name={name} personName={person.name} kind={kind} me={me} ready={ready} connection={connection} />
    </section>
  )
}

// Messaging (feat/messaging-service): conversations from the REST API, messages read live from
// Firestore after signing in with the chat token, every message sent through the REST API. Unread
// counts come from the Firestore read state (FIX-26); the other person's read receipts are not shown.
export function MessagingPage() {
  const user = getCurrentUser()
  const me = useSessionUserId()
  const tutor = useAccountMode().mode === 'tutor'
  const kind = tutor ? 'learner' : 'tutor'
  const matches = tutor ? ROUTES.myTeaching : ROUTES.myLearning
  const [params, setParams] = useSearchParams()
  const activeId = params.get('c')
  const [search, setSearch] = useState('')
  const connection = useChatConnection()
  const configured = connection.status !== 'not-configured'
  const ready = connection.status === 'ready'
  const conversations = useConversations({ enabled: configured })
  const unread = useUnreadMessages().byConversation
  const list = conversations.data ?? []
  useConversationsLive(list.map(item => item.id), { enabled: ready && conversations.isSuccess })
  const active = list.find(item => item.id === activeId) ?? null
  const select = id => setParams(current => { const next = new URLSearchParams(current); if (id) next.set('c', id); else next.delete('c'); return next })
  const goMatches = <Link to={matches} className={getPillButtonClassName({ variant: 'solid' })}>{tutor ? 'Go to My Teaching' : 'Go to My Learning'}</Link>

  let listBody = null
  if (configured && conversations.isPending) listBody = <p role="status" className="px-4 py-3 text-sm text-stone-500">Loading conversations…</p>
  else if (configured && conversations.isError) {
    listBody = <div role="alert" className="px-4 py-3 text-sm text-stone-700">{isChatUnavailable(conversations.error) ? 'Chat isn’t available right now.' : 'Couldn’t load your conversations.'} <button type="button" onClick={() => conversations.refetch()} className="font-semibold text-primary underline-offset-2 hover:underline">Try again</button></div>
  } else if (configured && !list.length) {
    listBody = <MessagingState title="No conversations yet">Start one with Message on {tutor ? 'My Teaching' : 'My Learning'}.</MessagingState>
  } else if (configured) listBody = <ul aria-label="Conversation list">{list.map(item => <ConversationRow key={item.id} conversation={item} kind={kind} me={me} selected={item.id === activeId} search={search.trim()} ready={ready} unread={unread[item.id] ?? 0} onSelect={select} />)}{search.trim() && <li className="messaging-search-empty text-sm text-stone-500">No conversations match your search.</li>}</ul>

  const unavailable = <MessagingState title="Messaging is not available yet" action={goMatches}>Chat isn’t set up on this TutorNET site yet. Start a conversation from your matches when it becomes available.</MessagingState>
  const missing = activeId && conversations.isSuccess
  return <div className="messaging-shell">
    <AppHeader logoSrc={logoSrc} userInitials={user.initials} />
    <main className={`messaging-workspace ${configured && active ? 'has-active' : ''}`}>
      <section className="messaging-list" aria-label="Conversations">
        <div className="messaging-list-heading"><h1 className="text-xl font-semibold">Messaging</h1></div>
        <ConversationSearch value={search} onChange={event => setSearch(event.target.value)} disabled={!configured || !list.length} unavailable={!configured} />
        <div className="messaging-list-scroll">{!configured && <div className="messaging-mobile-state">{unavailable}</div>}{listBody}</div>
      </section>
      {!configured ? <section className="messaging-idle" aria-label="Conversation">
        {unavailable}
      </section>
        : active ? <ChatPane key={active.id} conversation={active} kind={kind} me={me} ready={ready} connection={connection} onBack={() => select(null)} />
          : <section className="messaging-idle" aria-label="Conversation">
            {missing ? <MessagingState title="Conversation not found">This conversation isn’t in your list.</MessagingState>
              : list.length || !conversations.isSuccess ? <MessagingState title="Your messages">Select a conversation to start chatting.</MessagingState>
                : <MessagingState title="Your messages" action={goMatches}>No conversations yet. Start one with Message on {tutor ? 'My Teaching' : 'My Learning'}.</MessagingState>}
          </section>}
    </main>
  </div>
}
