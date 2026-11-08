import { useCallback, useMemo } from 'react'
import { useSearchParams } from 'react-router-dom'
import { REQUESTS_QUERY } from '@/features/opportunity-filter/model/requestsNavigation'
import { INITIAL_OPPORTUNITY_FILTERS, parseFilters, serializeFilters } from '@/features/opportunity-filter/model/filterOpportunities'

export function useOpportunityFilters() {
  const [searchParams, setSearchParams] = useSearchParams()
  const filters = useMemo(() => parseFilters(searchParams), [searchParams])
  const updateFilters = useCallback(nextFilters => {
    setSearchParams(current => {
      const nextParams = new URLSearchParams(current)
      nextParams.delete(REQUESTS_QUERY.SHOWN)
      Object.keys(INITIAL_OPPORTUNITY_FILTERS).forEach(key => nextParams.delete(key))
      serializeFilters(nextFilters).forEach((value, key) => nextParams.set(key, value))
      return nextParams
    }, { replace: true })
  }, [setSearchParams])
  const clearFilters = useCallback(() => updateFilters(INITIAL_OPPORTUNITY_FILTERS), [updateFilters])
  return useMemo(() => ({ filters, updateFilters, clearFilters }), [clearFilters, filters, updateFilters])
}
