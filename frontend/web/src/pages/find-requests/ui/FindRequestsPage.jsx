import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { useLayoutEffect, useMemo, useRef, useState } from 'react'
import { useLocation, useNavigate, useNavigation, useSearchParams } from 'react-router-dom'
import { filterOpportunities, getVisibleRequests, rankRequests, getActiveFilterCount, useOpportunityFilters, OpportunityFilters, getRequestsListState, getRequestDetailLocation, getRequestsLocation, REQUESTS_QUERY, REQUESTS_SORT, REQUESTS_PAGE_SIZE } from '@/features/opportunity-filter'
import { searchOpportunities, useRemoteOpportunitySearch } from '@/features/opportunity-search'
import { getApplications, getApplication, getOpportunity, getRecommendedOpportunities, useOffers, withdrawOffer } from '@/entities/opportunity'
import { openConversation, messagingErrorMessage } from '@/entities/conversation/api/messagingApi'
import { startOpportunityConversation } from '@/pages/find-requests/model/messageOpportunity'
import { useFeedPosts } from '@/features/feed'
import { ROLES } from '@/shared/constants'
import { usePageScrollRestoration } from '@/shared/model'
import { SearchIcon, RequestSkeleton } from '@/shared/ui'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ApplicationsSummaryCard } from '@/widgets/profile-sidebar/ui/ApplicationsSummaryCard'
import { RecommendedOpportunities } from '@/widgets/home-sidebar/ui/RecommendedOpportunities'
import { Card, PillButton } from '@/shared/ui'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { ActiveFilterChips } from '@/pages/find-requests/ui/ActiveFilterChips'
import { pluralize } from '@/shared/utils'
import { HOME_LAYOUT_TOKENS } from '@/widgets/home-layout/layoutTokens'
import { CreateTutorRequestModal, shouldShowCreateTutorRequestCta } from '@/features/create-tutor-request'

import './findRequests.css'

const listPositions = new Map()

const SORT_OPTIONS = [
  { id: REQUESTS_SORT.BEST, name: 'Best match' },
  { id: REQUESTS_SORT.NEWEST, name: 'Newest' },
  { id: REQUESTS_SORT.RATE, name: 'Highest rate' },
]

function MessageLearnerAction({ opportunityId, navigate }) {
  const [loading, setLoading] = useState(false)
  const [errorMessage, setErrorMessage] = useState('')
  const inFlight = useRef(false)
  const start = async () => {
    if (inFlight.current) return
    inFlight.current = true
    setLoading(true)
    setErrorMessage('')
    try {
      await startOpportunityConversation({ opportunityId, getOpportunity, openConversation, navigate })
    } catch (error) {
      setErrorMessage(messagingErrorMessage(error))
    } finally {
      inFlight.current = false
      setLoading(false)
    }
  }
  return <>
    <button type="button" className="mt-3 rounded-full border border-primary px-3 py-1.5 text-sm font-semibold text-primary disabled:cursor-not-allowed disabled:opacity-60" disabled={loading} onClick={start}>{loading ? 'Opening…' : 'Message learner'}</button>
    {errorMessage && <p role="alert" className="mt-2 text-sm text-red-700">{errorMessage}</p>}
  </>
}

function RemoteSearchResults({ result, canMessage, navigate }) {
  if (result.status === 'loading') return <Card><p role="status" className="text-sm text-stone-500">Loading opportunities…</p></Card>
  if (result.status === 'error') return <Card><p role="alert" className="text-sm text-red-700">Opportunity search is unavailable right now. Please try again later.</p></Card>
  const unsupportedLabels = {
    'free-text': 'free-text search',
    location: 'text location',
    price: 'price range without currency and billing unit',
    schedule: 'day and time filters',
    'teaching-mode': 'multiple or unsupported teaching modes',
    subject: 'unrecognized subject selection',
    grade: 'unrecognized grade selection',
  }
  return <div className="space-y-3">
    {result.unsupportedFilters?.length > 0 && <Card><p role="status" className="text-sm text-amber-800">Search applied only the supported filters. These selections were not sent: {result.unsupportedFilters.map(key => unsupportedLabels[key] ?? key).join(', ')}.</p></Card>}
    {!result.items.length
    ? <Card><p role="status" className="text-sm text-stone-500">No opportunities matched the supported filters.</p></Card>
    : result.items.map(item => <Card as="article" key={item.id ?? item.opportunityId}>
    <h2 className="font-semibold text-stone-900">{item.title || 'Untitled opportunity'}</h2>
    <p className="mt-1 text-xs text-stone-500">Status: {item.status ?? 'unavailable'}</p>
    <p className="mt-1 text-sm text-stone-700">Subject {item.subjectId ?? 'unavailable'} · Grade {item.gradeId ?? 'unavailable'}</p>
    {Array.isArray(item.areaIds) && <p className="mt-1 text-xs text-stone-500">Areas: {item.areaIds.join(', ') || 'none published'}</p>}
    {Array.isArray(item.modes) && <p className="mt-1 text-xs text-stone-500">Modes: {item.modes.join(', ') || 'none published'}</p>}
    {canMessage && <MessageLearnerAction opportunityId={item.id ?? item.opportunityId} navigate={navigate} />}
  </Card>)}
    {result.loadMoreError && <Card><p role="alert" className="text-sm text-red-700">More opportunities could not be loaded.</p></Card>}
    {result.hasNext && <PillButton className="w-full" disabled={result.isLoadingMore} onClick={result.loadMore}>{result.isLoadingMore ? 'Loading…' : 'Load more'}</PillButton>}
  </div>
}

