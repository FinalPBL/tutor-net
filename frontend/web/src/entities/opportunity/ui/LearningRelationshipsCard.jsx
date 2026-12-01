import { Link } from 'react-router-dom'
import { Avatar, Card } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { usePublicPerson } from '@/entities/profile'
import { getMarketplaceLoadErrorMessage } from '@/entities/opportunity/model/marketplaceErrors'
import { useMyRelationships } from '@/entities/opportunity/model/marketplaceQueries'
import { formatCreated } from '@/entities/opportunity/model/opportunityView'

// GET /learning-relationships/mine: created when a learner accepts an offer. The contract carries
// user ids and the accepted offer only (no request id, BE-024); the other person's name and photo
// come from their public Profile when it is public. This is a tutoring match, not a social
// connection, and no schedule or chat is attached to it (no Scheduling or Messaging API yet).
export function LearningRelationshipsCard({ role, title = 'Learning relationships' }) {
  const relationships = useMyRelationships()
  const items = [...(relationships.data ?? [])].sort((a, b) => String(b.createdAt).localeCompare(String(a.createdAt)))
  return (
    <Card padding="compact"><section aria-label="Learning relationships">
      <div className="flex items-baseline justify-between gap-2"><h2 className="text-lg font-semibold text-stone-900">{title}</h2>{relationships.isSuccess && items.length > 0 && <span className="text-sm font-semibold text-primary">{items.length}</span>}</div>
      <p className="mt-1 text-xs text-stone-500">{role === 'tutor' ? 'Learners who accepted your offers.' : 'Tutors whose offers you accepted.'}</p>
      {relationships.isPending ? <p role="status" className="mt-3 text-sm text-stone-500">Loading…</p>
        : relationships.isError ? <p role="alert" className="mt-3 text-sm text-red-700">{getMarketplaceLoadErrorMessage(relationships.error, 'relationships')}</p>
          : !items.length ? <p className="mt-3 text-sm text-stone-500">{role === 'tutor' ? 'When a learner accepts your offer, the match appears here.' : 'When you accept a tutor’s offer, the match appears here.'}</p>
            : <ul className="mt-3 divide-y divide-stone-100">{items.map(item => <RelationshipRow key={item.id} item={item} role={role} />)}</ul>}
    </section></Card>
  )
}

function RelationshipRow({ item, role }) {
  const kind = role === 'tutor' ? 'learner' : 'tutor'
  const otherId = kind === 'learner' ? item.learnerUserId : item.tutorUserId
  const person = usePublicPerson(otherId, kind)
  const label = kind === 'learner' ? 'Learner' : 'Tutor'
  const name = person.name ?? (person.isPending ? 'Loading…' : `${label} (profile not public)`)
  const profilePath = otherId ? (kind === 'learner' ? ROUTES.publicLearner(otherId) : ROUTES.publicTutor(otherId)) : null
  return (
    <li data-relationship-id={item.id} className="flex items-center gap-3 py-2.5">
      <Avatar name={person.name ?? ''} userId={otherId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="sm" />
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium text-stone-900">{name}</p>
        <p className="text-xs text-stone-500">{label} · matched {formatCreated(item.createdAt) ?? ''}</p>
      </div>
      {profilePath && !person.hidden && <Link to={profilePath} className="shrink-0 text-xs font-semibold text-primary underline">View Profile</Link>}
    </li>
  )
}
