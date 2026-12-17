import { Link } from 'react-router-dom'
import { useInboxActorId, useNetwork, selectRecommendations } from '@/entities/user'
import { FollowButton } from '@/features/follow-user'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Avatar, Card, HOME_STYLES } from '@/shared/ui'

export function PeopleYouMayKnow({ people, title = 'People you may know' }) {
  const network = useNetwork()
  const actorId = useInboxActorId()
  const recommendations = selectRecommendations(people, network).filter(person => person.id !== actorId)

  return (
    <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}><Card padding="compact">
      <h2 className={`${HOME_STYLES.cardTitle} truncate`} title={title}>{title}</h2>
      <ul className={HOME_STYLES.itemList}>
        {recommendations.map((person) => {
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
      <Link to={ROUTES.network} className={HOME_STYLES.footerAction}>
        View all recommendations →
      </Link>
    </Card></div>
  )
}
