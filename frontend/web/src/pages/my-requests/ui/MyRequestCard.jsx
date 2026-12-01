import { Card, PillButton } from '@/shared/ui'
import { formatOpportunityTitle } from '@/shared/utils'
import { MARKETPLACE_OFFER_STATUS, MARKETPLACE_STATUS, useOpportunityOffers } from '@/entities/opportunity'

// One Marketplace opportunity of the signed-in Learner, with only Backend data. Edit and Close are
// offered only while the request is OPEN (the Backend answers 409 otherwise).
export function MyRequestCard({ request, view, onOpen, onOffers, onEdit, onClose, busy = false }) {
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
  // Offers of this request (GET /opportunities/{id}/offers, owner only); shared with the detail page.
  const offers = useOpportunityOffers(request.id, { staleTime: 30_000 })
  const total = offers.data?.length ?? 0
  const pending = offers.data?.filter(offer => offer.status === MARKETPLACE_OFFER_STATUS.PENDING).length ?? 0
  const waiting = open && pending > 0
  return (
    <Card as="article" padding="compact" className={`min-w-0 ${waiting ? 'border-l-4 border-l-primary bg-primary/[0.03]' : ''}`}>
      <div data-request-id={request.id} className="min-w-0">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-xs uppercase tracking-wide text-stone-500">Tutoring request · <span data-request-status>{view.status}</span></p>
        <p data-offer-summary className="text-xs" aria-live="polite">
          {offers.isPending ? <span className="text-stone-400">Checking offers…</span>
            : offers.isError ? <span className="text-stone-500">Offers unavailable</span>
              : waiting ? <span className="rounded-full bg-primary px-2.5 py-0.5 font-semibold text-white">{pending} {pending === 1 ? 'offer awaits' : 'offers await'} your reply</span>
                : <span className="text-stone-500">{total ? `${total} ${total === 1 ? 'offer' : 'offers'}` : 'No offers yet'}</span>}
        </p>
      </div>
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
        {onOffers && <PillButton variant={waiting ? 'solid' : 'outline'} onClick={onOffers}>{offers.isSuccess ? `View Offers (${total})` : 'View Offers'}</PillButton>}
        {open && <PillButton disabled={busy} onClick={onEdit}>Edit Request</PillButton>}
        {open && <PillButton disabled={busy} onClick={onClose}>{busy ? 'Closing…' : 'Close Request'}</PillButton>}
      </div>
      </div>
    </Card>
  )
}
