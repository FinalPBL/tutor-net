import { useAccountMode } from '@/features/account-mode/model/accountMode'
import './opportunityDetail.css'
import { openOpportunityConversation } from '@/entities/conversation'
import { NETWORK_PEOPLE } from '@/entities/user'
import { getMessagingView, rememberMessagingView } from '@/pages/messaging/model/messagingViewState'
import { useRef } from 'react'
import { Link, useLoaderData, useLocation, useNavigate } from 'react-router-dom'
import { OfferStatusBlock, SendOfferForm, OpportunityPrimaryAction, focusOfferForm } from '@/features/send-offer'
import { OpportunityCardBody, getApplicantCount, getApplication, getAcceptedOffer, getApplications, getOpportunityViewState, useOffers, useSavedOpportunity, withdrawOffer } from '@/entities/opportunity'
import { OFFER_STATUS, OPPORTUNITY_STATUS, ROLES } from '@/shared/constants'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { AcceptedApplicationSummary } from './AcceptedApplicationSummary'
import { ProfileMatchCard } from '@/pages/opportunity-detail/ui/ProfileMatchCard'
import { getRequestsLocation } from '@/features/opportunity-filter'
import { APPLICATION_TOKENS, ArrowLeftIcon, Card, PostHeader } from '@/shared/ui'
import { usePageScrollRestoration } from '@/shared/model'
import { ROUTES } from '@/shared/config'

function RemoteOpportunityDetail({ opportunity }) {
  const details = [
    ['Subject', opportunity.subjectId],
    ['Grade', opportunity.gradeId],
    ['Teaching mode', opportunity.teachingMode],
    ['Province', opportunity.province],
    ['District', opportunity.district],
    ['Online platform', opportunity.onlinePlatform],
    ['Sessions per week', opportunity.sessionsPerWeek],
    ['Fee', opportunity.feeAmount != null ? `${opportunity.feeAmount} ${opportunity.feeUnit ?? ''}`.trim() : undefined],
    ['Expected start', opportunity.expectedStartDate],
    ['Status', opportunity.status],
  ].filter(([, value]) => value != null && value !== '')

  return <Card as="article" className="mx-auto mt-6 max-w-3xl">
    <Link to={ROUTES.home} className="text-sm font-medium text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">← Back to home</Link>
    <p className="mt-5 text-xs font-semibold uppercase tracking-wide text-stone-500">Tutoring opportunity</p>
    <h1 className="mt-2 text-2xl font-semibold text-stone-900">{opportunity.title}</h1>
    {opportunity.description && <p className="mt-4 whitespace-pre-wrap text-sm leading-relaxed text-stone-700">{opportunity.description}</p>}
    {details.length > 0 && <dl className="mt-6 grid gap-3 border-t border-stone-200 pt-5 sm:grid-cols-2">
      {details.map(([label, value]) => <div key={label}><dt className="text-xs uppercase tracking-wide text-stone-500">{label}</dt><dd className="mt-1 text-sm text-stone-800">{value}</dd></div>)}
    </dl>}
  </Card>
}

