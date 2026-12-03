import { useMemo, useState } from 'react'
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { filterOpportunities, getActiveFilterCount, useOpportunityFilters, OpportunityFilters, getRequestDetailLocation, getRequestsLocation, REQUESTS_QUERY, REQUESTS_PAGE_SIZE, SUBJECT_OPTIONS } from '@/features/opportunity-filter'
import { describeRequest, getMarketplaceLoadErrorMessage, matchesSearch, toFilterableRequest, toServerFilters, useMyOffers, useOpenOpportunities } from '@/entities/opportunity'
import { useSkillLookup } from '@/entities/skill'
import { useSessionUserId } from '@/entities/profile'
import { GRADES } from '@/shared/constants'
import { usePageScrollRestoration } from '@/shared/model'
import { Card, PillButton, RequestSkeleton, SearchIcon } from '@/shared/ui'
import logoSrc from '@/shared/assets/logo.png'
import { pluralize } from '@/shared/utils'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { HOME_LAYOUT_TOKENS } from '@/widgets/home-layout/layoutTokens'
import { MarketplaceRequestCard } from '@/widgets/opportunity-card'
import { ApplicationsSummaryCard } from '@/widgets/profile-sidebar/ui/ApplicationsSummaryCard'
import { ActiveFilterChips } from '@/pages/find-requests/ui/ActiveFilterChips'
import './findRequests.css'

const EMPTY = []
// The Marketplace list has no price, so budget filters cannot apply (BE-024); it returns OPEN
// requests only, so "Include closed" has nothing to show.
const UNAVAILABLE_SECTIONS = Object.freeze({ budget: 'Budget filters aren’t available yet: requests don’t include a budget range.' })
const HIDDEN_VISIBILITY = Object.freeze(['includeClosed'])
const withoutBudget = filters => ({ ...filters, budgetMin: '', budgetMax: '', budgetPreset: '' })

function StateCard({ title, text, action, role }) {
  return (
    <Card className="flex flex-col items-center px-6 py-12 text-center">
      <span className="mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-primary/10 text-primary"><SearchIcon className="h-6 w-6" /></span>
      <h2 className="text-base font-semibold text-stone-900" role={role}>{title}</h2>
      <p className="mt-2 max-w-sm text-sm leading-relaxed text-stone-500">{text}</p>
      {action && <div className="mt-4">{action}</div>}
    </Card>
  )
}

