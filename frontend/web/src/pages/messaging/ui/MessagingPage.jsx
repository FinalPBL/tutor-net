import { useLocation } from 'react-router-dom'
import { Fragment, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { getCurrentUser, NETWORK_PEOPLE, useInboxActorId } from '@/entities/user'
import { getAcceptedOffer, getApplications, useOffers } from '@/entities/opportunity'
import { useFeedPosts } from '@/features/feed'
import { RequestSidePanel } from './RequestSidePanel'
import { getMessagingView, rememberMessagingView } from '../model/messagingViewState'
import { selectConversations, startConversation } from '@/entities/conversation'
import { useMessaging } from '@/features/messaging/model/useMessaging'
import { Avatar, ArrowLeftIcon, MessageIcon, ComposeIcon, SearchIcon, PillButton, TextField, TextAreaField, SelectField, Dialog, OpportunityStatusLabel } from '@/shared/ui'
import { formatPriceRange } from '@/shared/utils'
import { SUBJECTS, GRADES } from '@/shared/constants'
import { AppHeader } from '@/widgets/app-header'
import logoSrc from '@/shared/assets/logo.png'
import './messaging.css'
import { useWebPushState } from '@/features/notification-push/model/webPushRuntime'
import { useDeviceConversationPresence } from '@/features/notification-push/model/useDeviceConversationPresence'

import { formatMessageDate as day, formatMessageTime as time, formatConversationDate } from '@/shared/utils/messageDate'

const personFor = id => NETWORK_PEOPLE.find(person => person.id === id) ?? {
  id,
  name: 'TutorNET member',
  initials: 'TN',
  role: 'Member',
  location: '',
}

const newMessageId = () => globalThis.crypto?.randomUUID?.() ?? null

function ConversationEmpty({ title, children, onCreate }) {
  return <div className="messaging-empty"><span aria-hidden="true" className="messaging-empty-icon"><MessageIcon className="h-7 w-7" /></span><h2 className="text-lg font-semibold">{title}</h2><p className="mt-2 text-sm text-stone-600">{children}</p>{onCreate && <PillButton variant="solid" className="mt-4 min-h-11" onClick={onCreate}>New message</PillButton>}</div>
}

function RequestContext({ request, relationship, person, acceptedOffer, onOpen }) {
  return <aside className="messaging-context" aria-label="Related tutoring request">
    {request ? <div>
      {request.status && <p className="text-xs font-medium text-stone-600">{relationship?.status === 'MATCHED' ? 'Matched' : <OpportunityStatusLabel status={request.status} />}</p>}
      <p className="mt-1 font-semibold">{request.title || [SUBJECTS.find(item => item.id === request.subjectId)?.name, GRADES.find(item => item.id === request.gradeId)?.name].filter(Boolean).join(' · ')}</p>
      {relationship?.status === 'MATCHED' && <p className="mt-1 text-sm text-stone-600">You and {person.name} are connected for this tutoring opportunity.</p>}
      {relationship?.status === 'MATCHED'
        ? <p className="text-sm font-medium">{acceptedOffer ? <>Accepted offer: {formatPriceRange(acceptedOffer.rate)}</> : 'Accepted offer unavailable'}</p>
        : request.rate && <p className="text-sm text-stone-600">Parent’s budget: {formatPriceRange(request.rate)}</p>}
    </div> : <p className="text-sm text-stone-600">Request unavailable</p>}
    <button type="button" className="messaging-link" aria-haspopup="dialog" onClick={onOpen}>View request</button>
  </aside>
}

function NewMessageDialog({ onClose, onOpen }) {
  const [query, setQuery] = useState('')
  const [recipientId, setRecipientId] = useState('')
  const people = NETWORK_PEOPLE.filter(person => person.name.toLowerCase().includes(query.trim().toLowerCase()))
  function submit(event) {
    event.preventDefault()
    if (people.some(person => person.id === recipientId)) onOpen(recipientId)
  }
  return <Dialog open title="New message" size="sm" onClose={onClose}>
    <form className="messaging-new" onSubmit={submit}>
      <TextField id="recipient-search" label="Search people" type="search" value={query} onChange={event => { setQuery(event.target.value); setRecipientId('') }} placeholder="Search by name" />
      <SelectField id="message-recipient" label="To" placeholder="Choose a person" options={people} value={recipientId} onChange={event => setRecipientId(event.target.value)} />
      {people.length === 0 && <p className="text-sm text-stone-600" role="status">No people found. Try another name.</p>}
      <div className="flex flex-wrap justify-end gap-2">
        <PillButton className="min-h-11" onClick={onClose}>Cancel</PillButton>
        <PillButton type="submit" variant="solid" className="min-h-11" disabled={!recipientId}>Open conversation</PillButton>
      </div>
    </form>
  </Dialog>
}

function ActiveConversation({ conversation, actorId, onBack, draft, setDraft, onSend }) {
  const [requestOpen, setRequestOpen] = useState(false)
  const posts = useFeedPosts()
  const applications = useOffers(getApplications())
  const composerInput = useRef(null)
  const viewport = useRef(null)
  const scrollOnUpdate = useRef(true)
  const person = personFor(conversation.participantId)
  const post = posts.find(item => item.request?.id === conversation.opportunityId)
  useLayoutEffect(() => {
    const input = composerInput.current
    const styles = input.ownerDocument.defaultView.getComputedStyle(input)
    // Measure before paint, including deletion and the reset after sending.
    input.style.height = '0px'
    const border = parseFloat(styles.borderTopWidth) + parseFloat(styles.borderBottomWidth)
    input.style.height = `${Math.min(input.scrollHeight + border, parseFloat(styles.maxHeight))}px`
    if (scrollOnUpdate.current && viewport.current) viewport.current.scrollTop = viewport.current.scrollHeight
  }, [draft, conversation.messages.length])
  async function submit(event) {
    event.preventDefault()
    const messageId = newMessageId()
    if (!messageId) return
    try {
      await onSend({ conversationId: conversation.id, messageId, text: draft })
      scrollOnUpdate.current = true
      setDraft('')
    } catch {
      // The hook exposes the transport error state; keep the draft for retry.
    }
  }
  return <section className="messaging-chat" aria-label={`Conversation with ${person.name}`}>
    <header className="messaging-chat-header">
      <button className="messaging-back messaging-link" type="button" onClick={onBack} aria-label="Back to conversations"><ArrowLeftIcon size="small" /> Back</button>
      <Avatar initials={person.initials} userId={person.id} name={person.name} />
      <div className="min-w-0"><h2 className="text-base font-semibold">{person.name}</h2><p className="text-sm text-stone-600">{[person.role, person.location].filter(Boolean).join(' · ')}</p></div>
    </header>
    {conversation.opportunityId && <RequestContext acceptedOffer={post?.author.id === conversation.participantId ? getAcceptedOffer(conversation.opportunityId, applications) : undefined} relationship={conversation.relationship} person={person} request={post?.request} onOpen={() => setRequestOpen(true)} />}
    <div ref={viewport} className="messaging-history" aria-label="Message history" tabIndex={0} onScroll={() => {
      const node = viewport.current
      scrollOnUpdate.current = node.scrollHeight - node.scrollTop - node.clientHeight < 64
    }}>
      {conversation.messages.length === 0 && <ConversationEmpty title="Start the conversation">Say hello and share what you would like to discuss.</ConversationEmpty>}
      <ol className="messaging-messages" aria-label="Messages" aria-live="polite">
        {conversation.messages.map((message, index) => <Fragment key={message.id}>
          {(index === 0 || day(conversation.messages[index - 1].sentAt) !== day(message.sentAt)) && <li className="messaging-day">{day(message.sentAt)}</li>}
          <li className={`messaging-message ${message.senderId === actorId ? 'is-outgoing' : 'is-incoming'}`}>
            <div className="messaging-bubble"><p className="whitespace-pre-wrap">{message.text}</p><p className="messaging-timestamp"><span className="sr-only">{message.senderId === actorId ? 'You' : person.name}, </span><time dateTime={message.sentAt}>{time(message.sentAt)}</time></p></div>
          </li>
        </Fragment>)}
      </ol>

    </div>
    <form className="messaging-composer" onSubmit={submit}>
      <TextAreaField ref={composerInput} id="message-draft" label="Message" rows={1} aria-describedby="message-keyboard-hint" value={draft} placeholder={`Message ${person.name}…`} onChange={event => setDraft(event.target.value)} onKeyDown={event => {
        if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) submit(event)
      }} />
      <PillButton type="submit" variant="solid" className="min-h-11" disabled={!draft.trim()}>Send</PillButton>
      <p id="message-keyboard-hint" className="text-xs text-stone-600">Enter to send · Shift+Enter for a new line</p>
    </form>
    {requestOpen && <RequestSidePanel conversationId={conversation.id} post={post} onClose={() => setRequestOpen(false)} />}
  </section>
}