export function OpportunityDetailPage() {
  const offerFormRef = useRef(null)
  const post = useLoaderData()
  const location = useLocation()
  const returnTo = getRequestsLocation(location.search)
  const requestedOrigin = location.state?.origin ?? (location.state?.applicationsReturnTo ? 'applications' : 'requests')
  const origin = ['notifications', 'messaging', 'requests', 'my-requests', 'applications', 'home'].includes(requestedOrigin) ? requestedOrigin : 'requests'
  // Accept only the expected local list route; query values never become destinations.
  const requestsReturnTo = location.state?.requestsReturnTo
  const safeRequestsTarget = typeof requestsReturnTo === 'string' &&
    (requestsReturnTo === ROUTES.findRequests || requestsReturnTo.startsWith(ROUTES.findRequests + '?'))
    ? getRequestsLocation(requestsReturnTo.slice(ROUTES.findRequests.length))
    : returnTo
  const applicationsReturnTo = location.state?.applicationsReturnTo
  const safeApplicationsTarget = typeof applicationsReturnTo === 'string' &&
    (applicationsReturnTo === ROUTES.myApplications || applicationsReturnTo.startsWith(ROUTES.myApplications + '?'))
    ? ROUTES.myApplications + (applicationsReturnTo.includes('?') ? '?' + new URLSearchParams(applicationsReturnTo.split('?').slice(1).join('?')).toString() : '')
    : ROUTES.myApplications
  const backTarget = {
    notifications: ROUTES.notifications,
    messaging: ROUTES.messaging,
    applications: safeApplicationsTarget,
    requests: safeRequestsTarget,
    'my-requests': ROUTES.myRequests,
    home: ROUTES.home,
  }[origin]
  const backLabel = {
    notifications: 'Back to notifications',
    messaging: 'Back to messaging',
    applications: 'Back to applications',
    requests: 'Back to requests',
    'my-requests': 'Back to My Requests',
    home: 'Back to home',
  }[origin]
  usePageScrollRestoration(location.pathname + location.search)
  const navigate = useNavigate()
  function message(post) {
    const id = openOpportunityConversation(post, NETWORK_PEOPLE)
    if (!id) return
    rememberMessagingView({ ...getMessagingView(), activeId: id, folder: 'focused', search: '' })
    navigate(ROUTES.messaging)
  }
  const applications = useOffers(getApplications())
  const [saved, toggleSaved] = useSavedOpportunity(post?.request?.id)
  const account = useAccountMode()
  const user = account.user

  if (!post) return <Card className="mx-auto mt-10 max-w-lg text-center"><h1 className="text-lg font-semibold">Request not found</h1><Link to={returnTo} className="mt-3 inline-block text-sm font-medium text-primary hover:underline">Back to Find Requests</Link></Card>
  if (post.source === 'remote') return <RemoteOpportunityDetail opportunity={post.opportunity} />

  const request = post.request
  const offer = getApplication(request.id, applications)
  const viewState = getOpportunityViewState(request, offer)
  const accepted = offer?.status === OFFER_STATUS.ACCEPTED
  const canApply = account.mode === ROLES.TUTOR && request.createdBy !== user.id
  const authorParts = post.author.subtitle.split(' · ')
  const postedTime = authorParts.at(-1)
  const profileMatch = <ProfileMatchCard opportunity={request} tutorProfile={user} compact={accepted} />
  const header = <AppHeader logoSrc={logoSrc} activeId={origin === 'requests' ? NAV_IDS.REQUESTS : origin === 'my-requests' ? NAV_IDS.MY_REQUESTS : undefined} userInitials={user.initials} />
  const stats = <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}><Card padding="compact">
    <h2 className="text-lg font-semibold text-stone-900">Request stats</h2>
    <dl className="mt-4 grid grid-cols-2 gap-2 text-center text-xs">
      <div><dt className="text-stone-500">Applicants (total)</dt><dd className="mt-1 font-semibold">{getApplicantCount(request, applications)}</dd></div>
      <div><dt className="text-stone-500">Posted</dt><dd className="mt-1 font-semibold">{postedTime}</dd></div>
    </dl>
  </Card></div>

  return (
    <div className={accepted ? 'accepted-request-detail' : undefined}>
    <HomeLayout
      header={header}
      left={accepted ? <div className="hidden min-[768px]:block">{profileMatch}</div> : profileMatch}
      mobileLeft={accepted ? null : profileMatch}
      center={
        <Card as="article" padding={accepted ? 'flush' : 'default'} className="p-0">
          <div className="p-5">
            <button type="button" onClick={() => navigate(backTarget, origin === 'messaging' ? { state: { conversationId: location.state?.conversationId } } : undefined)} className="inline-flex items-center gap-1 text-sm font-medium text-primary hover:underline focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary"><ArrowLeftIcon size="small" />{backLabel}</button>
          </div>
          {accepted ? <AcceptedApplicationSummary request={request} offer={offer} applicantCount={getApplicantCount(request, applications)} postedTime={postedTime} onMessage={() => message(post)}
            parent={<PostHeader variant="list" author={post.author} saved={saved} onToggleSaved={toggleSaved} />} /> : <>
          <PostHeader variant="list" author={post.author} saved={saved} onToggleSaved={toggleSaved} />
          <div className="px-4 pb-4 lg:hidden">{stats}</div>
          <div className="mx-4 mb-4">
            <OpportunityCardBody opportunity={request} offer={offer} applications={applications}
              headingAs="h1" canApply={canApply}
              renderAction={action => <OpportunityPrimaryAction action={action}
                onApply={() => focusOfferForm(offerFormRef.current)}
                onWithdraw={() => withdrawOffer(request.id)} onMessage={() => message(post)} />} />
          </div>
          {canApply && !offer && request.status === OPPORTUNITY_STATUS.OPEN && <div ref={offerFormRef} className="border-t border-stone-200 p-5"><h2 className="mb-4 text-lg font-semibold">Send an offer</h2><SendOfferForm opportunity={request} onSubmitted={() => {}} /></div>}
          {request.description && <p className="px-5 py-4 text-sm leading-relaxed text-stone-700">{request.description}</p>}
          <OfferStatusBlock showRate={!getAcceptedOffer(request.id, applications)} showBadge={false} showAction={false} viewState={viewState} offer={offer} onWithdraw={() => withdrawOffer(request.id)} onMessage={() => message(post)} />
          </>}
          {accepted && <div className="border-t border-stone-200 p-4 min-[768px]:hidden">{profileMatch}</div>}
        </Card>
      }
      right={accepted ? null : <div className="hidden lg:block">{stats}</div>}
    />
    </div>
  )
}
