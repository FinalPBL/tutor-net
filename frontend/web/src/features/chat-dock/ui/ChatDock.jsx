// eslint-disable-next-line no-unused-vars
import React from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import { chatPath, unreadLabel, useChatConnection, useConversations, useUnreadMessages } from '@/entities/chat'
import { personDisplayName, usePublicPerson, useSessionUserId } from '@/entities/profile'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { ChatThread } from '@/features/chat-thread'
import { isChatConfigured } from '@/shared/config'
import { Avatar, CloseIcon, ExpandIcon, MinusIcon } from '@/shared/ui'
import { closeChatWindow, layoutDock, maxOpenWindows, minimizeChatWindow, openChatWindow, useChatDock, useViewportWidth } from '../model/chatDock'
import { chatDockAllowed } from '../model/chatDockRoutes'
import './chatDock.css'

function usePeer(conversationId) {
  const kind = useAccountMode().mode === 'tutor' ? 'learner' : 'tutor'
  const conversations = useConversations()
  const conversation = conversations.data?.find(item => item.id === conversationId) ?? null
  const person = usePublicPerson(conversation?.peerUserId ?? null, kind)
  return { kind, conversation, conversations, person, name: personDisplayName(person, kind === 'tutor' ? 'Tutor' : 'Learner') }
}

// One floating conversation: fixed header and composer, only the messages scroll.
export function ChatWindow({ userId, conversationId }) {
  const navigate = useNavigate()
  const connection = useChatConnection()
  const ready = connection.status === 'ready'
  const { kind, conversation, conversations, person, name } = usePeer(conversationId)
  const expand = () => { closeChatWindow(userId, conversationId); navigate(chatPath(conversationId)) }
  const action = 'chat-window-action'
  return <section className="chat-window" aria-label={`Chat with ${name}`} data-chat-window={conversationId}>
    <header className="chat-window-header">
      <Avatar name={person.name ?? ''} userId={conversation?.peerUserId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="sm" />
      <h2 className="chat-window-title">{name}</h2>
      <button type="button" className={action} onClick={() => minimizeChatWindow(userId, conversationId)} aria-label={`Minimize chat with ${name}`} title="Minimize"><MinusIcon className="h-5 w-5" /></button>
      <button type="button" className={action} onClick={expand} aria-label={`Open chat with ${name} in Messaging`} title="Open in Messaging"><ExpandIcon className="h-4 w-4" /></button>
      <button type="button" className={action} onClick={() => closeChatWindow(userId, conversationId)} aria-label={`Close chat with ${name}`} title="Close"><CloseIcon className="h-5 w-5" /></button>
    </header>
    {conversation
      ? <ChatThread conversation={conversation} name={name} personName={person.name} kind={kind} me={userId} ready={ready} connection={connection} inputId={`chat-window-message-${conversationId}`} />
      : <div className="messaging-history"><p role={conversations.isError ? 'alert' : 'status'} className="text-sm text-stone-500">{conversations.isError ? 'Couldn’t load this conversation.' : conversations.isSuccess ? 'This conversation isn’t in your list.' : 'Loading conversation…'}</p></div>}
  </section>
}

// A minimized window: the person's avatar on the right edge, with the unread count (FIX-28).
export function ChatBubble({ userId, conversationId, unread }) {
  const { conversation, person, name } = usePeer(conversationId)
  return <li className="chat-dock-bubble" data-chat-bubble={conversationId}>
    <button type="button" className="chat-dock-bubble-open" onClick={() => openChatWindow(userId, conversationId)} aria-label={`Open chat with ${name}${unread ? `, ${unread} unread` : ''}`} title={name}>
      <Avatar name={person.name ?? ''} userId={conversation?.peerUserId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="md" />
      {unread > 0 && <span data-unread-count className="chat-dock-badge" aria-hidden="true">{unreadLabel(unread)}</span>}
    </button>
    <button type="button" className="chat-dock-bubble-close" onClick={() => closeChatWindow(userId, conversationId)} aria-label={`Close chat with ${name}`} title="Close"><CloseIcon className="h-3 w-3" /></button>
  </li>
}

// Mounted once for the whole app (not by a page), so windows, listeners and drafts survive page
// changes. Hidden on mobile, on the Messaging page and in the admin console.
export function ChatDock() {
  const userId = useSessionUserId()
  const { pathname } = useLocation()
  const width = useViewportWidth()
  const dock = useChatDock()
  const unread = useUnreadMessages().byConversation
  const maxOpen = maxOpenWindows(width)
  const windows = dock.userId === userId ? dock.windows : []
  if (!userId || !isChatConfigured() || !maxOpen || !windows.length || !chatDockAllowed(pathname)) return null
  const { open, bubbles } = layoutDock(windows, maxOpen)
  return <div className="chat-dock" data-chat-dock>
    {open.length > 0 && <div className="chat-dock-windows">{open.map(item => <ChatWindow key={item.id} userId={userId} conversationId={item.id} />)}</div>}
    {bubbles.length > 0 && <ul className="chat-dock-bubbles" aria-label="Minimized chats">{bubbles.map(item => <ChatBubble key={item.id} userId={userId} conversationId={item.id} unread={unread[item.id] ?? 0} />)}</ul>}
  </div>
}
