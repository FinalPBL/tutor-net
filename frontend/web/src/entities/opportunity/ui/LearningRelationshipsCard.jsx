import { Link } from 'react-router-dom'
import { Card } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { getMarketplaceLoadErrorMessage } from '@/entities/opportunity/model/marketplaceErrors'
import { useMyRelationships } from '@/entities/opportunity/model/marketplaceQueries'
import { formatCreated } from '@/entities/opportunity/model/opportunityView'

// GET /learning-relationships/mine: created when a learner accepts an offer. The contract carries
// user ids and the accepted offer only (no names, no request id, BE-024).
export function LearningRelationshipsCard({ role }) {
  const relationships = useMyRelationships()
  return (
    <Card padding="compact" aria-label="Learning relationships">
      <h2 className="text-lg font-semibold text-stone-900">Learning relationships</h2>
      {relationships.isPending ? <p role="status" className="mt-3 text-sm text-stone-500">Loading…</p>
        : relationships.isError ? <p role="alert" className="mt-3 text-sm text-red-700">{getMarketplaceLoadErrorMessage(relationships.error, 'relationships')}</p>
          : !relationships.data.length ? <p className="mt-3 text-sm text-stone-500">{role === 'tutor' ? 'When a learner accepts your offer, the match appears here.' : 'When you accept a tutor’s offer, the match appears here.'}</p>
            : <ul className="mt-3 space-y-2 text-sm">{relationships.data.map(item => <li key={item.id} data-relationship-id={item.id} className="flex justify-between gap-3"><span className="text-stone-700">Matched {formatCreated(item.createdAt) ?? ''}</span><span className="text-stone-500">{role === 'tutor' ? 'Learner' : 'Tutor'} {String((role === 'tutor' ? item.learnerUserId : item.tutorUserId) ?? '').slice(0, 8)}{role !== 'tutor' && item.tutorUserId && <Link to={ROUTES.publicTutor(item.tutorUserId)} className="ml-2 font-semibold text-primary underline">Profile</Link>}</span></li>)}</ul>}
    </Card>
  )
}

