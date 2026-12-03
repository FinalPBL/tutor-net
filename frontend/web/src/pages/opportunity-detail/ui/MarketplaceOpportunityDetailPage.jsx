import { useEffect, useRef, useState } from 'react'
import { Link, useLocation, useNavigate, useParams } from 'react-router-dom'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { getRequestsLocation } from '@/features/opportunity-filter'
import {
  describeRequest, getMarketplaceLoadErrorMessage, getOfferErrorMessage, isAbortedRequest, MARKETPLACE_OFFER_STATUS, MARKETPLACE_STATUS,
  formatCreated, partnerAnchor, useAcceptOffer, useMyOffers, useMyRelationships, useOpportunity, useOpportunityOffers, useRejectOffer, useSubmitOffer,
} from '@/entities/opportunity'
import { personDisplayName, ProfileLink, usePublicPerson, useSessionUserId } from '@/entities/profile'
import { hasLearnerRole, useSessionRoles } from '@/entities/session'
import { useSkillLookup } from '@/entities/skill'
import { ROLES } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import logoSrc from '@/shared/assets/logo.png'
import {
  ArrowLeftIcon, Avatar, BookIcon, BriefcaseIcon, Card, CheckIcon, ChevronDownIcon, ClockIcon, ConfirmDialog, FileIcon, GraduationCapIcon,
  HomeIcon, OfferStatusBadge, PillButton, PinIcon, TextAreaField,
} from '@/shared/ui'
import { formatOpportunityTitle } from '@/shared/utils'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'

// FE rule kept from the existing offer form (BE: optional and unbounded, BE-024).
const OFFER_MESSAGE_MAX = 500
const shortId = id => (typeof id === 'string' ? id.slice(0, 8) : '')
const SECTION = 'border-t border-stone-200 p-5 sm:px-6'
const PRIMARY_LINK = 'inline-flex items-center justify-center rounded-full bg-primary px-4 py-1.5 text-sm font-semibold text-white hover:bg-primary-dark focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
const SECONDARY_LINK = 'inline-flex items-center justify-center rounded-full border border-primary px-4 py-1.5 text-sm font-semibold text-primary hover:bg-primary/5 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

const STATUS_STYLE = {
  [MARKETPLACE_STATUS.OPEN]: ['Open for offers', 'bg-primary/10 text-primary'],
  [MARKETPLACE_STATUS.CLOSED]: ['Matched', 'bg-emerald-50 text-emerald-700'],
  [MARKETPLACE_STATUS.CANCELLED]: ['Cancelled', 'bg-stone-100 text-stone-600'],
}
const pendingFirst = (a, b) => (b.status === MARKETPLACE_OFFER_STATUS.PENDING) - (a.status === MARKETPLACE_OFFER_STATUS.PENDING)
  || String(b.createdAt ?? '').localeCompare(String(a.createdAt ?? ''))

function StatusPill({ status, fallback }) {
  const [label, tone] = STATUS_STYLE[status] ?? [fallback, 'bg-stone-100 text-stone-600']
  return <span data-request-status className={`inline-flex items-center rounded-full px-2.5 py-0.5 text-xs font-semibold ${tone}`}>{label}</span>
}

