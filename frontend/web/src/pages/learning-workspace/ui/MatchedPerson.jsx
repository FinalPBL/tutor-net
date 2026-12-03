// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Avatar } from '@/shared/ui'
import { personDisplayName } from '@/entities/profile'

export function MatchedPerson({ person, userId, label, secondary, size = 'sm' }) {
  return <div className="flex min-w-0 items-start gap-3">
    <Avatar name={person.name ?? ''} userId={userId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size={size} />
    <div className="min-w-0 flex-1 text-sm">
      <p className={`[overflow-wrap:anywhere] font-semibold ${person.name ? 'text-stone-900' : 'text-stone-500'}`} title={person.name ?? undefined}>
        {person.name && <span className="mr-1 font-normal text-stone-500">{label}</span>}{personDisplayName(person, label)}
      </p>
      {secondary && <p className="mt-1 text-xs leading-5 text-stone-500">{secondary}</p>}
      {person.failed && <button type="button" onClick={person.retry} className="mt-1 rounded-sm text-xs font-semibold text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">Try again</button>}
    </div>
  </div>
}
