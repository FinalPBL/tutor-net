import { useMemo, useState } from 'react'
import { useLocation, useNavigate, useNavigation, useSearchParams } from 'react-router-dom'
import { filterOpportunities, getVisibleRequests, rankRequests, getActiveFilterCount, useOpportunityFilters, OpportunityFilters, getRequestsListState, getRequestDetailLocation, getRequestsLocation, REQUESTS_QUERY, REQUESTS_SORT, REQUESTS_PAGE_SIZE } from '@/features/opportunity-filter'
import { searchOpportunities } from '@/features/opportunity-search'
import { getApplications, getApplication, getRecommendedOpportunities, useOffers, withdrawOffer } from '@/entities/opportunity'
import { useFeedPosts } from '@/features/feed'
import { getCurrentUser, getSuggestedPeople } from '@/entities/user'
import { ROLES } from '@/shared/constants'
import { usePageScrollRestoration, savePageScroll } from '@/shared/model'
import { SearchIcon, RequestSkeleton } from '@/shared/ui'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeLayout } from '@/widgets/home-layout'
import { ApplicationsSummaryCard } from '@/widgets/profile-sidebar/ui/ApplicationsSummaryCard'
import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
import { RecommendedOpportunities } from '@/widgets/home-sidebar/ui/RecommendedOpportunities'
import { Card, PillButton } from '@/shared/ui'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { ActiveFilterChips } from '@/pages/find-requests/ui/ActiveFilterChips'
import { pluralize } from '@/shared/utils'

const SORT_OPTIONS = [
  { id: REQUESTS_SORT.BEST, name: 'Best match' },
  { id: REQUESTS_SORT.NEWEST, name: 'Newest' },
  { id: REQUESTS_SORT.RATE, name: 'Highest rate' },
]

export function FindRequestsPage() {
  const navigate = useNavigate()
  const location = useLocation()
  const navigation = useNavigation()
  const listKey = getRequestsLocation(location.search)
  usePageScrollRestoration(listKey)
  const openDetail = id => {
    savePageScroll(listKey)
    navigate(getRequestDetailLocation(id, location.search), { state: { requestsReturnTo: listKey } })
  }
  const [searchParams, setSearchParams] = useSearchParams()
  const applications = useOffers(getApplications())
  const user = useMemo(() => getCurrentUser(), [])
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
  const clearAll = clearFilters
  const handleSearch = event => updateQuery(REQUESTS_QUERY.SEARCH, event.target.value)
  const handleFiltersChange = updateFilters
  const canApply = user.roles.includes(ROLES.TUTOR)

  const header = <AppHeader logoSrc={logoSrc} activeId={NAV_IDS.REQUESTS} userInitials={user.initials} />
  const right = canApply
    ? <RecommendedOpportunities title="Matching your profile" opportunities={getRecommendedOpportunities(allRequests, applications)} applications={applications} onApply={opportunity => openDetail(opportunity.id)} />
    : <><Card padding="compact"><h2 className="text-lg font-semibold">Create a tutor request</h2><p className="mt-2 text-sm text-stone-500">Find the right tutor for your next learning goal.</p><PillButton variant="solid" className="mt-4 w-full">Create request</PillButton></Card><PeopleYouMayKnow title="Top rated tutors" people={getSuggestedPeople()} /></>

  return (
    <HomeLayout
      header={header}
      left={<div className="space-y-4"><ApplicationsSummaryCard applications={applications} /><OpportunityFilters mode="desktop" filters={filters} onChange={handleFiltersChange} onClear={clearAll} resultCount={filteredRequests.length} focusSection={focusSection} /></div>}
      mobileLeft={<OpportunityFilters mode="mobile" filters={filters} onChange={handleFiltersChange} onClear={clearAll} resultCount={filteredRequests.length} focusSection={focusSection} />}
      center={
        <section className="relative space-y-4" aria-busy={isLoading}>
          {isLoading && <div className="absolute inset-0 z-20 overflow-hidden bg-stone-100"><RequestSkeleton variant="detail" /></div>}
          <div className="space-y-3">
            <label className="flex h-11 items-center gap-2 rounded-xl border border-stone-200 bg-white px-3 focus-within:border-primary">
              <SearchIcon className="h-4 w-4 shrink-0 text-stone-500" />
              <input value={searchText} onChange={handleSearch} placeholder="Search by subject, grade or area" aria-label="Search by subject, grade or area" className="min-w-0 flex-1 bg-transparent text-sm outline-none" />
            </label>
            <div className="flex items-center justify-between gap-3">
              <div className="flex flex-wrap items-center gap-2 text-sm text-stone-500" aria-label="Request results">
                <p>{pluralize(filteredRequests.length, 'request', 'requests', 'No requests')}</p>
                {activeCount > 0 && <><span aria-hidden="true">·</span><button type="button" onClick={clearAll} className="font-medium text-primary hover:underline">Clear all</button></>}
              </div>
              <select value={sortBy} onChange={event => updateQuery(REQUESTS_QUERY.SORT, event.target.value)} aria-label="Sort requests" className="h-9 rounded-lg border border-stone-200 bg-white px-3 text-xs text-stone-700 outline-none focus:border-primary">
                {SORT_OPTIONS.map(option => <option key={option.id} value={option.id}>{option.name}</option>)}
              </select>
            </div>
            {activeCount > 0 && <ActiveFilterChips filters={filters} onChange={handleFiltersChange} onFocus={setFocusSection} />}
          </div>
          {!visibleRequests.length ? <Card className="py-12 text-center text-sm text-stone-500">No matching requests</Card> : <div className="space-y-3">{visibleRequests.map(post => <OpportunityCard variant="list" key={post.id} post={post} onOpen={() => openDetail(post.request.id)} offer={getApplication(post.request.id, applications)} applications={applications} canApply={canApply} onWithdraw={() => withdrawOffer(post.request.id)} />)}</div>}
          {visibleCount < sortedRequests.length && <PillButton onClick={() => updateQuery(REQUESTS_QUERY.SHOWN, String(visibleCount + REQUESTS_PAGE_SIZE))} className="w-full">Load more</PillButton>}
        </section>
      }
      right={right}
    />
  )
}
