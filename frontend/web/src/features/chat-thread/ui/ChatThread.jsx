import { useEffect, useRef, useState } from 'react'
import {
  CHAT_TEXT_MAX, isChatNotAllowed, isChatUnavailable, mergePending, prepareMessage, useConversationMessages,
  useMarkConversationRead, usePendingMessages, useSendMessage, validateChatText,
} from '@/entities/chat'
import { PillButton, SendIcon } from '@/shared/ui'
import { getChatDraft, setChatDraft } from '../model/chatDrafts'
import { MessageBubble } from './MessageBubble'
import { MessagingState } from './MessagingState'
import { dayOf } from './messageTime'
import './chatThread.css'

const sendError = error => (error?.validation ? error.message
  : isChatNotAllowed(error) ? 'You can message only people you are matched with.'
    : isChatUnavailable(error) ? 'Chat isn’t available right now. Your message was not sent.'
      : 'Your message was not sent.')

// One conversation's history and composer, shared by the Messaging page and the floating chat
// windows (FIX-30). Messages are read live from Firestore and sent through REST only; the
// conversation is marked read only while it is on screen in a visible, focused tab (FIX-26).
export function ChatThread({ conversation, name, personName, kind, me, ready, connection, inputId = 'chat-message' }) {
  const live = useConversationMessages(conversation.id, { enabled: ready })
  useMarkConversationRead(conversation.id, { enabled: ready && live.loaded && !live.error })
  const pending = usePendingMessages(conversation.id)
  const send = useSendMessage(conversation.id)
  const [text, setTextState] = useState(() => getChatDraft(me, conversation.id))
  const [problem, setProblem] = useState('')
  const history = useRef(null)
  const messages = mergePending(live.messages, pending)
  const lastId = messages.at(-1)?.id
  const setText = value => { setTextState(value); setChatDraft(me, conversation.id, value) }

  // Keep the newest message in view when one arrives or is sent.
  useEffect(() => { if (history.current) history.current.scrollTop = history.current.scrollHeight }, [lastId, conversation.id])

  const deliver = message => send.mutate(message, { onError: error => setProblem(sendError(error)) })
  function submit(event) {
    event.preventDefault()
    const invalid = validateChatText(text)
    if (invalid) { setProblem(invalid); return }
    setProblem('')
    deliver(prepareMessage(text))
    setText('')
  }

  let body
  if (connection.status === 'connecting' || (ready && !live.loaded)) body = <p role="status" className="text-sm text-stone-500">Loading messages…</p>
  else if (connection.status === 'unavailable' || connection.status === 'error') {
    body = <MessagingState role="alert" heading="h3" title="Chat isn’t available right now" action={<button type="button" onClick={connection.retry} className="text-sm font-semibold text-primary underline-offset-2 hover:underline">Try again</button>}>Your messages will appear when the connection is back.</MessagingState>
  } else if (live.error) body = <MessagingState role="alert" heading="h3" title="Couldn’t load this conversation">Try again in a moment.</MessagingState>
  else if (!messages.length) body = <MessagingState heading="h3" title="Start your conversation">Say hello to {personName ?? `your ${kind}`}.</MessagingState>
  else {
    body = <ol className="messaging-messages" aria-label={`Messages with ${name}`}>
      {messages.flatMap((message, index) => {
        const outgoing = message.senderId === me
        const thisDay = dayOf(message.sentAt)
        const separator = index === 0 || dayOf(messages[index - 1].sentAt) !== thisDay
        return [
          separator && <li key={`day-${message.id}`} className="messaging-day">{thisDay}</li>,
          <MessageBubble key={message.id} message={message} outgoing={outgoing} onRetry={() => deliver(prepareMessage(message.text, message.id))} />,
        ].filter(Boolean)
      })}
    </ol>
  }

  return <>
    <div ref={history} className="messaging-history" aria-live="polite">{body}</div>
    <form onSubmit={submit} noValidate className="messaging-composer grid gap-2">
      <div>
        <label htmlFor={inputId}>Message {name}</label>
        <textarea id={inputId} rows={1} value={text} maxLength={CHAT_TEXT_MAX} disabled={!ready} placeholder={ready ? 'Write a message…' : 'Chat is not connected'}
          onChange={event => { setText(event.target.value); setProblem('') }}
          onKeyDown={event => { if (event.key === 'Enter' && !event.shiftKey && !event.nativeEvent.isComposing) submit(event) }} />
      </div>
      <PillButton type="submit" variant="solid" disabled={!ready || !text.trim()} aria-label="Send message"><SendIcon className="h-4 w-4" /></PillButton>
      <p aria-live="polite" className="text-xs">
        {problem && <span role="alert" className="text-red-700">{problem}</span>}
        {!problem && text.length > CHAT_TEXT_MAX - 200 && <span className="text-stone-500">{CHAT_TEXT_MAX - text.length} characters left</span>}
      </p>
    </form>
  </>
}
