import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { getRequestsLocation } from '@/features/opportunity-filter'
import {
  describeRequest, getMarketplaceLoadErrorMessage, getOfferErrorMessage, isAbortedRequest, MARKETPLACE_OFFER_STATUS, MARKETPLACE_STATUS,
  formatCreated, useAcceptOffer, useMyOffers, useOpportunity, useOpportunityOffers, useRejectOffer, useSubmitOffer,
} from '@/entities/opportunity'
import { usePublicPerson, useSessionUserId } from '@/entities/profile'
import { hasLearnerRole, useSessionRoles } from '@/entities/session'
import { useSkillLookup } from '@/entities/skill'
import { ROLES } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import logoSrc from '@/shared/assets/logo.png'
import { ArrowLeftIcon, Avatar, Card, ConfirmDialog, OfferStatusBadge, PillButton, TextAreaField } from '@/shared/ui'
import { formatOpportunityTitle } from '@/shared/utils'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'

// FE rule kept from the existing offer form (BE: optional and unbounded, BE-024).
const OFFER_MESSAGE_MAX = 500
const shortId = id => (typeof id === 'string' ? id.slice(0, 8) : '')

function Field({ label, value }) {
  return <div className="flex min-w-0 justify-between gap-4 sm:block"><dt className="shrink-0 text-stone-500">{label}</dt><dd className="min-w-0 break-words text-right text-stone-800 sm:mt-0.5 sm:text-left">{value ?? 'Not specified'}</dd></div>
}

// TUTOR: send one offer (message) on an OPEN request they did not post.
function SendOffer({ opportunityId }) {
  const submit = useSubmitOffer()
  const [message, setMessage] = useState('')
  const [submitted, setSubmitted] = useState(false)
  const [failure, setFailure] = useState('')
  const locked = useRef(false)
  const text = message.trim()
  const error = !text ? 'Add a short message for the learner.' : text.length > OFFER_MESSAGE_MAX ? `Message must be ${OFFER_MESSAGE_MAX} characters or fewer.` : ''
  async function send(event) {
    event.preventDefault()
    setSubmitted(true)
    if (error || locked.current) return
    locked.current = true
    setFailure('')
    try {
      await submit.mutateAsync({ opportunityId, message: text })
    } catch (failed) {
      if (!isAbortedRequest(failed)) setFailure(getOfferErrorMessage(failed, 'send'))
    } finally {
      locked.current = false
    }
  }
  return (
    <form onSubmit={send} noValidate className="space-y-3 border-t border-stone-200 p-5">
      <h2 className="text-lg font-semibold">Send an offer</h2>
      <TextAreaField id="offer-message" label="Message to the learner" required rows={4} maxLength={OFFER_MESSAGE_MAX} value={message} disabled={submit.isPending}
        onChange={event => { setMessage(event.target.value); setFailure('') }} error={submitted ? error : undefined} />
      <p className="-mt-2 text-right text-xs text-stone-500" aria-hidden="true">{text.length}/{OFFER_MESSAGE_MAX}</p>
      <p className="text-xs text-stone-500">Rates can’t be proposed yet; agree on the fee with the learner after they accept.</p>
      <div aria-live="polite">{failure && <p role="alert" className="text-sm text-red-700">{failure}</p>}</div>
      <div className="flex justify-end"><PillButton type="submit" variant="solid" disabled={submit.isPending}>{submit.isPending ? 'Sending…' : 'Send offer'}</PillButton></div>
    </form>
  )
}

function MyOffer({ offer }) {
  const note = {
    [MARKETPLACE_OFFER_STATUS.PENDING]: 'Your offer was sent. The learner will accept or decline it.',
    [MARKETPLACE_OFFER_STATUS.ACCEPTED]: 'The learner accepted your offer. You are now matched for this request.',
    [MARKETPLACE_OFFER_STATUS.REJECTED]: 'This offer was declined or the request was closed.',
  }[offer.status] ?? 'Offer status unavailable.'
  return (
    <section className="space-y-2 border-t border-stone-200 p-5" aria-label="Your offer">
      <div className="flex items-center justify-between gap-3"><h2 className="text-lg font-semibold">Your offer</h2><OfferStatusBadge status={offer.status} /></div>
      <p className="text-sm text-stone-700">{note}</p>
      {offer.message && <p className="whitespace-pre-wrap break-words rounded-lg bg-stone-50 p-3 text-sm text-stone-700">{offer.message}</p>}
      <p className="text-xs text-stone-500">Sent {formatCreated(offer.createdAt) ?? ''}</p>
    </section>
  )
}

