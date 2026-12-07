import { useCallback, useEffect, useRef, useState } from 'react'
import { getFeed } from '@/features/feed/api/feedApi'

export function appendFeedPage(current, page) {
  const seen = new Set()
  const items = [...(current.items ?? []), ...(Array.isArray(page.items) ? page.items : [])].filter(item => {
    const key = item?.itemId
    if (key == null) return true
    if (seen.has(key)) return false
    seen.add(key)
    return true
  })
  const nextCursor = page.nextCursor ?? null
  return {
    ...current,
    status: 'ready',
    items,
    nextCursor,
    hasMore: Boolean(page.hasMore && nextCursor),
    isLoadingMore: false,
    error: null,
    loadMoreError: null,
  }
}

export function useRemoteFeed({ itemType, limit = 20 } = {}) {
  const [state, setState] = useState({ status: 'loading', items: [], nextCursor: null, hasMore: false, isLoadingMore: false, error: null, loadMoreError: null })
  const generationRef = useRef(0)
  const loadingGenerationRef = useRef(null)

  useEffect(() => {
    const generation = ++generationRef.current
    let active = true
    getFeed({ itemType, limit })
      .then(page => active && generation === generationRef.current && setState({ status: 'ready', items: page.items ?? [], nextCursor: page.nextCursor ?? null, hasMore: Boolean(page.hasMore && page.nextCursor), isLoadingMore: false, error: null, loadMoreError: null }))
      .catch(error => active && generation === generationRef.current && setState({ status: 'error', items: [], nextCursor: null, hasMore: false, isLoadingMore: false, error, loadMoreError: null }))
    return () => {
      active = false
      if (generationRef.current === generation) generationRef.current += 1
    }
  }, [itemType, limit])

  const loadMore = useCallback(() => {
    if (state.status !== 'ready' || !state.hasMore || !state.nextCursor || loadingGenerationRef.current === generationRef.current) return
    const generation = generationRef.current
    const cursor = state.nextCursor
    loadingGenerationRef.current = generation
    setState(current => ({ ...current, isLoadingMore: true, loadMoreError: null }))
    getFeed({ itemType, limit, cursor })
      .then(page => {
        if (generation !== generationRef.current) return
        setState(current => appendFeedPage(current, page))
      })
      .catch(error => {
        if (generation === generationRef.current) setState(current => ({ ...current, isLoadingMore: false, loadMoreError: error }))
      })
      .finally(() => {
        if (loadingGenerationRef.current === generation) loadingGenerationRef.current = null
      })
  }, [itemType, limit, state])

  return { ...state, loadMore }
}