// Request facts with an icon each; optional facts without data are left out.
function Facts({ request, view }) {
  const facts = [
    ['Subject', BookIcon, view.subject.label, true],
    ['Grade', GraduationCapIcon, view.grade.label, true],
    ['Teaching mode', HomeIcon, view.mode],
    ['Location', PinIcon, view.location],
    ['Preferred times', ClockIcon, view.schedule],
    ['Tuition fee', BriefcaseIcon, view.fee],
    ['Sessions per week', ClockIcon, request.sessionsPerWeek],
    ['Expected start', FileIcon, request.expectedStartDate],
  ].filter(([, , value, always]) => always || (value !== null && value !== undefined && value !== ''))
  return (
    <dl className="mt-5 grid gap-3 sm:grid-cols-2">
      {facts.map(([label, Icon, value]) => (
        <div key={label} className="flex min-w-0 items-start gap-3 rounded-xl border border-stone-100 bg-stone-50/70 p-3">
          <span className="flex h-9 w-9 shrink-0 items-center justify-center rounded-full bg-primary/10 text-primary"><Icon className="h-4 w-4" /></span>
          <div className="min-w-0">
            <dt className="text-xs font-medium uppercase tracking-wide text-stone-500">{label}</dt>
            <dd className="mt-0.5 whitespace-pre-wrap break-words text-sm font-semibold text-stone-900">{value ?? 'Not specified'}</dd>
          </div>
        </div>
      ))}
    </dl>
  )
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
    <form onSubmit={send} noValidate className={`space-y-3 ${SECTION}`}>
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

// The date a match was created: the relationship whose acceptedOfferId is this offer (no guess).
function useMatchedAt(offerId) {
  const relationships = useMyRelationships({ enabled: Boolean(offerId) })
  return (relationships.data ?? []).find(item => item.acceptedOfferId === offerId)?.createdAt ?? null
}

// One card for a match, used by both sides: the other person, match date, the accepted offer's
// message, Go to My Learning / My Teaching and the other person's profile.
function MatchedCard({ heading, notice, partnerId, partnerKind, offer, workspace }) {
  const person = usePublicPerson(partnerId, partnerKind)
  const matchedAt = useMatchedAt(offer.id)
  const label = partnerKind === 'tutor' ? 'Tutor' : 'Learner'
  const name = personDisplayName(person, label)
  return (
    <section aria-label="Matched" data-matched-card className={SECTION}>
      <div className="rounded-xl border border-emerald-200 bg-emerald-50/60 p-4 sm:p-5">
        <p className="flex items-center gap-1.5 text-xs font-semibold uppercase tracking-wide text-emerald-700"><CheckIcon className="h-4 w-4" />{heading}</p>
        {notice && <p role="status" className="mt-1 text-sm font-medium text-emerald-900">{notice}</p>}
        <div className="mt-3 flex min-w-0 items-center gap-3">
          <Avatar name={person.name ?? ''} userId={partnerId} src={person.avatar.src} onError={person.avatar.onError} onLoad={person.avatar.onLoad} size="md" />
          <div className="min-w-0">
            <p className={`break-words text-base font-semibold ${person.name ? 'text-stone-900' : 'text-stone-500'}`}>{name}</p>
            <p className="text-sm text-stone-600">{label}{matchedAt ? ` · matched ${formatCreated(matchedAt)}` : ''}</p>
            {person.failed && <button type="button" onClick={person.retry} className="mt-1 text-xs font-semibold text-primary underline-offset-2 hover:underline">Try again</button>}
          </div>
        </div>
        {offer.message && <blockquote className="mt-3 whitespace-pre-wrap break-words rounded-lg bg-white p-3 text-sm text-stone-700">{offer.message}</blockquote>}
        <div className="mt-4 flex flex-wrap gap-2">
          <Link to={{ pathname: workspace.path, hash: partnerAnchor(partnerId) }} className={PRIMARY_LINK}>{workspace.label}</Link>
          <ProfileLink userId={partnerId} kind={partnerKind} className={SECONDARY_LINK}>View {label} Profile</ProfileLink>
        </div>
      </div>
    </section>
  )
}

// TUTOR: their offer on this request (GET /offers/mine).
function MyOffer({ offer, learnerUserId }) {
  if (offer.status === MARKETPLACE_OFFER_STATUS.ACCEPTED) {
    return <MatchedCard heading="Your offer was accepted" notice="The learner accepted your offer. You are now matched for this request."
      partnerId={learnerUserId} partnerKind="learner" offer={offer} workspace={{ path: ROUTES.myTeaching, label: 'Go to My Teaching' }} />
  }
  const note = {
    [MARKETPLACE_OFFER_STATUS.PENDING]: 'Your offer was sent. The learner will accept or decline it.',
    [MARKETPLACE_OFFER_STATUS.REJECTED]: 'This offer was declined or the request was closed.',
  }[offer.status] ?? 'Offer status unavailable.'
  return (
    <section className={`space-y-2 ${SECTION}`} aria-label="Your offer">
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
  const name = tutor.name ?? (tutor.isPending || tutor.failed ? personDisplayName(tutor, 'Tutor') : `Tutor ${shortId(offer.tutorUserId)}`)
  return (
    <li data-offer-id={offer.id} className={`rounded-xl border p-4 ${canDecide ? 'border-primary/40 bg-primary/[0.03]' : 'border-stone-200 bg-white'}`}>
      <div className="flex items-start justify-between gap-3">
        <div className="flex min-w-0 items-center gap-3">
          <Avatar name={tutor.name ?? ''} userId={offer.tutorUserId} src={tutor.avatar.src} onError={tutor.avatar.onError} onLoad={tutor.avatar.onLoad} size="sm" />
          <div className="min-w-0">
            <p className="truncate text-sm font-semibold text-stone-900">{name}</p>
            <p className="text-xs text-stone-500">Sent {formatCreated(offer.createdAt) ?? ''}{offer.tutorUserId && <> · <ProfileLink userId={offer.tutorUserId} kind="tutor" variant="text" /></>}</p>
          </div>
        </div>
        <OfferStatusBadge status={offer.status} />
      </div>
      {offer.message && <p className="mt-3 whitespace-pre-wrap break-words text-sm leading-relaxed text-stone-700">{offer.message}</p>}
      {canDecide && (
        <div className="mt-3 flex flex-wrap justify-end gap-2">
          <PillButton disabled={busy} onClick={() => onDecide('reject', tutor.name)}>Decline</PillButton>
          <PillButton variant="solid" disabled={busy} onClick={() => onDecide('accept', tutor.name)}>Accept</PillButton>
        </div>
      )}
    </li>
  )
}

// Every offer of a closed or cancelled request, declined ones included, folded away.
function ApplicationHistory({ offers }) {
  return (
    <details className="group rounded-xl border border-stone-200" data-application-history>
      <summary className="flex cursor-pointer list-none items-center justify-between gap-3 px-4 py-3 text-sm font-semibold text-stone-900 [&::-webkit-details-marker]:hidden">
        <span>Application History ({offers.length})</span>
        <ChevronDownIcon className="h-4 w-4 text-stone-500 transition-transform group-open:rotate-180" />
      </summary>
      <ul className="space-y-3 border-t border-stone-100 p-4">
        {offers.map(offer => <OfferItem key={offer.id} offer={offer} canDecide={false} />)}
      </ul>
    </details>
  )
}

// Owner LEARNER: OPEN → the offers to decide on (pending first); matched → one Matched card and the
// Application History; cancelled → the history only.
function OwnerOffers({ opportunity }) {
  const offers = useOpportunityOffers(opportunity.id)
  const accept = useAcceptOffer()
  const reject = useRejectOffer()
  const [confirm, setConfirm] = useState(null)
  const [notice, setNotice] = useState(null)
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
    setConfirm(null); setFailure(''); setNotice(null)
    try {
      await (kind === 'accept' ? accept : reject).mutateAsync({ offerId: offer.id, opportunityId: opportunity.id })
      setNotice(kind === 'accept' ? { matched: true, tutorName } : { text: 'Offer declined.' })
    } catch (failed) {
      if (!isAbortedRequest(failed)) setFailure(getOfferErrorMessage(failed, kind))
    }
  }
  const list = [...(offers.data ?? [])].sort(pendingFirst)
  const pending = list.filter(offer => offer.status === MARKETPLACE_OFFER_STATUS.PENDING).length
  const accepted = list.find(offer => offer.status === MARKETPLACE_OFFER_STATUS.ACCEPTED) ?? null

  let body
  if (offers.isPending) body = <p role="status" className="text-sm text-stone-500">Loading offers…</p>
  else if (offers.isError) body = <div role="alert" className="flex flex-wrap items-center justify-between gap-2 text-sm text-red-700">{getMarketplaceLoadErrorMessage(offers.error, 'offers')}<PillButton onClick={() => offers.refetch()}>Try again</PillButton></div>
  else if (!list.length) body = <p className="rounded-xl border border-dashed border-stone-300 p-4 text-center text-sm text-stone-500">{open ? 'No tutor has sent an offer yet.' : 'No tutor sent an offer on this request.'}</p>
  else if (open) body = (
    <ul className="space-y-3">
      {list.map(offer => (
        <OfferItem key={offer.id} offer={offer} canDecide={offer.status === MARKETPLACE_OFFER_STATUS.PENDING} busy={busy} onDecide={(kind, tutorName) => setConfirm({ kind, offer, tutorName })} />
      ))}
    </ul>
  )
  else body = <ApplicationHistory offers={list} />

  return (
    <>
      {!open && accepted && (
        <MatchedCard heading="Successfully matched" partnerId={accepted.tutorUserId} partnerKind="tutor" offer={accepted}
          notice={notice?.matched ? `Offer accepted. You are matched with ${notice.tutorName || 'this tutor'}.` : null}
          workspace={{ path: ROUTES.myLearning, label: 'Go to My Learning' }} />
      )}
      <section ref={sectionRef} id="tutor-offers" className={`scroll-mt-20 space-y-3 ${SECTION}`} aria-label="Tutor offers">
        <div className="flex flex-wrap items-baseline justify-between gap-2">
          <h2 className="text-lg font-semibold">{open ? 'Tutor offers' : 'Applications'}</h2>
          {offers.isSuccess && list.length > 0 && (
            <p className="text-sm text-stone-500">{list.length} {list.length === 1 ? 'offer' : 'offers'}{open && pending > 0 && <> · <span className="font-semibold text-primary">{pending} awaiting reply</span></>}</p>
          )}
        </div>
        {notice?.text && <p role="status" className="rounded-lg bg-primary/5 px-4 py-3 text-sm text-primary">{notice.text}</p>}
        {failure && <p role="alert" className="rounded-lg bg-red-50 px-4 py-3 text-sm text-red-700">{failure}</p>}
        {body}
        <ConfirmDialog open={Boolean(confirm)} cancelLabel="Go back"
          title={confirm?.kind === 'accept' ? `Accept the offer from ${confirm.tutorName || `Tutor ${shortId(confirm.offer.tutorUserId)}`}? The request will close and other pending offers will be declined.` : 'Decline this offer?'}
          confirmLabel={confirm?.kind === 'accept' ? 'Accept offer' : 'Decline offer'}
          onCancel={() => setConfirm(null)} onConfirm={() => decide(confirm.kind, confirm.offer, confirm.tutorName)} />
      </section>
    </>
  )
}

// Right rail: where the request stands (posted → offers → matched), from the request and offers.
function Journey({ request, view, offersCount = null, matched, tutorOffer = null }) {
  const offersStep = tutorOffer
    ? ['Offer sent', formatCreated(tutorOffer.createdAt) ?? '', true]
    : ['Tutor offers', offersCount === null ? '' : `${offersCount} ${offersCount === 1 ? 'offer' : 'offers'}`, Boolean(offersCount)]
  const declined = tutorOffer?.status === MARKETPLACE_OFFER_STATUS.REJECTED
  const steps = [
    ['Request posted', view.created ?? '', true],
    offersStep,
    request.status === MARKETPLACE_STATUS.CANCELLED ? ['Cancelled', 'Closed by the learner', true]
      : ['Matched', matched ? (tutorOffer ? 'Your offer was accepted' : 'Tutor selected') : declined ? 'Not selected' : 'Not yet', matched],
  ]
  return (
    <Card padding="compact">
      <h2 className="text-lg font-semibold text-stone-900">Request progress</h2>
      <ol className="mt-4 space-y-4">
        {steps.map(([label, detail, done], index) => (
          <li key={label} className="flex gap-3">
            <span className={`flex h-6 w-6 shrink-0 items-center justify-center rounded-full text-xs font-semibold ${done ? 'bg-primary text-white' : 'border border-stone-300 text-stone-400'}`}>{done ? <CheckIcon className="h-3.5 w-3.5" /> : index + 1}</span>
            <div className="min-w-0"><p className={`text-sm font-semibold ${done ? 'text-stone-900' : 'text-stone-500'}`}>{label}</p>{detail && <p className="text-xs text-stone-500">{detail}</p>}</div>
          </li>
        ))}
      </ol>
    </Card>
  )
}

function OwnerJourney({ request, view }) {
  const offers = useOpportunityOffers(request.id)
  const matched = (offers.data ?? []).some(offer => offer.status === MARKETPLACE_OFFER_STATUS.ACCEPTED)
  return <Journey request={request} view={view} offersCount={offers.isSuccess ? offers.data.length : null} matched={matched} />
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
  const backLink = <button type="button" onClick={() => navigate(back[0])} className="inline-flex items-center gap-1 text-sm font-medium text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"><ArrowLeftIcon size="small" />{back[1]}</button>

  let content
  let right = null
  if (query.isPending) content = <p role="status" className="p-5 text-sm text-stone-500">Loading request…</p>
  else if (query.isError) content = <div role="alert" className="space-y-3 p-5"><h1 className="text-lg font-semibold">{query.error?.response?.status === 404 || query.error?.response?.status === 400 ? 'Request not found' : 'Couldn’t load this request'}</h1><p className="text-sm text-stone-600">{getMarketplaceLoadErrorMessage(query.error)}</p>{![400, 404].includes(query.error?.response?.status) && <PillButton onClick={() => query.refetch()}>Try again</PillButton>}</div>
  else {
    const request = query.data
    const view = describeRequest(request, lookup)
    const owner = Boolean(userId) && request.learnerUserId === userId && hasLearnerRole(roles)
    const offer = (myOffers.data ?? []).find(item => item.opportunityId === request.id)
    content = <>
      <div className="px-5 pb-5 sm:px-6">
        <div className="flex flex-wrap items-center gap-2">
          <StatusPill status={request.status} fallback={view.status} />
          <span className="text-xs text-stone-500">Tutoring request{view.created ? ` · posted ${view.created}` : ''}</span>
        </div>
        <h1 className="mt-3 break-words text-2xl font-semibold leading-tight text-stone-900">{formatOpportunityTitle(request.title)}</h1>
        <Facts request={request} view={view} />
        <h2 className="mt-6 text-sm font-semibold uppercase tracking-wide text-stone-500">Description</h2>
        <p className="mt-2 whitespace-pre-wrap break-words text-[15px] leading-relaxed text-stone-800">{request.description || 'No description provided.'}</p>
        {request.tutorRequirements && <><h2 className="mt-5 text-sm font-semibold uppercase tracking-wide text-stone-500">Tutor requirements</h2><p className="mt-2 whitespace-pre-wrap break-words text-[15px] leading-relaxed text-stone-800">{request.tutorRequirements}</p></>}
      </div>
      {owner && <OwnerOffers opportunity={request} />}
      {!owner && tutorMode && (offer ? <MyOffer offer={offer} learnerUserId={request.learnerUserId} />
        : myOffers.isPending ? <p role="status" className={`text-sm text-stone-500 ${SECTION}`}>Checking your offers…</p>
          : myOffers.isError ? <p role="alert" className={`text-sm text-red-700 ${SECTION}`}>{getMarketplaceLoadErrorMessage(myOffers.error, 'offers')}</p>
            : request.status === MARKETPLACE_STATUS.OPEN ? <SendOffer opportunityId={request.id} />
              : <p className={`text-sm text-stone-600 ${SECTION}`}>This request is no longer open for offers.</p>)}
    </>
    right = owner ? <OwnerJourney request={request} view={view} />
      : tutorMode && offer ? <Journey request={request} view={view} matched={offer.status === MARKETPLACE_OFFER_STATUS.ACCEPTED} tutorOffer={offer} />
        : null
  }
  return (
    <HomeLayout header={header} left={<ProfileSidebar user={account.user} />} right={right} center={
      <Card as="article" padding="flush" className="overflow-hidden p-0">
        <div className="px-5 pb-3 pt-5 sm:px-6">{backLink}</div>
        {content}
      </Card>
    } />
  )
}
