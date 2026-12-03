import { Card, PillButton } from '@/shared/ui'
import { MARKETPLACE_STATUS, RequestHeading, RequestMetadata, RequestFooter } from '@/entities/opportunity'
import { personDisplayName, ProfileLink, usePublicPerson } from '@/entities/profile'
import { summarizeOffers } from '../model/requestView'

// The tutor of the accepted offer, from the public Tutor Profile when it is published (never
// invented), with View Profile always offered.
function MatchedTutorName({ tutorUserId }) {
  const person = usePublicPerson(tutorUserId, 'tutor')
  return <>
    <span className={`truncate font-medium ${person.name ? 'text-stone-900' : 'text-stone-500'}`}>{personDisplayName(person, 'Tutor')}</span>
    <span aria-hidden="true" className="shrink-0 text-stone-400">·</span>
    <ProfileLink userId={tutorUserId} kind="tutor" variant="text" className="shrink-0 font-semibold text-primary underline-offset-2 hover:underline" />
  </>
}

// Tutor Applications: one line per card whatever the number of offers
// (GET /opportunities/{id}/offers, owner only). The list itself lives on the request page.
// Read/unread is not tracked by the Backend, so no offer is called "New".
function TutorApplications({ offers, open, onOffers }) {
  const { total, pending, accepted } = summarizeOffers(offers.data)
  let status
  if (offers.isPending) status = <span className="text-stone-400">Checking applications…</span>
  else if (offers.isError) status = <span className="text-stone-500">Applications unavailable</span>
  else if (accepted) status = <span data-matched-tutor className="flex min-w-0 items-center gap-1.5"><span className="shrink-0 font-semibold text-emerald-700">Successfully matched</span><span aria-hidden="true" className="text-stone-400">·</span><MatchedTutorName tutorUserId={accepted.tutorUserId} /></span>
  else if (!total) status = <span className="text-stone-500">No applications yet</span>
  else if (open && pending) status = <span className="rounded-full bg-primary px-2.5 py-0.5 text-xs font-semibold text-white">{pending} awaiting reply</span>
  else status = <span className="text-stone-500">No offer awaiting reply</span>
  const label = offers.isSuccess ? `Tutor Applications (${total})` : 'Tutor Applications'
  return (
    <div aria-label="Tutor Applications" data-offer-summary className="mt-4 flex min-h-9 min-w-0 flex-wrap items-center justify-between gap-x-3 gap-y-1 border-t border-stone-100 pt-3 text-sm" aria-live="polite">
      {onOffers && offers.isSuccess && total > 0
        ? <button type="button" onClick={onOffers} className={`shrink-0 font-semibold underline-offset-2 hover:underline ${open && pending ? 'text-primary' : 'text-stone-900'}`}>{label} <span aria-hidden="true">›</span></button>
        : <span className="shrink-0 font-semibold text-stone-900">{label}</span>}
      <span className="flex min-w-0 items-center">{status}</span>
    </div>
  )
}

// One Marketplace opportunity of the signed-in Learner, with only Backend data. Edit and Close are
// offered only while the request is OPEN (the Backend answers 409 otherwise).
export function MyRequestCard({ request, view, offers, onOpen, onOffers, onEdit, onClose, busy = false }) {
  const open = request.status === MARKETPLACE_STATUS.OPEN
  const { pending } = summarizeOffers(offers.data)
  const waiting = open && pending > 0
  return (
    <Card as="article" padding="compact" className={`min-w-0 ${waiting ? 'border-l-4 border-l-primary bg-primary/[0.03]' : ''}`}>
      <div data-request-id={request.id} className="min-w-0">
      <RequestHeading view={view} title={request.title} status={request.status} onOpen={onOpen} badge={waiting && <span className="rounded-full bg-primary px-2.5 py-0.5 text-xs font-semibold text-white">{pending} {pending === 1 ? 'offer awaits' : 'offers await'} your reply</span>} />
      <RequestMetadata view={view} />
      <RequestFooter view={view}>
        <PillButton onClick={onOpen}>View Details</PillButton>
        {open && <PillButton disabled={busy} onClick={onEdit}>Edit Request</PillButton>}
        {open && <PillButton disabled={busy} onClick={onClose}>{busy ? 'Cancelling…' : 'Cancel Request'}</PillButton>}
      </RequestFooter>
      <TutorApplications offers={offers} open={open} onOffers={onOffers} />
      </div>
    </Card>
  )
}