// Find Requests (TUTOR): OPEN Marketplace requests (GET /api/v1/opportunities, newest first) with
// the tutor's own offers (GET /api/v1/offers/mine). A single subject and/or a single grade filter on
// the server (feat/marketplace-service); every other filter and the search apply to the requests
// loaded so far; "Load more" fetches the next page.
export function FindRequestsPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const listKey = getRequestsLocation(location.search)
  // FIX-21: the page scrolls as one (no nested list scroller); its position per list URL is restored.
  usePageScrollRestoration(listKey)
  const openDetail = id => {
    navigate(getRequestDetailLocation(id, location.search), { state: { requestsReturnTo: listKey } })
  }
  const [searchParams, setSearchParams] = useSearchParams()
  const account = useAccountMode()
  const user = account.user
  const offers = useMyOffers()
  const lookup = useSkillLookup()
  const userId = useSessionUserId()
  const { filters, updateFilters, clearFilters } = useOpportunityFilters()
  const server = toServerFilters(filters, lookup, { subjects: SUBJECT_OPTIONS, grades: GRADES })
  const open = useOpenOpportunities({ subjectId: server.subjectId, gradeId: server.gradeId, enabled: server.ready })
  const searchText = searchParams.get(REQUESTS_QUERY.SEARCH) ?? ''
  const shown = Number(searchParams.get(REQUESTS_QUERY.SHOWN))
  const visibleCount = Number.isSafeInteger(shown) && shown >= REQUESTS_PAGE_SIZE ? shown : REQUESTS_PAGE_SIZE
  const [focusSection, setFocusSection] = useState('')
  const updateQuery = (key, value) => setSearchParams(current => {
    const next = new URLSearchParams(current)
    if (value) next.set(key, value)
    else next.delete(key)
    if (key !== REQUESTS_QUERY.SHOWN) next.delete(REQUESTS_QUERY.SHOWN)
    return next
  }, { replace: true })

  const myOffers = offers.data ?? EMPTY
  const offerFor = useMemo(() => new Map(myOffers.map(offer => [offer.opportunityId, offer])), [myOffers])
  // A tutor cannot offer on a request they posted themselves (the Backend answers 403), so a
  // LEARNER+TUTOR account does not see its own requests here.
  const loaded = useMemo(() => (open.data?.pages.flat() ?? EMPTY).filter(request => request.learnerUserId !== userId), [open.data, userId])
  const rows = useMemo(() => {
    const matched = new Set(filterOpportunities(loaded.map(request => toFilterableRequest(request, lookup, { subjects: SUBJECT_OPTIONS, grades: GRADES })), withoutBudget(filters)).map(item => item.id))
    return loaded
      .filter(request => matched.has(request.id))
      .filter(request => filters.showMyApplications !== false || !offerFor.has(request.id))
      .map(request => ({ request, view: describeRequest(request, lookup) }))
      .filter(({ request, view }) => matchesSearch(request, view, searchText))
  }, [loaded, lookup, filters, offerFor, searchText])
  const visibleRows = rows.slice(0, visibleCount)
  const activeCount = getActiveFilterCount(withoutBudget(filters))
  const canShowMore = visibleCount < rows.length
  const showMore = () => {
    if (canShowMore) updateQuery(REQUESTS_QUERY.SHOWN, String(visibleCount + REQUESTS_PAGE_SIZE))
    else if (open.hasNextPage && !open.isFetchingNextPage) open.fetchNextPage()
  }

  let content
  if (open.isPending) content = <RequestSkeleton />
  else if (open.isError) content = <StateCard role="alert" title="Couldn’t load requests" text={getMarketplaceLoadErrorMessage(open.error)} action={<PillButton variant="solid" onClick={() => open.refetch()} disabled={open.isFetching}>{open.isFetching ? 'Retrying…' : 'Try again'}</PillButton>} />
  else if (!loaded.length) content = <StateCard title="No open requests yet" text="New tutoring requests from learners will appear here." />
  else if (!rows.length) content = <StateCard title="No matching requests" text={`Try adjusting your search or filters.${open.hasNextPage ? ' More requests can be loaded.' : ''}`} action={activeCount > 0 ? <PillButton onClick={clearFilters}>Clear all filters</PillButton> : null} />
  else content = <div className="space-y-3">{visibleRows.map(({ request, view }) => <MarketplaceRequestCard key={request.id} request={request} view={view} offer={offerFor.get(request.id)} onOpen={() => openDetail(request.id)} />)}</div>

  const header = <AppHeader logoSrc={logoSrc} activeId={NAV_IDS.REQUESTS} userInitials={user.initials} />
  const filterProps = { filters, onChange: updateFilters, onClear: clearFilters, resultCount: rows.length, focusSection, unavailableSections: UNAVAILABLE_SECTIONS, hiddenVisibility: HIDDEN_VISIBILITY }
  return (
    <div className="find-requests-layout"><HomeLayout
      header={header}
      left={<div data-testid="applications-filter-rail" className="find-requests-filter-rail"><ApplicationsSummaryCard applications={offers.isSuccess ? myOffers : undefined} /><OpportunityFilters mode="desktop" {...filterProps} /></div>}
      mobileLeft={<OpportunityFilters mode="mobile" {...filterProps} />}
      center={
        <section className="find-requests-workspace relative" aria-busy={open.isPending || open.isFetchingNextPage}>
          <div data-testid="find-requests-toolbar" className={`find-requests-toolbar sticky top-[var(--home-header-height)] z-10 ${HOME_LAYOUT_TOKENS.toolbar} py-2`}>
            <div className="flex flex-wrap items-center gap-2">
              <label className="flex h-10 min-w-0 flex-1 items-center gap-2 rounded-xl border border-stone-200 bg-white px-3 focus-within:border-primary">
                <SearchIcon className="h-4 w-4 shrink-0 text-stone-500" />
                <input value={searchText} onChange={event => updateQuery(REQUESTS_QUERY.SEARCH, event.target.value)} placeholder="Filter requests by title, subject, grade or area" aria-label="Filter requests by title, subject, grade or area" className="min-w-0 flex-1 bg-transparent text-sm outline-none" />
              </label>
              <p className="shrink-0 text-xs text-stone-500" aria-label="Request results">{open.isSuccess ? pluralize(rows.length, 'request', 'requests', 'No requests') : ''}</p>
              <span className="shrink-0 text-xs text-stone-500">Newest first</span>
            </div>
            {activeCount > 0 && <ActiveFilterChips filters={withoutBudget(filters)} onChange={updateFilters} onFocus={setFocusSection} />}
            {open.isSuccess && open.hasNextPage && (searchText || activeCount > 0) && <p className="mt-1 text-xs text-stone-500">Search and filters apply to the requests loaded so far.</p>}
          </div>
          <div className="find-requests-list space-y-4" role="region" aria-label="Tutoring requests">
            {content}
            {open.isSuccess && (canShowMore || open.hasNextPage) && <PillButton onClick={showMore} disabled={open.isFetchingNextPage} className="w-full">{open.isFetchingNextPage ? 'Loading…' : 'Load more'}</PillButton>}
          </div>
        </section>
      }
      right={null}
    /></div>
  )
}
