// eslint-disable-next-line no-unused-vars
import React from 'react'
import { MessagesSquareIcon } from '@/shared/ui'

// UI-REG-07: one borderless, centred state for the Messaging panes (no conversation selected, no
// conversations, empty chat, unavailable). Each caller gives its own title and text.
export function MessagingState({ title, children, action = null, role, heading: Heading = 'h2' }) {
  return <div className="messaging-state" role={role} data-messaging-state>
    <span aria-hidden="true" className="messaging-state-icon"><MessagesSquareIcon className="h-7 w-7" /></span>
    <Heading className="text-base font-semibold text-stone-900">{title}</Heading>
    {children && <p className="mt-1 text-sm text-stone-600">{children}</p>}
    {action && <div className="mt-4">{action}</div>}
  </div>
}
