import { Card, PillButton } from '@/shared/ui'
import { formatOpportunityTitle } from '@/shared/utils'
import { MARKETPLACE_STATUS } from '@/entities/opportunity'

export const REQUEST_ACTIONS_UNAVAILABLE = 'Editing and closing a request are not available yet.'

// One Marketplace opportunity of the signed-in Learner, with only Backend data. Edit and Close are
// shown but disabled: PUT /opportunities/{id} and /cancel are not integrated yet (Phase 2C.1).
export function MyRequestCard({ request, view, onOpen }) {
  const rows = [
    ['Subject', view.subject.label],
    ['Grade', view.grade.label],
    ['Teaching mode', view.mode],
    ['Location', view.location],
    ['Preferred times', view.schedule],
    ['Fee', view.fee],
    ['Created', view.created],
  ]
  const open = request.status === MARKETPLACE_STATUS.OPEN
  return (
    <Card as="article" padding="compact" className="min-w-0">
      <div data-request-id={request.id} className="min-w-0">
      <p className="text-xs uppercase tracking-wide text-stone-500">Tutoring request · <span data-request-status>{view.status}</span></p>
      <h2 className="mt-2 break-words text-lg font-semibold text-stone-900">
        <button type="button" onClick={onOpen} className="text-left hover:text-primary">{formatOpportunityTitle(request.title)}</button>
      </h2>
      <dl className="mt-3 grid gap-x-6 gap-y-2 text-sm sm:grid-cols-2">
        {rows.map(([label, value]) => (
          <div key={label} className="flex min-w-0 justify-between gap-4 sm:block">
            <dt className="shrink-0 text-stone-500">{label}</dt>
            <dd className="min-w-0 break-words text-right text-stone-800 sm:mt-0.5 sm:text-left">{value ?? 'Not specified'}</dd>
          </div>
        ))}
      </dl>
      <div className="mt-4 flex flex-wrap justify-end gap-2">
        <PillButton onClick={onOpen}>View Details</PillButton>
        {open && <PillButton disabled aria-disabled="true" title={REQUEST_ACTIONS_UNAVAILABLE}>Edit Request</PillButton>}
        {open && <PillButton disabled aria-disabled="true" title={REQUEST_ACTIONS_UNAVAILABLE}>Close Request</PillButton>}
      </div>
      </div>
    </Card>
  )
}
