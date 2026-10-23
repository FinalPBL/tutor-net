import { useState } from 'react'
import { Avatar, Card, HOME_STYLES, PillButton } from '@/shared/ui'

export function PeopleYouMayKnow({ people, title = 'People you may know' }) {
  const [followedIds, setFollowedIds] = useState([])
  const follow = (personId) => setFollowedIds((current) => [...current, personId])

  return (
    <Card padding="compact">
      <h2 className={HOME_STYLES.cardTitle}>{title}</h2>
      <ul className={HOME_STYLES.itemList}>
        {people.map((person) => {
          const isFollowed = followedIds.includes(person.id)
          return (
            <li key={person.id} className="flex items-center gap-3">
              <Avatar initials={person.initials} />
              <div className="min-w-0 flex-1 text-sm leading-relaxed">
                <p className={`${HOME_STYLES.itemTitle} truncate`} title={person.name}>{person.name}</p>
                <p className={"truncate " + HOME_STYLES.secondary} title={person.subtitle}>{person.subtitle}</p>
              </div>
              <PillButton disabled={isFollowed} onClick={() => follow(person.id)}>
                {isFollowed ? 'Following' : '+ Follow'}
              </PillButton>
            </li>
          )
        })}
      </ul>
      <button type="button" className={HOME_STYLES.footerAction}>
        View all recommendations →
      </button>
    </Card>
  )
}
