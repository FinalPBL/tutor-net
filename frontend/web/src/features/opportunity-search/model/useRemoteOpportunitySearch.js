import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { searchOpportunities as searchRemote } from '@/features/opportunity-search/api/searchApi'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

function toSearchFilters(filters, searchText, page, size) {
  const result = { page, size }
  const ids = key => (filters[key] ?? []).filter(value => UUID.test(value))
  const subjectIds = ids('subjects')
  const gradeIds = ids('grade')
  if (subjectIds.length) result.subjectId = subjectIds
  if (gradeIds.length) result.gradeId = gradeIds
  if (filters.teachingModes?.length) result.mode = filters.teachingModes.join(',')
  if (filters.budgetMin) result.minPrice = filters.budgetMin
  if (filters.budgetMax) result.maxPrice = filters.budgetMax
  // The published Search contract has no free-text or schedule query key.
  return { filters: result, unsupportedText: Boolean(searchText.trim()), unsupportedSchedule: Boolean(filters.scheduleDays?.length || filters.scheduleTimes?.length) }
}

export function appendOpportunitySearchPage(current, result) {
  const seen = new Set()
  const items = [...(current.items ?? []), ...(Array.isArray(result.items) ? result.items : [])].filter(item => {
    const key = item?.id ?? item?.opportunityId
    if (key == null) return true
    if (seen.has(key)) return false
    seen.add(key)
    return true
  })
  return {
    ...current,
    status: 'ready',
    items,
    page: result.page ?? current.page + 1,
    size: result.size ?? current.size,
    hasNext: Boolean(result.hasNext),
    isLoadingMore: false,
    error: null,
    loadMoreError: null,
  }
}

export function useRemoteOpportunitySearch(filters, searchText, page = 0, size = 20) {
  const query = useMemo(() => toSearchFilters(filters, searchText, page, size), [filters, page, searchText, size])
  const [state, setState] = useState({ status: 'loading', items: [], page: 0, size, hasNext: false, isLoadingMore: false, error: null, loadMoreError: null })
  const generationRef = useRef(0)
  const loadingGenerationRef = useRef(null)
  const serialized = JSON.stringify(query)

  useEffect(() => {
    const generation = ++generationRef.current
    let active = true
    setState({ status: 'loading', items: [], page, size, hasNext: false, isLoadingMore: false, error: null, loadMoreError: null })
    searchRemote(query.filters)
      .then(result => active && generation === generationRef.current && setState({ status: 'ready', items: Array.isArray(result.items) ? result.items : [], page: result.page ?? page, size: result.size ?? size, hasNext: Boolean(result.hasNext), isLoadingMore: false, error: null, loadMoreError: null }))
      .catch(error => active && generation === generationRef.current && setState({ status: 'error', items: [], page, size, hasNext: false, isLoadingMore: false, error, loadMoreError: null }))
    return () => {
      active = false
      if (generationRef.current === generation) generationRef.current += 1
    }
  }, [page, query.filters, serialized, size])

  const loadMore = useCallback(() => {
    if (state.status !== 'ready' || !state.hasNext || state.isLoadingMore || loadingGenerationRef.current === generationRef.current) return
    const generation = generationRef.current
    const nextPage = state.page + 1
    loadingGenerationRef.current = generation
    setState(current => ({ ...current, isLoadingMore: true, loadMoreError: null }))
    searchRemote({ ...query.filters, page: nextPage })
      .then(result => {
        if (generation !== generationRef.current) return
        setState(current => appendOpportunitySearchPage(current, result))
      })
      .catch(error => {
        if (generation === generationRef.current) setState(current => ({ ...current, isLoadingMore: false, loadMoreError: error }))
      })
      .finally(() => {
        if (loadingGenerationRef.current === generation) loadingGenerationRef.current = null
      })
  }, [query.filters, state])

  return { ...state, loadMore, unsupportedText: query.unsupportedText, unsupportedSchedule: query.unsupportedSchedule }
}
