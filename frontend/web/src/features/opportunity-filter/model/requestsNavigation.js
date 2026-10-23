import { ROUTES } from '@/shared/config'

export const REQUESTS_PAGE_SIZE = 5
export const REQUESTS_SORT = Object.freeze({ BEST: 'best', NEWEST: 'newest', RATE: 'rate' })
export const REQUESTS_QUERY = Object.freeze({ SEARCH: 'search', SORT: 'sort', SHOWN: 'shown' })

export function getRequestsLocation(search = '') {
  const query = new URLSearchParams(search).toString()
  return ROUTES.findRequests + (query ? '?' + query : '')
}

export function getRequestDetailLocation(id, search = '') {
  const query = new URLSearchParams(search).toString()
  return {
    pathname: ROUTES.opportunityDetail(id),
    search: query ? '?' + query : '',
  }
}

export function getRequestsListState(params) {
  const sort = params.get(REQUESTS_QUERY.SORT)
  const shown = Number(params.get(REQUESTS_QUERY.SHOWN))
  return {
    searchText: params.get(REQUESTS_QUERY.SEARCH) ?? '',
    sortBy: Object.values(REQUESTS_SORT).includes(sort) ? sort : REQUESTS_SORT.BEST,
    visibleCount: Number.isSafeInteger(shown) && shown >= REQUESTS_PAGE_SIZE ? shown : REQUESTS_PAGE_SIZE,
  }
}

export function getRequestsBackTarget(location) {
  const returnTo = getRequestsLocation(location.search)
  return location.state?.requestsReturnTo === returnTo ? -1 : returnTo
}
