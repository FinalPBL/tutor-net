import { describe, expect, test, vi } from 'vitest'
vi.mock('react-router-dom', async () => {
  const actual = await vi.importActual('react-router-dom')
  return { ...actual, createBrowserRouter: () => null }
})
import { createMemoryRouter } from 'react-router-dom'
import { routeConfig } from '@/app/router'
import { ROUTES } from '@/shared/config'

function resolve(path) {
  const router = createMemoryRouter(routeConfig, { initialEntries: [path] })
  return router.state.matches.at(-1).route
}

describe('application routes', () => {
  test.each([
    ROUTES.home,
    ROUTES.findRequests,
    ROUTES.opportunityDetail('opportunity-feed-1'),
    ROUTES.myApplications,
    ROUTES.messaging,
    ROUTES.network,
    ROUTES.notifications,
    ROUTES.me,
  ])('resolves %s', path => {
    expect(resolve(path).element).toBeTruthy()
  })

  test('unknown paths resolve to the not-found route', () => {
    expect(resolve('/does-not-exist').path).toBe('*')
  })

  test('unknown opportunity ids still resolve to the detail page route', () => {
    expect(resolve(ROUTES.opportunityDetail('missing-id')).path).toBe(ROUTES.opportunityDetailPattern)
  })
})

describe('Find Requests detail round trip', () => {
  // A Marketplace request id (UUID). The former sample-feed ids and their route loader are gone (Wave 0).
  const REQUEST_ID = '6f1c2a3b-4d5e-4f60-8a7b-9c0d1e2f3a4b'
  test.each(['browser', 'back-link'])('preserves filters, sort, search, loaded results and scroll via %s back', async backMethod => {
    const { getRequestsBackTarget, getRequestDetailLocation, getRequestsLocation, getRequestsListState, parseFilters } = await import('@/features/opportunity-filter')
    const { savePageScroll, restorePageScroll } = await import('@/shared/model/pageScroll')
    const query = '?subjects=math%2Cphysics&grade=6%2C7%2C8%2C9&teachingModes=OFFLINE&location=Da+Nang&budgetMax=150000&scheduleDays=MONDAY&search=Math+tutor&sort=rate&shown=10'
    const list = getRequestsLocation(query)
    const router = createMemoryRouter(routeConfig, { initialEntries: [ROUTES.home, list], initialIndex: 1 })
    const initialFilters = parseFilters(new URLSearchParams(router.state.location.search))
    const initialState = getRequestsListState(new URLSearchParams(router.state.location.search))
    savePageScroll(list, 840)
    await router.navigate(getRequestDetailLocation(REQUEST_ID, router.state.location.search), { state: { requestsReturnTo: list } })
    expect(router.state.location.pathname).toBe(ROUTES.opportunityDetail(REQUEST_ID))
    expect(router.state.location.search).toBe(query)
    if (backMethod === 'browser') await router.navigate(-1)
    else await router.navigate(getRequestsBackTarget(router.state.location))
    expect(router.state.location.pathname + router.state.location.search).toBe(list)
    expect(parseFilters(new URLSearchParams(router.state.location.search))).toEqual(initialFilters)
    expect(getRequestsListState(new URLSearchParams(router.state.location.search))).toEqual(initialState)
    expect(initialState).toEqual({ searchText: 'Math tutor', sortBy: 'rate', visibleCount: 10 })
    const scrollTo = vi.fn()
    restorePageScroll(list, scrollTo)
    expect(scrollTo).toHaveBeenCalledWith({ top: 840, left: 0, behavior: 'instant' })
    router.dispose()
  })

  test('direct detail URLs keep a usable filtered list destination', async () => {
    const { getRequestsBackTarget } = await import('@/features/opportunity-filter')
    const router = createMemoryRouter(routeConfig, { initialEntries: [ROUTES.opportunityDetail(REQUEST_ID) + '?search=Math&sort=newest'] })
    await vi.waitFor(() => expect(router.state.initialized).toBe(true))
    await router.navigate(getRequestsBackTarget(router.state.location))
    expect(router.state.location.pathname).toBe(ROUTES.findRequests)
    expect(router.state.location.search).toBe('?search=Math&sort=newest')
    router.dispose()
  })
})
