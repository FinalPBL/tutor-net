import { ApplicationOverview } from '@/widgets/profile-sidebar/ui/ApplicationOverview'
import { RequestHeading, RequestMetadata, RequestFooter } from '@/entities/opportunity'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { usePageScrollRestoration } from '@/shared/model'
import { handleTabKeyDown } from '@/shared/utils/tabKeyboard'
import { useId, useMemo } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { describeRequest, formatCreated, getMarketplaceLoadErrorMessage, LearningRelationshipsCard, MARKETPLACE_OFFER_STATUS, partnerAnchor, useMyOffers, useOpportunity } from '@/entities/opportunity'
import { useSkillLookup } from '@/entities/skill'
import { ROUTES } from '@/shared/config'
import { APPLICATION_TOKENS, Card, Chip, PageHeaderCard, PillButton } from '@/shared/ui'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logoSrc from '@/shared/assets/logo.png'
import { getCurrentUser } from '@/entities/user'
import './myApplications.css'

const EMPTY = []

const STATUS_TABS = [
  { id: 'all', label: 'All' },
  { id: MARKETPLACE_OFFER_STATUS.PENDING, label: 'Pending' },
  { id: MARKETPLACE_OFFER_STATUS.ACCEPTED, label: 'Matched' },
  { id: MARKETPLACE_OFFER_STATUS.REJECTED, label: 'Closed' },
]
const byNewest = (a, b) => String(b.createdAt ?? '').localeCompare(String(a.createdAt ?? ''))

// One of the tutor's offers (GET /offers/mine) with its request (GET /opportunities/{id}, cached).
function ApplicationCard({ offer, lookup, onOpen }) {
  const request = useOpportunity(offer.opportunityId)
  const view = request.data ? describeRequest(request.data, lookup) : null
  return (
    <Card as="article" padding="compact" className="min-w-0">
      <div data-offer-id={offer.id} className="min-w-0">
        <RequestHeading view={view} status={request.data?.status} onOpen={view ? onOpen : undefined}
          title={request.isPending ? <span className="text-stone-500">Loading request…</span> : request.isError ? <span className="text-sm font-normal text-red-700" role="alert">{getMarketplaceLoadErrorMessage(request.error)}</span> : request.data.title}
          offerStatus={offer.status} />
        {view && <RequestMetadata view={view} />}
        {offer.message && <p className="mt-3 whitespace-pre-wrap [overflow-wrap:anywhere] rounded-lg bg-stone-50 p-3 text-sm text-stone-700">{offer.message}</p>}
        <RequestFooter view={view}>
          <p className="text-xs text-stone-500">Sent {formatCreated(offer.createdAt) ?? ''}</p>
          <div className="flex flex-wrap gap-2">
            {offer.status === MARKETPLACE_OFFER_STATUS.ACCEPTED && (
              <Link to={{ pathname: ROUTES.myTeaching, hash: request.data?.learnerUserId ? partnerAnchor(request.data.learnerUserId) : '' }}
                className={getPillButtonClassName({ variant: 'solid' })}>Go to My Teaching</Link>
            )}
            <PillButton onClick={onOpen}>View request</PillButton>
          </div>
        </RequestFooter>
      </div>
    </Card>
  )
}

// My Applications (TUTOR): the tutor's own offers from the Marketplace. There is no withdraw
// endpoint and no rate on an offer (BE-024), so neither is offered.
export function MyApplicationsPage() {
  const tabsId = useId()
  const navigate = useNavigate()
  const location = useLocation()
  const listKey = location.pathname + location.search
  usePageScrollRestoration(listKey)
  const [searchParams, setSearchParams] = useSearchParams()
  const offers = useMyOffers()
  const lookup = useSkillLookup()
  const applications = useMemo(() => [...(offers.data ?? EMPTY)].sort(byNewest), [offers.data])
  const user = useMemo(() => getCurrentUser(), [])
  const activeStatus = searchParams.get('status') ?? 'all'
  const items = applications.filter(offer => activeStatus === 'all' || offer.status === activeStatus)
  const setStatus = status => {
    const next = new URLSearchParams(searchParams)
    if (status === 'all') next.delete('status')
    else next.set('status', status)
    setSearchParams(next, { replace: true })
  }
  const openDetail = opportunityId => navigate(ROUTES.opportunityDetail(opportunityId), { state: { origin: 'applications' } })

  const right = <div className="space-y-4">{offers.isSuccess && <ApplicationOverview applications={applications} />}<LearningRelationshipsCard role="tutor" /></div>
  let panel
  if (offers.isPending) panel = <Card className="py-12 text-center" role="status"><p className="text-sm text-stone-500">Loading your applications…</p></Card>
  else if (offers.isError) panel = <Card className="py-12 text-center"><h2 className="text-lg font-semibold" role="alert">Couldn’t load your applications</h2><p className="mt-2 text-sm text-stone-500">{getMarketplaceLoadErrorMessage(offers.error, 'applications')}</p><div className="mt-4"><PillButton variant="solid" onClick={() => offers.refetch()} disabled={offers.isFetching}>{offers.isFetching ? 'Retrying…' : 'Try again'}</PillButton></div></Card>
  else if (!items.length) panel = <Card className="py-12 text-center"><h2 className="text-lg font-semibold">No applications</h2><p className="mt-2 text-sm text-stone-500">{applications.length ? 'There are no applications in this tab.' : 'Offers you send on tutoring requests appear here.'}</p></Card>
  else panel = items.map(offer => <ApplicationCard key={offer.id} offer={offer} lookup={lookup} onOpen={() => openDetail(offer.opportunityId)} />)

  return <div className="my-applications-layout"><HomeLayout
    header={<AppHeader logoSrc={logoSrc} activeId={undefined} userInitials={user.initials} />}
    left={<ProfileSidebar user={user} applicationsActive />}
    center={<section data-scroll-region="center" aria-label="My Applications" className="my-applications-list page-stack">
      <PageHeaderCard title="My Applications" subtitle="Track your offers to learners and parents." />
      <div data-testid="my-applications-sticky-header" className={APPLICATION_TOKENS.tabBar} role="tablist" aria-label="Application status" onKeyDown={handleTabKeyDown}>
        {STATUS_TABS.map(tab => {
          const count = tab.id === 'all' ? applications.length : applications.filter(application => application.status === tab.id).length
          const selected = activeStatus === tab.id
          return <Chip key={tab.id} size="sm" tone="application" selected={selected} showSelectedIcon={false} onClick={() => setStatus(tab.id)} role="tab" id={`${tabsId}-${tab.id}`} aria-controls={`${tabsId}-panel`} tabIndex={selected || (!STATUS_TABS.some(item => item.id === activeStatus) && tab.id === 'all') ? 0 : -1} aria-selected={selected}>{tab.label} ({count})</Chip>
        })}
      </div>
      <div id={`${tabsId}-panel`} role="tabpanel" aria-labelledby={STATUS_TABS.some(tab => tab.id === activeStatus) ? `${tabsId}-${activeStatus}` : `${tabsId}-all`} tabIndex={0} className="page-stack focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">
      {panel}
      </div>
    </section>}
    right={right}
  /></div>
}
