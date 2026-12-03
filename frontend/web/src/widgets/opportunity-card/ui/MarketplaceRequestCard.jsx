import { ProfileLink } from '@/entities/profile'
import { Card, OfferStatusBadge, PillButton } from '@/shared/ui'
import { formatOpportunityTitle } from '@/shared/utils'

// One OPEN Marketplace request as a tutor sees it in Find Requests. Backend data only: the
// contract has no poster profile, applicant count or budget range (BE-024), so none is shown; the
// poster's profile is reachable through `learnerUserId` (the Profile page decides what is visible).
// No profile is fetched per card.
// `offer` is the signed-in tutor's own offer for this request (GET /offers/mine), if any.
export function MarketplaceRequestCard({ request, view, offer, onOpen }) {
  const rows = [
    ['Subject', view.subject.label],
    ['Grade', view.grade.label],
    ['Teaching mode', view.mode],
    ['Location', view.location],
    ['Preferred times', view.schedule],
    ['Fee', view.fee],
    ['Posted', view.created],
  ]
  return (
    <Card as="article" padding="compact" className="min-w-0">
      <div data-opportunity-id={request.id} className="min-w-0">
        <div className="flex items-center justify-between gap-3">
          <p className="text-xs uppercase tracking-wide text-stone-500">Tutoring request · {view.status}</p>
          {offer && <OfferStatusBadge status={offer.status} />}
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
        <div className="mt-4 flex flex-wrap items-center justify-end gap-2">
          <ProfileLink userId={request.learnerUserId} kind="learner">View Learner Profile</ProfileLink>
          <PillButton variant={offer ? 'outline' : 'solid'} onClick={onOpen}>{offer ? 'View request' : 'View & send offer'}</PillButton>
        </div>
      </div>
    </Card>
  )
}