// One offer, with the tutor's name and photo from their public Profile when it is public.
function OfferItem({ offer, canDecide, busy, onDecide }) {
  const tutor = usePublicPerson(offer.tutorUserId, 'tutor')
  const name = tutor.name ?? `Tutor ${shortId(offer.tutorUserId)}`
  return (
    <li data-offer-id={offer.id} className={`rounded-lg border p-4 ${canDecide ? 'border-primary/40 bg-primary/[0.03]' : 'border-stone-200'}`}>
      <div className="flex items-center justify-between gap-3">
        <div className="flex min-w-0 items-center gap-2.5">
          <Avatar name={tutor.name ?? ''} userId={offer.tutorUserId} src={tutor.avatar.src} onError={tutor.avatar.onError} onLoad={tutor.avatar.onLoad} size="sm" />
          <p className="min-w-0 truncate text-sm font-semibold text-stone-900">{name}{offer.tutorUserId && !tutor.hidden && <Link to={ROUTES.publicTutor(offer.tutorUserId)} className="ml-2 text-xs font-semibold text-primary underline">View Profile</Link>}</p>
        </div>
        <OfferStatusBadge status={offer.status} />
      </div>
      {offer.message && <p className="mt-2 whitespace-pre-wrap break-words text-sm text-stone-700">{offer.message}</p>}
      <p className="mt-2 text-xs text-stone-500">Sent {formatCreated(offer.createdAt) ?? ''}</p>
      {canDecide && (
        <div className="mt-3 flex flex-wrap justify-end gap-2">
          <PillButton disabled={busy} onClick={() => onDecide('reject', tutor.name)}>Decline</PillButton>
          <PillButton variant="solid" disabled={busy} onClick={() => onDecide('accept', tutor.name)}>Accept</PillButton>
        </div>
      )}
    </li>
  )
}

// Owner LEARNER: every offer on the request, with accept / reject while the request is OPEN.
function OwnerOffers({ opportunity }) {
  const offers = useOpportunityOffers(opportunity.id)
  const accept = useAcceptOffer()
  const reject = useRejectOffer()
  const [confirm, setConfirm] = useState(null)
  const [notice, setNotice] = useState('')
  const [failure, setFailure] = useState('')
  const open = opportunity.status === MARKETPLACE_STATUS.OPEN
  const busy = accept.isPending || reject.isPending
  // Opened from Tutor Applications on My Requests (#tutor-offers): bring the offers into view.
  const sectionRef = useRef(null)
  const { hash } = useLocation()
  const loaded = !offers.isPending
  useEffect(() => {
    if (hash === '#tutor-offers' && loaded) sectionRef.current?.scrollIntoView({ block: 'start' })
  }, [hash, loaded])
  async function decide(kind, offer, tutorName) {
    setConfirm(null); setFailure(''); setNotice('')
    try {
      await (kind === 'accept' ? accept : reject).mutateAsync({ offerId: offer.id, opportunityId: opportunity.id })
      setNotice(kind === 'accept' ? { matched: true, tutorUserId: offer.tutorUserId, tutorName } : { text: 'Offer declined.' })
    } catch (failed) {
      if (!isAbortedRequest(failed)) setFailure(getOfferErrorMessage(failed, kind))
    }
  }
  let body
  if (offers.isPending) body = <p role="status" className="text-sm text-stone-500">Loading offers…</p>
  else if (offers.isError) body = <div role="alert" className="flex flex-wrap items-center justify-between gap-2 text-sm text-red-700">{getMarketplaceLoadErrorMessage(offers.error, 'offers')}<PillButton onClick={() => offers.refetch()}>Try again</PillButton></div>
  else if (!offers.data.length) body = <p className="text-sm text-stone-500">No tutor has sent an offer yet.</p>
  else body = (
    <ul className="space-y-3">
      {offers.data.map(offer => (
        <OfferItem key={offer.id} offer={offer} canDecide={open && offer.status === MARKETPLACE_OFFER_STATUS.PENDING} busy={busy} onDecide={(kind, tutorName) => setConfirm({ kind, offer, tutorName })} />
      ))}
    </ul>
  )
  return (
    <section ref={sectionRef} id="tutor-offers" className="scroll-mt-20 space-y-3 border-t border-stone-200 p-5" aria-label="Tutor offers">
      <h2 className="text-lg font-semibold">Tutor offers</h2>
      {notice?.text && <p role="status" className="rounded-lg bg-primary/5 px-4 py-3 text-sm text-primary">{notice.text}</p>}
      {notice?.matched && <div role="status" className="rounded-lg border border-green-200 bg-green-50 px-4 py-3 text-sm text-green-900">
        <p className="font-semibold">You are matched with {notice.tutorName || 'this tutor'}.</p>
        <p className="mt-1">The request is now closed and the other pending offers were declined. The match is listed under Learning relationships on My Requests.</p>
        <div className="mt-2 flex flex-wrap gap-3"><Link to={ROUTES.publicTutor(notice.tutorUserId)} className="font-semibold text-primary underline">View tutor profile</Link><Link to={ROUTES.myRequests} className="font-semibold text-primary underline">Go to My Requests</Link></div>
      </div>}
      {failure && <p role="alert" className="rounded-lg bg-red-50 px-4 py-3 text-sm text-red-700">{failure}</p>}
      {body}
      <ConfirmDialog open={Boolean(confirm)} cancelLabel="Go back"
        title={confirm?.kind === 'accept' ? `Accept the offer from ${confirm.tutorName || `Tutor ${shortId(confirm.offer.tutorUserId)}`}? The request will close and other pending offers will be declined.` : 'Decline this offer?'}
        confirmLabel={confirm?.kind === 'accept' ? 'Accept offer' : 'Decline offer'}
        onCancel={() => setConfirm(null)} onConfirm={() => decide(confirm.kind, confirm.offer, confirm.tutorName)} />
    </section>
  )
}

