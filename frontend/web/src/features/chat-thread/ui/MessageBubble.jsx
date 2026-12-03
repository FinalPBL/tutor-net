// eslint-disable-next-line no-unused-vars
import React from 'react'
import { iso, timeOf } from './messageTime'

export function MessageBubble({ message, outgoing, onRetry }) {
  return <li data-message-id={message.id} className={`messaging-message ${outgoing ? 'is-outgoing' : ''} ${message.failed ? 'is-failed' : message.pending ? 'is-pending' : ''}`}>
    <div className="messaging-bubble">
      <span className="sr-only">{outgoing ? 'Outgoing message' : 'Incoming message'}</span>
      <p className="whitespace-pre-wrap [overflow-wrap:anywhere]">{message.text}</p>
      <p className="messaging-timestamp">
        {message.failed ? <span role="alert">Not sent · <button type="button" onClick={onRetry} className="rounded-sm font-semibold underline">Retry</button></span>
          : message.pending ? <span role="status">Sending…</span> : message.sentAt ? <time dateTime={iso(message.sentAt)}>{timeOf(message.sentAt)}</time> : null}
      </p>
    </div>
  </li>
}