export function MessagingPage() {
  const actorId = useInboxActorId()
  const user = getCurrentUser()
  const messaging = useMessaging()
  const { conversations, status, error, uid, markRead, send } = messaging
  const canShowConversations = actorId && ((status === 'ready' && uid === actorId) || import.meta.env?.MODE === 'test')
  const location = useLocation()
  const returningConversation = conversations.find(item => item.id === location.state?.conversationId)
  const [activeId, setActiveId] = useState(() => returningConversation?.id ?? getMessagingView().activeId)
  const [folder, setFolder] = useState(() => returningConversation?.folder ?? getMessagingView().folder)
  const [search, setSearch] = useState(() => getMessagingView().search)
  const [creating, setCreating] = useState(false)
  const [drafts, setDrafts] = useState(() => getMessagingView().drafts)
  const pushState = useWebPushState()
  useEffect(() => { rememberMessagingView({ activeId, folder, search, drafts }) }, [activeId, folder, search, drafts])
  const visible = selectConversations(conversations, NETWORK_PEOPLE, folder, search)
  const active = canShowConversations ? conversations.find(item => item.id === activeId) : null
  useDeviceConversationPresence(pushState.deviceId, active?.id ?? null)
  useEffect(() => { if (canShowConversations && activeId) markRead(activeId) }, [canShowConversations, activeId, markRead])
  function select(id) { setActiveId(id); markRead(id) }
  function create(recipientId) {
    const id = startConversation(recipientId, NETWORK_PEOPLE)
    if (id) { select(id); setCreating(false); setSearch(''); setFolder(conversations.find(item => item.id === id)?.folder ?? 'focused') }
  }
  return <div className="messaging-shell">
    <AppHeader logoSrc={logoSrc} userInitials={user.initials} />
    <main className={`messaging-workspace${active ? ' has-active' : ''}`}>
      <section className="messaging-list" aria-label="Conversations">
        <div className="messaging-list-heading"><h1 className="text-xl font-semibold">Messaging</h1><button type="button" className="messaging-compose" onClick={() => setCreating(true)} disabled aria-label="New message" title="New conversations require the server peer lookup contract" aria-haspopup="dialog"><ComposeIcon className="h-5 w-5" /></button></div>
        {!canShowConversations && <p className="messaging-status" role="status">{error || (status === 'loading' ? 'Loading conversations…' : 'Messaging is unavailable.')}</p>}
        <div className="messaging-search"><label className="sr-only" htmlFor="conversation-search">Search conversations</label><SearchIcon className="h-4 w-4" /><input id="conversation-search" type="search" value={search} onChange={event => setSearch(event.target.value)} placeholder="Search conversations..." /></div>
        <div className="messaging-tabs" role="group" aria-label="Conversation folders">{['focused', 'other'].map(value => <button type="button" key={value} title={`Conversations assigned to ${value === 'focused' ? 'Focused' : 'Other'}.`} aria-pressed={folder === value} onClick={() => setFolder(value)}>{value === 'focused' ? 'Focused' : 'Other'}<span className="sr-only"> conversations</span></button>)}</div>
        <div className="messaging-list-scroll">
          {canShowConversations && (visible.length ? <ul>{visible.map(conversation => {
            const person = personFor(conversation.participantId)
            const last = conversation.messages.at(-1)
            return <li key={conversation.id}><button type="button" className={`messaging-conversation${conversation.unread > 0 ? ' is-unread' : ''}${activeId === conversation.id ? ' is-selected' : ''}`} aria-current={activeId === conversation.id ? 'true' : undefined} onClick={() => select(conversation.id)}>
              <Avatar initials={person.initials} userId={person.id} name={person.name} /><span className="min-w-0"><span className="messaging-person-name">{person.name}</span><span className="block text-xs text-stone-600">{person.role}</span><span className="messaging-preview">{last ? `${last.senderId === actorId ? 'You: ' : ''}${last.text}` : 'No messages yet'}</span></span>
              <span className="messaging-list-meta">{last && <time dateTime={last.sentAt} title={`${day(last.sentAt)} · ${time(last.sentAt)} (Vietnam time)`}>{formatConversationDate(last.sentAt)}</time>}{conversation.unread > 0 && <span className="messaging-unread" aria-label={`${conversation.unread} unread messages`}>{conversation.unread}</span>}</span>
            </button></li>
          })}</ul> : <ConversationEmpty title={search.trim() ? 'No matching conversations' : 'No conversations here'}>{search.trim() ? 'Try another name or check the other folder.' : 'Start a new message to begin a conversation.'}</ConversationEmpty>)}
        </div>
      </section>
      {active ? <ActiveConversation key={active.id} conversation={active} actorId={actorId} draft={drafts[active.id] ?? ''} setDraft={value => setDrafts(current => ({ ...current, [active.id]: value }))} onSend={send} onBack={() => setActiveId(null)} /> : <section className="messaging-idle"><ConversationEmpty title="Your messages">Select a conversation or start a new one.</ConversationEmpty></section>}
    </main>
    {creating && <NewMessageDialog onClose={() => setCreating(false)} onOpen={create} />}
  </div>
}