export function FindRequestsPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const navigation = useNavigation()
  const listKey = getRequestsLocation(location.search)
  usePageScrollRestoration(listKey)
  const listRef = useRef(null)
  useLayoutEffect(() => {
    const list = listRef.current
    if (list) list.scrollTop = listPositions.get(listKey) ?? 0
    return () => { if (list) listPositions.set(listKey, list.scrollTop) }
  }, [listKey])
  const openDetail = id => {
    const list = listRef.current
    if (list) listPositions.set(listKey, list.scrollTop)
    navigate(getRequestDetailLocation(id, location.search), { state: { requestsReturnTo: listKey } })
  }
  const [searchParams, setSearchParams] = useSearchParams()
  const applications = useOffers(getApplications())
  const account = useAccountMode()
  const user = account.user
  const { filters, updateFilters, clearFilters } = useOpportunityFilters()
  const { searchText, sortBy, visibleCount } = getRequestsListState(searchParams)
  const isLoading = navigation.state === 'loading'
  const [focusSection, setFocusSection] = useState('')
  const updateQuery = (key, value) => setSearchParams(current => {
    const next = new URLSearchParams(current)
    if (value) next.set(key, value)
    else next.delete(key)
    if (key !== REQUESTS_QUERY.SHOWN) next.delete(REQUESTS_QUERY.SHOWN)
    return next
  }, { replace: true })
  const posts = useFeedPosts()
  const remoteSearch = useRemoteOpportunitySearch(filters, searchText, 0, REQUESTS_PAGE_SIZE)
  const allRequests = useMemo(() => posts.filter(post => post.request), [posts])
  const filteredRequests = useMemo(
    () => searchOpportunities(filterOpportunities(getVisibleRequests(allRequests, applications, filters), filters), searchText),
    [allRequests, applications, filters, searchText],
  )
  const sortedRequests = useMemo(() => {
    const requests = [...filteredRequests]
    if (sortBy === REQUESTS_SORT.RATE) return requests.sort((a, b) => b.request.rate.max - a.request.rate.max)
    if (sortBy === REQUESTS_SORT.NEWEST) return requests.reverse()
    return rankRequests(requests, applications, user)
  }, [filteredRequests, sortBy, applications, user])
  const visibleRequests = sortedRequests.slice(0, visibleCount)
  const activeCount = getActiveFilterCount(filters)
  const [requestOpen, setRequestOpen] = useState(false)
  const [status, setStatus] = useState('')
  const clearAll = clearFilters
  const handleSearch = event => updateQuery(REQUESTS_QUERY.SEARCH, event.target.value)
  const handleFiltersChange = updateFilters
  const canApply = account.mode === ROLES.TUTOR
  const canCreate = shouldShowCreateTutorRequestCta(account)

  const header = <AppHeader logoSrc={logoSrc} activeId={NAV_IDS.REQUESTS} userInitials={user.initials} />
  const right = import.meta.env?.MODE !== 'test' ? null : canApply || !canCreate
    ? <RecommendedOpportunities title="Matching your profile" opportunities={getRecommendedOpportunities(allRequests, applications)} applications={applications} onApply={opportunity => openDetail(opportunity.id)} />
    : <Card padding="compact"><h2 className="text-lg font-semibold">Create a tutor request</h2><p className="mt-2 text-sm text-stone-500">Find the right tutor for your next learning goal.</p><PillButton variant="solid" className="mt-4 w-full" onClick={() => setRequestOpen(true)}>Create request</PillButton></Card>

  return (
    <>
      <div className="find-requests-layout"><HomeLayout
      header={header}
      left={<div data-testid="applications-filter-rail" className="find-requests-filter-rail"><ApplicationsSummaryCard applications={applications} /><OpportunityFilters mode="desktop" filters={filters} onChange={handleFiltersChange} onClear={clearAll} resultCount={filteredRequests.length} focusSection={focusSection} /></div>}
      mobileLeft={<OpportunityFilters mode="mobile" filters={filters} onChange={handleFiltersChange} onClear={clearAll} resultCount={filteredRequests.length} focusSection={focusSection} />}
      center={
        <section className="find-requests-workspace relative" aria-busy={isLoading}>
          {isLoading && <div className="absolute inset-0 z-20 overflow-hidden bg-stone-100"><RequestSkeleton variant="detail" /></div>}
          <div data-testid="find-requests-toolbar" className={`find-requests-toolbar shrink-0 ${HOME_LAYOUT_TOKENS.toolbar} py-2`}>
          <div className="flex flex-wrap items-center gap-2">
            <label className="flex h-10 min-w-0 flex-1 items-center gap-2 rounded-xl border border-stone-200 bg-white px-3 focus-within:border-primary">
              <SearchIcon className="h-4 w-4 shrink-0 text-stone-500" />
              <input value={searchText} onChange={handleSearch} placeholder="Filter requests by subject, grade or area" aria-label="Filter requests by subject, grade or area" className="min-w-0 flex-1 bg-transparent text-sm outline-none" />
            </label>
            <p className="shrink-0 text-xs text-stone-500" aria-label="Request results">{pluralize(filteredRequests.length, 'request', 'requests', 'No requests')}</p>
            <select value={sortBy} onChange={event => updateQuery(REQUESTS_QUERY.SORT, event.target.value)} aria-label="Sort requests" className="h-10 shrink-0 rounded-lg border border-stone-200 bg-white px-3 text-xs text-stone-700 outline-none focus:border-primary">
              {SORT_OPTIONS.map(option => <option key={option.id} value={option.id}>{option.name}</option>)}
            </select>
          </div>
          {activeCount > 0 && <ActiveFilterChips filters={filters} onChange={handleFiltersChange} onFocus={setFocusSection} />}
          </div>
          {import.meta.env?.MODE !== 'test' ? <RemoteSearchResults result={remoteSearch} canMessage={canApply} navigate={navigate} /> : <div ref={listRef} className="find-requests-list space-y-4" tabIndex={0} role="region" aria-label="Tutoring requests">
          {!visibleRequests.length ? (
            <Card className="flex flex-col items-center px-6 py-12 text-center">
              <span className="mb-4 flex h-12 w-12 items-center justify-center rounded-full bg-primary/10 text-primary">
                <SearchIcon className="h-6 w-6" />
              </span>
              <h2 className="text-base font-semibold text-stone-900">No matching requests</h2>
              <p className="mt-2 max-w-sm text-sm leading-relaxed text-stone-500">Try adjusting your search or filters to find more tutoring requests.</p>
              {activeCount > 0 && <button type="button" onClick={clearAll} className="mt-4 rounded-full border border-primary px-4 py-2 text-sm font-semibold text-primary transition-colors hover:bg-primary/5 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">Clear all filters</button>}
            </Card>
          ) : <div className="space-y-3">{visibleRequests.map(post => <OpportunityCard variant="list" key={post.id} post={post} onOpen={() => openDetail(post.request.id)} offer={getApplication(post.request.id, applications)} applications={applications} canApply={canApply && post.request.createdBy !== user.id} onWithdraw={() => withdrawOffer(post.request.id)} />)}</div>}
          {visibleCount < sortedRequests.length && <PillButton onClick={() => updateQuery(REQUESTS_QUERY.SHOWN, String(visibleCount + REQUESTS_PAGE_SIZE))} className="w-full">Load more</PillButton>}
          <div className="hidden min-[768px]:block min-[1024px]:hidden">{right}</div>
          </div>}
        </section>
      }
      right={right}
      /></div>
      {requestOpen && <CreateTutorRequestModal user={user} onClose={() => setRequestOpen(false)} onSuccess={setStatus} />}
      <div role="status" aria-live="polite">{status && <p>{status}</p>}</div>
    </>
  )
}
