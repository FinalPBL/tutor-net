import { Link } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { Avatar, Card, PillButton } from '@/shared/ui'
import { formatOpportunityTitle } from '@/shared/utils'
import { MARKETPLACE_OFFER_STATUS, MARKETPLACE_STATUS } from '@/entities/opportunity'
import { formatCreated } from '@/entities/opportunity/model/opportunityView'
import { usePublicPerson } from '@/entities/profile'
import { summarizeOffers } from '../model/requestView'

const SHOWN_APPLICANTS = 3
const OFFER_BADGES = {
  [MARKETPLACE_OFFER_STATUS.PENDING]: ['Awaiting reply', 'bg-primary/10 text-primary'],
  [MARKETPLACE_OFFER_STATUS.ACCEPTED]: ['Accepted', 'bg-emerald-50 text-emerald-700'],
  [MARKETPLACE_OFFER_STATUS.REJECTED]: ['Declined', 'bg-stone-100 text-stone-500'],
}

// The tutor of an offer, from the public Tutor Profile when it is public (never invented).
function useTutor(tutorUserId) {
  const person = usePublicPerson(tutorUserId, 'tutor')
  const name = person.name ?? (person.isPending ? 'Loading…' : 'Tutor (profile not public)')
  return { person, name }
}

function ApplicantRow({ offer }) {
  const { person, name } = useTutor(offer.tutorUserId)
  const [label, tone] = OFFER_BADGES[offer.status] ?? [offer.status, 'bg-stone-100 text-stone-500']
  return (
    <li data-offer-id={offer.id} className="flex min-w-0 items-center gap-3 py-2">
      <Avatar name={person.name ?? ''} userId={offer.tutorUserId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="sm" />
      <div className="min-w-0 flex-1">
        <p className="truncate text-sm font-medium text-stone-900">{name}</p>
        <p className="text-xs text-stone-500">Offer sent {formatCreated(offer.createdAt) ?? ''}</p>
      </div>
      <span className={`shrink-0 rounded-full px-2 py-0.5 text-xs font-semibold ${tone}`}>{label}</span>
    </li>
  )
}

function MatchedTutor({ offer }) {
  const { person, name } = useTutor(offer.tutorUserId)
  return (
    <div data-matched-tutor className="mt-3 flex min-w-0 items-center gap-3 rounded-lg bg-emerald-50 px-3 py-2.5">
      <Avatar name={person.name ?? ''} userId={offer.tutorUserId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="sm" />
      <div className="min-w-0 flex-1">
        <p className="text-sm font-semibold text-emerald-800">Successfully matched</p>
        <p className="truncate text-sm text-stone-800">{name}</p>
      </div>
      {!person.hidden && <Link to={ROUTES.publicTutor(offer.tutorUserId)} className="shrink-0 text-xs font-semibold text-primary underline">View Profile</Link>}
    </div>
  )
}

// Tutor Applications: the offers of this request (GET /opportunities/{id}/offers, owner only).
function TutorApplications({ offers, open, onOffers }) {
  const { total, pending, accepted } = summarizeOffers(offers.data)
  // Pending first, then the newest; read/unread is not tracked by the Backend, so nothing is "New".
  const sorted = [...(offers.data ?? [])].sort((a, b) =>
    (b.status === MARKETPLACE_OFFER_STATUS.PENDING) - (a.status === MARKETPLACE_OFFER_STATUS.PENDING)
    || String(b.createdAt).localeCompare(String(a.createdAt)))
  const shown = sorted.filter(offer => offer !== accepted).slice(0, SHOWN_APPLICANTS)
  return (
    <section aria-label="Tutor Applications" data-offer-summary className="mt-4 border-t border-stone-100 pt-3">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h3 className="text-sm font-semibold text-stone-900">Tutor Applications</h3>
        {offers.isSuccess && total > 0 && (
          <p className="text-xs text-stone-500" aria-live="polite">
            {total} {total === 1 ? 'offer' : 'offers'}
            {open && pending > 0 && <> · <span className="font-semibold text-primary">{pending} awaiting reply</span></>}
          </p>
        )}
      </div>
      {offers.isPending ? <p role="status" className="mt-2 text-sm text-stone-400">Checking applications…</p>
        : offers.isError ? <p className="mt-2 text-sm text-stone-500">Applications are unavailable right now.</p>
          : total === 0 ? <p className="mt-2 text-sm text-stone-500">No applications yet</p>
            : <>
              {accepted && <MatchedTutor offer={accepted} />}
              {shown.length > 0 && <ul className="mt-1 divide-y divide-stone-100">{shown.map(offer => <ApplicantRow key={offer.id} offer={offer} />)}</ul>}
              {sorted.length - (accepted ? 1 : 0) > shown.length && <p className="text-xs text-stone-500">+{sorted.length - (accepted ? 1 : 0) - shown.length} more</p>}
            </>}
      {onOffers && offers.isSuccess && total > 0 && (
        <div className="mt-3 flex justify-end">
          <PillButton variant={open ? 'solid' : 'outline'} onClick={onOffers}>{`Review Offers (${total})`}</PillButton>
        </div>
      )}
    </section>
  )
}

// One Marketplace opportunity of the signed-in Learner, with only Backend data. Edit and Close are
// offered only while the request is OPEN (the Backend answers 409 otherwise).
export function MyRequestCard({ request, view, offers, onOpen, onOffers, onEdit, onClose, busy = false }) {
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
  const { pending } = summarizeOffers(offers.data)
  const waiting = open && pending > 0
  return (
    <Card as="article" padding="compact" className={`min-w-0 ${waiting ? 'border-l-4 border-l-primary bg-primary/[0.03]' : ''}`}>
      <div data-request-id={request.id} className="min-w-0">
      <div className="flex flex-wrap items-center justify-between gap-2">
        <p className="text-xs uppercase tracking-wide text-stone-500">Tutoring request · <span data-request-status>{view.status}</span></p>
        {waiting && <span className="rounded-full bg-primary px-2.5 py-0.5 text-xs font-semibold text-white">{pending} {pending === 1 ? 'offer awaits' : 'offers await'} your reply</span>}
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
        {open && <PillButton disabled={busy} onClick={onEdit}>Edit Request</PillButton>}
        {open && <PillButton disabled={busy} onClick={onClose}>{busy ? 'Closing…' : 'Close Request'}</PillButton>}
      </div>
      <TutorApplications offers={offers} open={open} onOffers={onOffers} />
      </div>
    </Card>
  )
}
