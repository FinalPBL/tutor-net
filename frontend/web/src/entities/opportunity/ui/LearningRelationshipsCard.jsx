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
  const items = groupByPerson(relationships.data, role)
  return (
    <Card padding="compact"><section aria-label="Learning relationships">
      <div className="flex items-baseline justify-between gap-2"><h2 className="text-lg font-semibold text-stone-900">{title}</h2>{relationships.isSuccess && items.length > 0 && <span className="text-sm font-semibold text-primary" title={`${items.length} ${role === 'tutor' ? 'learners' : 'tutors'}`}>{items.length}</span>}</div>
      <p className="mt-1 text-xs text-stone-500">{role === 'tutor' ? 'Learners who accepted your offers.' : 'Tutors whose offers you accepted.'}</p>
      {relationships.isPending ? <p role="status" className="mt-3 text-sm text-stone-500">Loading…</p>
        : relationships.isError ? <p role="alert" className="mt-3 text-sm text-red-700">{getMarketplaceLoadErrorMessage(relationships.error, 'relationships')}</p>
          : !items.length ? <p className="mt-3 text-sm text-stone-500">{role === 'tutor' ? 'When a learner accepts your offer, the match appears here.' : 'When you accept a tutor’s offer, the match appears here.'}</p>
            : <ul className="mt-3 divide-y divide-stone-100">{items.map(item => <RelationshipRow key={item.otherId} item={item} role={role} />)}</ul>}
    </section></Card>
  )
}

// One row per other person (display only: every relationship stays as the Backend returns it),
// newest match first, with how many matches the two share.
function groupByPerson(relationships, role) {
  const groups = new Map()
  for (const item of relationships ?? []) {
    const otherId = role === 'tutor' ? item.learnerUserId : item.tutorUserId
    const group = groups.get(otherId) ?? { otherId, count: 0, latest: null, ids: [] }
    group.count += 1
    group.ids.push(item.id)
    if (!group.latest || String(item.createdAt).localeCompare(String(group.latest)) > 0) group.latest = item.createdAt
    groups.set(otherId, group)
  }
  return [...groups.values()].sort((a, b) => String(b.latest).localeCompare(String(a.latest)))
}

function RelationshipRow({ item, role }) {
  const kind = role === 'tutor' ? 'learner' : 'tutor'
  const otherId = item.otherId
  const person = usePublicPerson(otherId, kind)
  const label = kind === 'learner' ? 'Learner' : 'Tutor'
  const name = person.name ?? (person.isPending ? 'Loading…' : `${label} (profile not public)`)
  const profilePath = otherId ? (kind === 'learner' ? ROUTES.publicLearner(otherId) : ROUTES.publicTutor(otherId)) : null
  return (
    <li data-relationship-ids={item.ids.join(' ')} data-person-id={otherId} className="flex items-center gap-3 py-2.5">
      <Avatar name={person.name ?? ''} userId={otherId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="sm" />
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium text-stone-900">{name}</p>
        <p className="text-xs text-stone-500">{label} · {item.count > 1 ? `${item.count} matches · latest ${formatCreated(item.latest) ?? ''}` : `matched ${formatCreated(item.latest) ?? ''}`}</p>
      </div>
      {profilePath && !person.hidden && <Link to={profilePath} className="shrink-0 text-xs font-semibold text-primary underline">View Profile</Link>}
    </li>
  )
}
