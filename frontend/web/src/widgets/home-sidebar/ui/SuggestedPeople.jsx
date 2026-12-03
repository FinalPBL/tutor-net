import { Link } from 'react-router-dom'
import { profilePathFor, usePersonAvatar } from '@/entities/profile'
import { isGraphUnavailable, useSuggestions } from '@/entities/social-graph'
import { useFollow } from '@/features/follow-user'
import { Avatar, HOME_STYLES, PillButton } from '@/shared/ui'

const FOCUS = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const initialsOf = name => (name || 'TutorNET member').split(/\s+/).filter(Boolean).slice(0, 2).map(part => [...part][0]).join('').toUpperCase()

function Person({ person, follow }) {
  const avatar = usePersonAvatar(person)
  const name = person.fullName?.trim() || 'TutorNET member'
  const kind = person.role === 'TUTOR' ? 'tutor' : person.role === 'LEARNER' ? 'learner' : null
  const href = kind ? profilePathFor(person.userId, kind) : null
  const followed = person.followed === true
  const error = follow.errorFor(person.userId)
  const photo = <Avatar initials={initialsOf(name)} name={name} userId={person.userId} size="md" src={avatar.src} onError={avatar.onError} onLoad={avatar.onLoad} />
  return (
    <li data-suggested-user={person.userId} className="flex min-w-0 items-start gap-3">
      {href ? <Link to={href} aria-label={`${name} profile`} className={`shrink-0 rounded-full ${FOCUS}`}>{photo}</Link> : photo}
      <div className="min-w-0 flex-1 text-sm">
        {href ? <Link to={href} className={`break-words rounded-sm font-semibold text-stone-900 hover:underline ${FOCUS}`}>{name}</Link> : <p className="break-words font-semibold text-stone-900">{name}</p>}
        <p className={HOME_STYLES.secondary}>
          {kind === 'tutor' ? 'Tutor' : kind === 'learner' ? 'Learner' : 'Member'}
          {person.mutualFollowing > 0 && <> · {person.mutualFollowing} mutual {person.mutualFollowing === 1 ? 'follow' : 'follows'}</>}
        </p>
        <PillButton className="mt-2" aria-pressed={followed} aria-label={`Follow ${name}`} disabled={follow.isPending(person.userId)} onClick={() => follow.set(person.userId, !followed)}>
          {followed ? 'Following' : '+ Follow'}
        </PillButton>
        {error && <p role="alert" className="mt-1 text-xs text-red-700">{error}</p>}
      </div>
    </li>
  )
}

// People you may know from the Social Graph (two follows away, published profiles only).
// `unavailable` is rendered when the Social Graph cannot be reached; nothing sample is shown.
export function SuggestedPeople({ limit, unavailable, footer = null, empty = 'No suggestions yet. Follow people from the feed to get suggestions.' }) {
  const suggestions = useSuggestions()
  const follow = useFollow()
  if (suggestions.isPending) return <><p role="status" className="mt-3 text-sm text-stone-500">Loading suggestions…</p>{footer}</>
  if (suggestions.isError) {
    return isGraphUnavailable(suggestions.error) ? unavailable
      : <div role="alert" className="mt-3 text-sm text-red-700">Couldn’t load suggestions. <button type="button" onClick={() => suggestions.refetch()} className={`rounded-sm font-semibold underline ${FOCUS}`}>Try again</button></div>
  }
  const people = limit ? suggestions.data.slice(0, limit) : suggestions.data
  if (!people.length) return <><p className="mt-3 text-sm leading-relaxed text-stone-600">{empty}</p>{footer}</>
  return <><ul className={HOME_STYLES.itemList}>{people.map(person => <Person key={person.userId} person={person} follow={follow} />)}</ul>{footer}</>
}
