import { Link } from 'react-router-dom'
import { Avatar, Card } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { usePublicPerson, useSessionUserId } from '@/entities/profile'
import { getMarketplaceLoadErrorMessage } from '@/entities/opportunity/model/marketplaceErrors'
import { useMyRelationships } from '@/entities/opportunity/model/marketplaceQueries'
import { formatCreated } from '@/entities/opportunity/model/opportunityView'
import { groupRelationshipsByPerson, relationshipsAs } from '@/entities/opportunity/model/relationshipView'

// Sidebar overview of GET /learning-relationships/mine: how many tutors (learners, for a tutor) and
// matches, the most recent one, and View All to My Learning / My Teaching where the full list lives.
// A tutoring match, not a social connection; no schedule or chat is attached (no API yet).
export function LearningRelationshipsCard({ role, title = 'Learning relationships' }) {
  const relationships = useMyRelationships()
  const mine = relationshipsAs(relationships.data, role, useSessionUserId())
  const groups = groupRelationshipsByPerson(mine, role)
  const total = mine.length
  const people = role === 'tutor' ? ['learner', 'learners'] : ['tutor', 'tutors']
  const workspace = role === 'tutor' ? ROUTES.myTeaching : ROUTES.myLearning
  return (
    <Card padding="compact"><section aria-label="Learning relationships">
      <div className="flex items-baseline justify-between gap-2">
        <h2 className="text-lg font-semibold text-stone-900">{title}</h2>
        {relationships.isSuccess && groups.length > 0 && <span className="text-sm font-semibold text-primary">{groups.length}</span>}
      </div>
      {relationships.isPending ? <p role="status" className="mt-3 text-sm text-stone-500">Loading…</p>
        : relationships.isError ? <p role="alert" className="mt-3 text-sm text-red-700">{getMarketplaceLoadErrorMessage(relationships.error, 'relationships')}</p>
          : !groups.length ? <p className="mt-2 text-sm text-stone-500">{role === 'tutor' ? 'When a learner accepts your offer, the match appears here.' : 'When you accept a tutor’s offer, the match appears here.'}</p>
            : <>
              <p className="mt-1 text-sm text-stone-600">{groups.length} {groups.length === 1 ? people[0] : people[1]} · {total} {total === 1 ? 'match' : 'matches'}</p>
              <LatestMatch group={groups[0]} kind={people[0]} />
            </>}
      {relationships.isSuccess && groups.length > 0 && (
        <Link to={workspace} className="mt-3 inline-flex text-sm font-semibold text-primary underline-offset-2 hover:underline">View All</Link>
      )}
    </section></Card>
  )
}

function LatestMatch({ group, kind }) {
  const person = usePublicPerson(group.otherId, kind)
  const name = person.name ?? (person.isPending ? 'Loading…' : `${kind === 'learner' ? 'Learner' : 'Tutor'} (profile not public)`)
  return (
    <div data-person-id={group.otherId} className="mt-3 flex items-center gap-3 rounded-lg bg-stone-50 px-3 py-2">
      <Avatar name={person.name ?? ''} userId={group.otherId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="sm" />
      <div className="min-w-0">
        <p className="truncate text-sm font-medium text-stone-900">{name}</p>
        <p className="text-xs text-stone-500">Latest match · {formatCreated(group.latest) ?? ''}</p>
      </div>
    </div>
  )
}