// A Marketplace request (GET /api/v1/opportunities/{id}): tutors send offers, the learner who
// posted it decides on them. Backend data only (no poster profile or applicant count, BE-024).
export function MarketplaceOpportunityDetailPage() {
  const { opportunityId } = useParams()
  const navigate = useNavigate()
  const location = useLocation()
  const account = useAccountMode()
  const roles = useSessionRoles()
  const userId = useSessionUserId()
  const query = useOpportunity(opportunityId)
  const lookup = useSkillLookup()
  const tutorMode = account.mode === ROLES.TUTOR
  const myOffers = useMyOffers({ enabled: tutorMode })
  const origin = location.state?.origin === 'my-requests' ? 'my-requests' : location.state?.origin === 'applications' ? 'applications' : 'requests'
  const requestsReturnTo = location.state?.requestsReturnTo
  const back = {
    'my-requests': [ROUTES.myRequests, 'Back to My Requests'],
    applications: [ROUTES.myApplications, 'Back to applications'],
    requests: [typeof requestsReturnTo === 'string' && (requestsReturnTo === ROUTES.findRequests || requestsReturnTo.startsWith(`${ROUTES.findRequests}?`)) ? requestsReturnTo : getRequestsLocation(''), 'Back to requests'],
  }[origin]
  const header = <AppHeader logoSrc={logoSrc} activeId={origin === 'my-requests' ? NAV_IDS.MY_REQUESTS : origin === 'requests' ? NAV_IDS.REQUESTS : undefined} userInitials={account.user.initials} />

  let content
  if (query.isPending) content = <p role="status" className="p-5 text-sm text-stone-500">Loading request…</p>
  else if (query.isError) content = <div role="alert" className="space-y-3 p-5"><h1 className="text-lg font-semibold">{query.error?.response?.status === 404 || query.error?.response?.status === 400 ? 'Request not found' : 'Couldn’t load this request'}</h1><p className="text-sm text-stone-600">{getMarketplaceLoadErrorMessage(query.error)}</p>{![400, 404].includes(query.error?.response?.status) && <PillButton onClick={() => query.refetch()}>Try again</PillButton>}</div>
  else {
    const request = query.data
    const view = describeRequest(request, lookup)
    const owner = Boolean(userId) && request.learnerUserId === userId && hasLearnerRole(roles)
    const offer = (myOffers.data ?? []).find(item => item.opportunityId === request.id)
    content = <>
      <div className="px-5 pb-4">
        <p className="text-xs uppercase tracking-wide text-stone-500">Tutoring request · {view.status}</p>
        <h1 className="mt-2 break-words text-xl font-semibold text-stone-900">{formatOpportunityTitle(request.title)}</h1>
        <dl className="mt-4 grid gap-x-6 gap-y-2 text-sm sm:grid-cols-2">
          <Field label="Subject" value={view.subject.label} /><Field label="Grade" value={view.grade.label} />
          <Field label="Teaching mode" value={view.mode} /><Field label="Location" value={view.location} />
          <Field label="Preferred times" value={view.schedule} /><Field label="Fee" value={view.fee} />
          <Field label="Sessions per week" value={request.sessionsPerWeek} /><Field label="Expected start" value={request.expectedStartDate} />
          <Field label="Posted" value={view.created} />
        </dl>
        <h2 className="mt-5 text-sm font-semibold text-stone-900">Description</h2>
        <p className="mt-1 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-700">{request.description || 'No description provided.'}</p>
        {request.tutorRequirements && <><h2 className="mt-4 text-sm font-semibold text-stone-900">Tutor requirements</h2><p className="mt-1 whitespace-pre-wrap break-words text-sm text-stone-700">{request.tutorRequirements}</p></>}
      </div>
      {owner && <OwnerOffers opportunity={request} />}
      {!owner && tutorMode && (offer ? <MyOffer offer={offer} />
        : myOffers.isPending ? <p role="status" className="border-t border-stone-200 p-5 text-sm text-stone-500">Checking your offers…</p>
          : myOffers.isError ? <p role="alert" className="border-t border-stone-200 p-5 text-sm text-red-700">{getMarketplaceLoadErrorMessage(myOffers.error, 'offers')}</p>
            : request.status === MARKETPLACE_STATUS.OPEN ? <SendOffer opportunityId={request.id} />
              : <p className="border-t border-stone-200 p-5 text-sm text-stone-600">This request is no longer open for offers.</p>)}
    </>
  }
  return (
    <HomeLayout header={header} center={
      <Card as="article" padding="flush" className="p-0">
        <div className="p-5"><button type="button" onClick={() => navigate(back[0])} className="inline-flex items-center gap-1 text-sm font-medium text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"><ArrowLeftIcon size="small" />{back[1]}</button></div>
        {content}
      </Card>
    } />
  )
}
