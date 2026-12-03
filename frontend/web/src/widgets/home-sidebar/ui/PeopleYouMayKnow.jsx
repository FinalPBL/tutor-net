import { Link } from 'react-router-dom'
import { useNetwork, selectRecommendations } from '@/entities/user'
import { useAvatarImage } from '@/entities/profile'
import { useSocialFollow, useSocialSuggestions, socialApiEnabled } from '@/features/feed/model/useSocialHomeFeed'
import { profilePath } from '@/shared/config/routes'
import { FollowButton } from '@/features/follow-user'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Avatar, Card, HOME_STYLES } from '@/shared/ui'

function SocialSuggestion({ person }) {
  const follow = useSocialFollow(person.userId)
  const name = person.fullName || 'TutorNET member'
  const avatar = useAvatarImage(person)
  return <li className="flex items-center gap-3" data-suggested-user={person.userId}>
    <Link to={profilePath(person.userId)} aria-label={name + ' profile'}><Avatar name={name} size="sm" {...avatar} /></Link>
    <div className="min-w-0 flex-1 text-sm">
      <Link to={profilePath(person.userId)} className="font-semibold hover:underline">{name}</Link>
      <p className={HOME_STYLES.secondary}>{person.role === 'TUTOR' ? 'Tutor' : 'Learner'}</p>
    </div>
    <button type="button" disabled={follow.isPending || follow.isSuccess} onClick={() => follow.mutate(false)} className="text-sm font-semibold text-primary">
      {follow.isSuccess ? 'Following' : 'Follow'}
    </button>
    {follow.isError && <p role="alert" className="text-sm text-red-700">Could not follow.</p>}
  </li>
}

export function PeopleYouMayKnow({ people = [], title = 'People you may know', showAllLink = true }) {
  const suggestions = useSocialSuggestions()
  const network = useNetwork()
  const recommendations = selectRecommendations(people, network)

  return (
    <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}><Card padding="compact">
      <h2 className={`${HOME_STYLES.cardTitle} truncate`} title={title}>{title}</h2>
      {socialApiEnabled && suggestions.isLoading && <p role="status" className="mt-2 text-sm">Loading suggestions…</p>}
      {socialApiEnabled && suggestions.isError && <p role="alert" className="mt-2 text-sm">Could not load suggestions.</p>}
      {socialApiEnabled && suggestions.isSuccess && suggestions.data.length === 0 &&
        <p className="mt-2 text-sm text-stone-600">No suggestions yet.</p>}
      <ul className={HOME_STYLES.itemList}>
        {socialApiEnabled && suggestions.isSuccess && suggestions.data.map(person => <SocialSuggestion key={person.userId} person={person} />)}
        {!socialApiEnabled && recommendations.map((person) => {
          return (
            <li key={person.id} className="flex items-center gap-3">
              <Avatar initials={person.initials} />
              <div className="min-w-0 flex-1 text-sm leading-relaxed">
                <p className={`${HOME_STYLES.itemTitle} truncate`} title={person.name}>{person.name}</p>
                <p className={"truncate " + HOME_STYLES.secondary} title={person.subtitle}>{person.subtitle}</p>
              </div>
              <FollowButton person={person} />
            </li>
          )
        })}
      </ul>
      {showAllLink && <Link to={ROUTES.network} className={HOME_STYLES.footerAction}>
        View all recommendations →
      </Link>}
    </Card></div>
  )
}
