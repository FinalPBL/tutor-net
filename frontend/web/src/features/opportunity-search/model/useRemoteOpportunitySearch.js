import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { searchOpportunities as searchRemote } from '@/features/opportunity-search/api/searchApi'
import { listGrades, listSubjects } from '@/entities/skill/api/catalogApi'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const SEARCH_MODES = new Set(['ONLINE', 'OFFLINE'])
const UNSUPPORTED_FILTER_ORDER = ['free-text', 'location', 'price', 'schedule', 'teaching-mode', 'subject', 'grade']
let searchCatalogPromise

function selectedValues(value) {
  return Array.isArray(value) ? value.filter(item => item != null && item !== '') : value ? [value] : []
}

function normalizeCode(value) {
  return String(value ?? '').trim().toUpperCase().replace(/[^A-Z0-9]/g, '')
}

function optionMatches(option, selected, kind) {
  const selectedCode = normalizeCode(selected)
  const optionCode = normalizeCode(option.code)
  const optionName = normalizeCode(option.name)
  if (optionCode === selectedCode || optionName === selectedCode) return true
  return kind === 'grade' && (
    optionCode.replace(/^GRADE/, '') === selectedCode
    || optionName.replace(/^GRADE/, '') === selectedCode
  )
}

function resolveCatalogIds(values, options, kind) {
  const ids = []
  const unresolved = []
  for (const value of values) {
    if (UUID.test(value)) {
      ids.push(value)
      continue
    }
    const option = (options ?? []).find(item => UUID.test(item?.id ?? '') && optionMatches(item, value, kind))
    if (option) ids.push(option.id)
    else unresolved.push(value)
  }
  return { ids: [...new Set(ids)], unresolved }
}

function needsCatalog(filters) {
  return [...selectedValues(filters.subjects), ...selectedValues(filters.grade)].some(value => !UUID.test(value))
}

export function buildOpportunitySearchFilters(filters, searchText, page, size, catalog) {
  const request = { page, size }
  const unsupported = new Set()
  const subjects = resolveCatalogIds(selectedValues(filters.subjects), catalog?.subjects, 'subject')
  const grades = resolveCatalogIds(selectedValues(filters.grade), catalog?.grades, 'grade')
  if (subjects.ids.length) request.subjectId = subjects.ids
  if (grades.ids.length) request.gradeId = grades.ids
  if (subjects.unresolved.length) unsupported.add('subject')
  if (grades.unresolved.length) unsupported.add('grade')

  const modes = selectedValues(filters.teachingModes).map(value => String(value).toUpperCase())
  if (modes.length === 1 && SEARCH_MODES.has(modes[0])) request.mode = modes[0]
  else if (modes.length) unsupported.add('teaching-mode')

  const hasPrice = Boolean(filters.budgetMin || filters.budgetMax)
  if (hasPrice && filters.currency && filters.billingUnit) {
    if (filters.budgetMin) request.minPrice = filters.budgetMin
    if (filters.budgetMax) request.maxPrice = filters.budgetMax
    request.currency = filters.currency
    request.billingUnit = filters.billingUnit
  } else if (hasPrice) unsupported.add('price')

  if (filters.location) unsupported.add('location')
  if (filters.scheduleDays?.length || filters.scheduleTimes?.length) unsupported.add('schedule')
  if (String(searchText ?? '').trim()) unsupported.add('free-text')

  return {
    filters: request,
    unsupportedFilters: UNSUPPORTED_FILTER_ORDER.filter(key => unsupported.has(key)),
  }
}

function loadSearchCatalog() {
  if (!searchCatalogPromise) {
    searchCatalogPromise = Promise.all([listSubjects(), listGrades()]).then(([subjects, grades]) => ({ subjects, grades })).catch(error => {
      searchCatalogPromise = undefined
      throw error
    })
  }
  return searchCatalogPromise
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
  const request = useMemo(() => ({ filters, searchText, page, size }), [filters, page, searchText, size])
  const [state, setState] = useState(null)
  const visibleState = state?.request === request ? state : { status: 'loading', items: [], page, size, hasNext: false, isLoadingMore: false, error: null, loadMoreError: null, unsupportedFilters: [] }
  const generationRef = useRef(0)
  const loadingGenerationRef = useRef(null)

  useEffect(() => {
    const generation = ++generationRef.current
    let active = true
    const run = async () => {
      try {
        const catalog = needsCatalog(request.filters) ? await loadSearchCatalog() : null
        if (!active || generation !== generationRef.current) return
        const query = buildOpportunitySearchFilters(request.filters, request.searchText, request.page, request.size, catalog)
        const result = await searchRemote(query.filters)
        if (!active || generation !== generationRef.current) return
        setState({ request, searchFilters: query.filters, unsupportedFilters: query.unsupportedFilters, status: 'ready', items: Array.isArray(result.items) ? result.items : [], page: result.page ?? request.page, size: result.size ?? request.size, hasNext: Boolean(result.hasNext), isLoadingMore: false, error: null, loadMoreError: null })
      } catch (error) {
        if (active && generation === generationRef.current) setState({ request, status: 'error', items: [], page: request.page, size: request.size, hasNext: false, isLoadingMore: false, error, loadMoreError: null, unsupportedFilters: [] })
      }
    }
    run()
    return () => {
      active = false
      if (generationRef.current === generation) generationRef.current += 1
    }
  }, [request])

  const loadMore = useCallback(() => {
    if (state?.request !== request || state.status !== 'ready' || !state.hasNext || state.isLoadingMore || loadingGenerationRef.current === generationRef.current) return
    const generation = generationRef.current
    const nextPage = state.page + 1
    loadingGenerationRef.current = generation
    setState(current => ({ ...current, isLoadingMore: true, loadMoreError: null }))
    searchRemote({ ...state.searchFilters, page: nextPage })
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
  }, [request, state])

  return { ...visibleState, loadMore }
}
