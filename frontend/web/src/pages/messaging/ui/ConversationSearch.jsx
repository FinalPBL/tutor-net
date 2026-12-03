// eslint-disable-next-line no-unused-vars
import React from 'react'
import { SearchIcon } from '@/shared/ui'

export function ConversationSearch({ value, onChange, disabled, unavailable }) {
  return <div>
    <div className="messaging-search">
      <label className="sr-only" htmlFor="conversation-search">Search conversations</label><SearchIcon className="h-4 w-4" />
      <input id="conversation-search" type="search" disabled={disabled} aria-describedby={unavailable ? 'conversation-search-help' : undefined} value={value} onChange={onChange} placeholder="Search conversations" />
    </div>
    {unavailable && <p id="conversation-search-help" className="px-4 pb-2 text-xs leading-5 text-stone-500">Conversation search is unavailable until Messaging is configured.</p>}
  </div>
}
