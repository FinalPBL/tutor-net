import { useEffect, useMemo, useState } from 'react'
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

export function useRemoteOpportunitySearch(filters, searchText, page = 0, size = 20) {
  const query = useMemo(() => toSearchFilters(filters, searchText, page, size), [filters, page, searchText, size])
  const [state, setState] = useState({ status: 'loading', items: [], page: 0, size, hasNext: false, error: null })
  const serialized = JSON.stringify(query)

  useEffect(() => {
    let active = true
    searchRemote(query.filters)
      .then(result => active && setState({ status: 'ready', items: Array.isArray(result.items) ? result.items : [], page: result.page ?? page, size: result.size ?? size, hasNext: Boolean(result.hasNext), error: null }))
      .catch(error => active && setState({ status: 'error', items: [], page, size, hasNext: false, error }))
    return () => { active = false }
  }, [page, query.filters, serialized, size])

  return { ...state, unsupportedText: query.unsupportedText, unsupportedSchedule: query.unsupportedSchedule }
}
