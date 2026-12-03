import { handleTabKeyDown } from '@/shared/utils/tabKeyboard'
import { useId, useLayoutEffect, useMemo, useRef } from 'react'
import { Link, useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { describeRequest, formatCreated, getApplicationSummary, getMarketplaceLoadErrorMessage, LearningRelationshipsCard, MARKETPLACE_OFFER_STATUS, partnerAnchor, useMyOffers, useOpportunity } from '@/entities/opportunity'
import { useSkillLookup } from '@/entities/skill'
import { ROUTES } from '@/shared/config'
import { Card, Chip, OfferStatusBadge, PillButton } from '@/shared/ui'
import { formatOpportunityTitle } from '@/shared/utils'
import { AppHeader } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import logoSrc from '@/shared/assets/logo.png'
import { getCurrentUser } from '@/entities/user'
import './myApplications.css'

const listPositions = new Map()
const EMPTY = []

const STATUS_TABS = [
  { id: 'all', label: 'All' },
  { id: MARKETPLACE_OFFER_STATUS.PENDING, label: 'Pending' },
  { id: MARKETPLACE_OFFER_STATUS.ACCEPTED, label: 'Accepted' },
  { id: MARKETPLACE_OFFER_STATUS.REJECTED, label: 'Not selected' },
]
const byNewest = (a, b) => String(b.createdAt ?? '').localeCompare(String(a.createdAt ?? ''))

// One of the tutor's offers (GET /offers/mine) with its request (GET /opportunities/{id}, cached).
function ApplicationCard({ offer, lookup, onOpen }) {
  const request = useOpportunity(offer.opportunityId)
  const view = request.data ? describeRequest(request.data, lookup) : null
  return (
    <Card as="article" padding="compact" className="min-w-0">
      <div data-offer-id={offer.id} className="min-w-0">
        <div className="flex items-center justify-between gap-3">
          <p className="text-xs uppercase tracking-wide text-stone-500">Tutoring request{view ? ` · ${view.status}` : ''}</p>
          <OfferStatusBadge status={offer.status} />
        </div>
        <h2 className="mt-2 break-words text-lg font-semibold text-stone-900">
          {request.isPending ? <span className="text-stone-500">Loading request…</span>
            : request.isError ? <span className="text-sm font-normal text-red-700" role="alert">{getMarketplaceLoadErrorMessage(request.error)}</span>
              : <button type="button" onClick={onOpen} className="text-left hover:text-primary">{formatOpportunityTitle(request.data.title)}</button>}
        </h2>
        {view && <dl className="mt-3 grid gap-x-6 gap-y-2 text-sm sm:grid-cols-2">
          {[['Subject', view.subject.label], ['Grade', view.grade.label], ['Teaching mode', view.mode], ['Location', view.location]].map(([label, value]) => (
            <div key={label} className="flex min-w-0 justify-between gap-4 sm:block"><dt className="shrink-0 text-stone-500">{label}</dt><dd className="min-w-0 break-words text-right text-stone-800 sm:mt-0.5 sm:text-left">{value ?? 'Not specified'}</dd></div>
          ))}
        </dl>}
        {offer.message && <p className="mt-3 whitespace-pre-wrap break-words rounded-lg bg-stone-50 p-3 text-sm text-stone-700">{offer.message}</p>}
        <div className="mt-3 flex flex-wrap items-center justify-between gap-2">
          <p className="text-xs text-stone-500">Sent {formatCreated(offer.createdAt) ?? ''}</p>
          <div className="flex flex-wrap gap-2">
            {offer.status === MARKETPLACE_OFFER_STATUS.ACCEPTED && (
              <Link to={{ pathname: ROUTES.myTeaching, hash: request.data?.learnerUserId ? partnerAnchor(request.data.learnerUserId) : '' }}
                className="inline-flex items-center rounded-full bg-primary px-3 py-1 text-sm font-semibold text-white hover:bg-primary-dark">Go to My Teaching</Link>
            )}
            <PillButton onClick={onOpen}>View request</PillButton>
          </div>
        </div>
      </div>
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
        <div><dt className="text-stone-500">Pending</dt><dd className="font-semibold">{summary.totals[MARKETPLACE_OFFER_STATUS.PENDING]}</dd></div>
        <div><dt className="text-stone-500">Accepted</dt><dd className="font-semibold">{summary.totals[MARKETPLACE_OFFER_STATUS.ACCEPTED]}</dd></div>
        <div><dt className="text-stone-500">Not selected</dt><dd className="font-semibold">{summary.totals[MARKETPLACE_OFFER_STATUS.REJECTED]}</dd></div>
      </dl>
      <p className="mt-4 text-sm text-stone-600">{acceptedPercent}% of your offers were accepted</p>
    </Card>
  )
}

// My Applications (TUTOR): the tutor's own offers from the Marketplace. There is no withdraw
// endpoint and no rate on an offer (BE-024), so neither is offered.
export function MyApplicationsPage() {
  const tabsId = useId()
  const navigate = useNavigate()
  const location = useLocation()
  const listRef = useRef(null)
  const listKey = location.pathname + location.search
  useLayoutEffect(() => {
    const list = listRef.current
    list.scrollTop = listPositions.get(listKey) ?? 0
    return () => { listPositions.set(listKey, list.scrollTop) }
  }, [listKey])
  const [searchParams, setSearchParams] = useSearchParams()
  const offers = useMyOffers()
  const lookup = useSkillLookup()
  const applications = useMemo(() => [...(offers.data ?? EMPTY)].sort(byNewest), [offers.data])
  const user = useMemo(() => getCurrentUser(), [])
  const summary = getApplicationSummary(applications)
  const activeStatus = searchParams.get('status') ?? 'all'
  const items = applications.filter(offer => activeStatus === 'all' || offer.status === activeStatus)
  const setStatus = status => {
    const next = new URLSearchParams(searchParams)
    if (status === 'all') next.delete('status')
    else next.set('status', status)
    setSearchParams(next, { replace: true })
  }
  const openDetail = opportunityId => navigate(ROUTES.opportunityDetail(opportunityId), { state: { origin: 'applications' } })

  const right = <div className="space-y-4">{offers.isSuccess && <ApplicationSummary summary={summary} />}<LearningRelationshipsCard role="tutor" /></div>
  let panel
  if (offers.isPending) panel = <Card className="py-12 text-center" role="status"><p className="text-sm text-stone-500">Loading your applications…</p></Card>
  else if (offers.isError) panel = <Card className="py-12 text-center"><h2 className="text-lg font-semibold" role="alert">Couldn’t load your applications</h2><p className="mt-2 text-sm text-stone-500">{getMarketplaceLoadErrorMessage(offers.error, 'applications')}</p><div className="mt-4"><PillButton variant="solid" onClick={() => offers.refetch()} disabled={offers.isFetching}>{offers.isFetching ? 'Retrying…' : 'Try again'}</PillButton></div></Card>
  else if (!items.length) panel = <Card className="py-12 text-center"><h2 className="text-lg font-semibold">No applications</h2><p className="mt-2 text-sm text-stone-500">{applications.length ? 'There are no applications in this tab.' : 'Offers you send on tutoring requests appear here.'}</p></Card>
  else panel = items.map(offer => <ApplicationCard key={offer.id} offer={offer} lookup={lookup} onOpen={() => openDetail(offer.opportunityId)} />)

  return <div className="my-applications-layout"><HomeLayout
    variant="workspace"
    header={<AppHeader logoSrc={logoSrc} activeId={undefined} userInitials={user.initials} />}
    left={<ProfileSidebar user={user} applications={applications} applicationsActive />}
    center={<section className="my-applications-workspace">
      <div ref={listRef} data-scroll-region="center" className="my-applications-list">
      <Card padding="compact" className="my-applications-heading">
        <h1 className="text-lg font-semibold leading-snug text-stone-900">My Applications</h1>
        <p className="mt-1 text-xs leading-relaxed text-stone-500">Track your offers to learners and parents.</p>
      </Card>
      <div data-testid="my-applications-sticky-header" className="my-applications-toolbar">
        <div className="flex flex-wrap gap-2" role="tablist" aria-label="Application status" onKeyDown={handleTabKeyDown}>
        {STATUS_TABS.map(tab => {
          const count = tab.id === 'all' ? applications.length : applications.filter(application => application.status === tab.id).length
          const selected = activeStatus === tab.id
          return <Chip key={tab.id} size="sm" tone="application" selected={selected} showSelectedIcon={false} onClick={() => setStatus(tab.id)} role="tab" id={`${tabsId}-${tab.id}`} aria-controls={`${tabsId}-panel`} tabIndex={selected || (!STATUS_TABS.some(item => item.id === activeStatus) && tab.id === 'all') ? 0 : -1} aria-selected={selected}>{tab.label} ({count})</Chip>
        })}
        </div>
      </div>
      <div id={`${tabsId}-panel`} role="tabpanel" aria-labelledby={STATUS_TABS.some(tab => tab.id === activeStatus) ? `${tabsId}-${activeStatus}` : `${tabsId}-all`} tabIndex={0} className="space-y-4 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">
      {panel}
      <div className="hidden min-[768px]:block min-[1024px]:hidden">{right}</div>
      </div>
      </div>
    </section>}
    right={right}
  /></div>
}
