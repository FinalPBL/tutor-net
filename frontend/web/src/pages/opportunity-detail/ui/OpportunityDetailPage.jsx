import { useRef } from 'react'
import { Link, useLoaderData, useLocation, useNavigate } from 'react-router-dom'
import { OfferStatusBlock, SendOfferForm, OpportunityPrimaryAction } from '@/features/send-offer'
import { OpportunityCardBody, getApplicantCount, getApplication, getApplications, getOpportunityViewState, useOffers, withdrawOffer } from '@/entities/opportunity'
import { getCurrentUser } from '@/entities/user'
import { OPPORTUNITY_STATUS, ROLES } from '@/shared/constants'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileMatchCard } from '@/pages/opportunity-detail/ui/ProfileMatchCard'
import { getRequestsLocation } from '@/features/opportunity-filter'
import { Card, PostHeader } from '@/shared/ui'
import { usePageScrollRestoration } from '@/shared/model'
import { ROUTES } from '@/shared/config'

export function OpportunityDetailPage() {
  const offerFormRef = useRef(null)
  const post = useLoaderData()
  const location = useLocation()
  const returnTo = getRequestsLocation(location.search)
  const origin = location.state?.origin ?? (location.state?.applicationsReturnTo ? 'applications' : location.state?.requestsReturnTo ? 'requests' : 'home')
  const backTarget = origin === 'applications'
    ? (location.state.applicationsReturnTo ?? ROUTES.myApplications)
    : origin === 'requests'
      ? (location.state.requestsReturnTo ?? returnTo)
      : ROUTES.home
  const backLabel = origin === 'applications' ? 'Back to applications' : origin === 'requests' ? 'Back to requests' : 'Back to home'
  usePageScrollRestoration(location.pathname + location.search)
  const navigate = useNavigate()
  const applications = useOffers(getApplications())
  const user = getCurrentUser()

  if (!post) return <Card className="mx-auto mt-10 max-w-lg text-center"><h1 className="text-lg font-semibold">Request not found</h1><Link to={returnTo} className="mt-3 inline-block text-sm font-medium text-primary hover:underline">Back to Find Requests</Link></Card>

  const request = post.request
  const offer = getApplication(request.id, applications)
  const viewState = getOpportunityViewState(request, offer)
  const canApply = user.roles.includes(ROLES.TUTOR)
  const authorParts = post.author.subtitle.split(' · ')
  const postedTime = authorParts.at(-1)
  const profileMatch = <ProfileMatchCard opportunity={request} tutorProfile={user} />
  const header = <AppHeader logoSrc={logoSrc} activeId={origin === 'requests' ? NAV_IDS.REQUESTS : undefined} userInitials={user.initials} />

  return (
    <HomeLayout
      header={header}
      left={profileMatch}
      mobileLeft={profileMatch}
      center={
        <Card as="article" className="p-0">
          <div className="p-5">
            <button type="button" onClick={() => navigate(backTarget)} className="text-sm font-medium text-primary hover:underline">← {backLabel}</button>
          </div>
          <PostHeader variant="list" author={post.author} />
          <div className="mx-4 mb-4">
            <OpportunityCardBody opportunity={request} offer={offer} applications={applications}
              headingAs="h1" canApply={canApply}
              renderAction={action => <OpportunityPrimaryAction action={action}
                onApply={() => offerFormRef.current?.scrollIntoView({ behavior: 'smooth', block: 'center' })}
                onWithdraw={() => withdrawOffer(request.id)} onMessage={() => navigate(ROUTES.messaging)} />} />
          </div>
          {canApply && !offer && request.status === OPPORTUNITY_STATUS.OPEN && <div ref={offerFormRef} className="border-t border-stone-200 p-5"><h2 className="mb-4 text-lg font-semibold">Send an offer</h2><SendOfferForm opportunity={request} onSubmitted={() => {}} /></div>}
          {request.description && <p className="px-5 py-4 text-sm leading-relaxed text-stone-700">{request.description}</p>}
          <OfferStatusBlock showBadge={false} showAction={false} viewState={viewState} offer={offer} onWithdraw={() => withdrawOffer(request.id)} onMessage={() => navigate(ROUTES.messaging)} />
        </Card>
      }
      right={<Card padding="compact">
        <h2 className="text-lg font-semibold text-stone-900">Request stats</h2>
        <dl className="mt-4 grid grid-cols-2 gap-2 text-center text-xs">
          <div><dt className="text-stone-500">Applicants</dt><dd className="mt-1 font-semibold">{getApplicantCount(request, applications)}</dd></div>
          <div><dt className="text-stone-500">Posted</dt><dd className="mt-1 font-semibold">{postedTime}</dd></div>
        </dl>
      </Card>}
    />
  )
}
