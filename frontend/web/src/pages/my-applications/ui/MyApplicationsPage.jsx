import { useMemo } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { getApplications, getApplicationSummary, getRecommendedOpportunities, sortApplicationsBySentTime, useOffers, withdrawOffer } from '@/entities/opportunity'
import { useFeedPosts } from '@/features/feed'
import { OpportunityCardBody } from '@/entities/opportunity'
import { OfferSummary, OpportunityPrimaryAction } from '@/features/send-offer'
import { OFFER_STATUS } from '@/shared/constants'
import { ROUTES } from '@/shared/config'
import { Card, Chip, PageHeaderCard, PostHeader } from '@/shared/ui'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import { RecommendedOpportunities } from '@/widgets/home-sidebar/ui/RecommendedOpportunities'
import logoSrc from '@/shared/assets/logo.png'
import { getCurrentUser } from '@/entities/user'

const STATUS_TABS = [
  { id: 'all', label: 'All' },
  { id: OFFER_STATUS.PENDING, label: 'Pending' },
  { id: OFFER_STATUS.ACCEPTED, label: 'Accepted' },
  { id: OFFER_STATUS.REJECTED, label: 'Not selected' },
]

function ApplicationCard({ post, application, onOpen, onWithdraw, onMessage }) {
  return (
    <Card as="article" padding="flush">
      <PostHeader variant="list" author={post.author} />
      <OpportunityCardBody
        variant="application"
        density="compact"
        opportunity={post.request}
        offer={application}
        applications={[application]}
        onOpen={onOpen}
        canApply
        renderAction={action => <OpportunityPrimaryAction action={action} onWithdraw={onWithdraw} onMessage={onMessage} />}
      />
      <OfferSummary offer={application} />
    </Card>
  )
}

function ApplicationSummary({ summary }) {
  const acceptedPercent = Math.round(summary.acceptedShare * 100)
  return (
    <Card padding="compact">
      <h2 className="text-lg font-semibold text-stone-900">Application summary</h2>
      <dl className="mt-4 grid grid-cols-2 gap-3 text-sm">
        <div><dt className="text-stone-500">All</dt><dd className="font-semibold">{summary.totals.all}</dd></div>
        <div><dt className="text-stone-500">Pending</dt><dd className="font-semibold">{summary.totals[OFFER_STATUS.PENDING]}</dd></div>
        <div><dt className="text-stone-500">Accepted</dt><dd className="font-semibold">{summary.totals[OFFER_STATUS.ACCEPTED]}</dd></div>
        <div><dt className="text-stone-500">Not selected</dt><dd className="font-semibold">{summary.totals[OFFER_STATUS.REJECTED]}</dd></div>
      </dl>
      <p className="mt-4 text-sm text-stone-600">{acceptedPercent}% of your offers were accepted</p>
    </Card>
  )
}

export function MyApplicationsPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const [searchParams, setSearchParams] = useSearchParams()
  const applications = useOffers(getApplications())
  const posts = useFeedPosts()
  const user = useMemo(() => getCurrentUser(), [])
  const summary = getApplicationSummary(applications)
  const activeStatus = searchParams.get('status') ?? 'all'
  const sortedApplications = sortApplicationsBySentTime(applications)
  const items = sortedApplications
    .filter(application => activeStatus === 'all' || application.status === activeStatus)
    .map(application => ({ application, post: posts.find(item => item.request?.id === application.opportunityId) }))
    .filter(item => item.post)
  const recommendations = getRecommendedOpportunities(posts, applications)
  const setStatus = status => {
    const next = new URLSearchParams(searchParams)
    if (status === 'all') next.delete('status')
    else next.set('status', status)
    setSearchParams(next, { replace: true })
  }
  const openDetail = opportunityId => navigate(ROUTES.opportunityDetail(opportunityId), { state: { applicationsReturnTo: location.pathname + location.search } })

  return <HomeLayout
    header={<AppHeader logoSrc={logoSrc} activeId={undefined} userInitials={user.initials} />}
    left={<ProfileSidebar user={user} applications={applications} applicationsActive />}
    center={<section className="space-y-4">
      <PageHeaderCard title="My Applications" subtitle="Track the offers you sent to learners and parents">
        <div className="flex flex-wrap gap-2" role="tablist" aria-label="Application status">
        {STATUS_TABS.map(tab => {
          const count = tab.id === 'all' ? applications.length : applications.filter(application => application.status === tab.id).length
          const selected = activeStatus === tab.id
          return <Chip key={tab.id} size="sm" tone="application" selected={selected} showSelectedIcon={false} onClick={() => setStatus(tab.id)} role="tab" aria-selected={selected}>{tab.label} ({count})</Chip>
        })}
        </div>
      </PageHeaderCard>
      {!items.length ? <Card className="py-12 text-center"><h2 className="text-lg font-semibold">No applications</h2><p className="mt-2 text-sm text-stone-500">There are no applications in this tab.</p></Card> : items.map(({ application, post }) => (
        <ApplicationCard key={application.id} post={post} application={application} onOpen={() => openDetail(application.opportunityId)} onWithdraw={() => withdrawOffer(application.opportunityId)} onMessage={() => navigate(ROUTES.messaging)} />
      ))}
    </section>}
    right={<div className="space-y-4"><ApplicationSummary summary={summary} /><RecommendedOpportunities opportunities={recommendations} applications={applications} onApply={opportunity => openDetail(opportunity.id)} /></div>}
  />
}
