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

function emptyFeedState(viewerId) {
  return {
    viewerId,
    status: viewerId === null ? 'ready' : 'loading',
    items: [],
    nextCursor: null,
    hasMore: false,
    isLoadingMore: false,
    error: null,
    loadMoreError: null,
  }
}

export function useRemoteFeed({ itemType, limit = 20, viewerId } = {}) {
  const activeViewerId = viewerId ?? null
  const [state, setState] = useState(() => emptyFeedState(activeViewerId))
  const [retryVersion, setRetryVersion] = useState(0)
  const generationRef = useRef(0)
  const loadingGenerationRef = useRef(null)
  const requestsRef = useRef(new Set())

  useEffect(() => {
    const generation = ++generationRef.current
    let active = true
    loadingGenerationRef.current = null
    setState(emptyFeedState(activeViewerId))

    if (activeViewerId === null) {
      return () => {
        active = false
        if (generationRef.current === generation) generationRef.current += 1
      }
    }

    const controller = new AbortController()
    requestsRef.current.add(controller)
    getFeed({ itemType, limit, signal: controller.signal })
      .then(page => active && generation === generationRef.current && setState({
        viewerId: activeViewerId,
        status: 'ready',
        items: page.items ?? [],
        nextCursor: page.nextCursor ?? null,
        hasMore: Boolean(page.hasMore && page.nextCursor),
        isLoadingMore: false,
        error: null,
        loadMoreError: null,
      }))
      .catch(error => active && generation === generationRef.current && setState({
        ...emptyFeedState(activeViewerId),
        status: 'error',
        error,
      }))
      .finally(() => requestsRef.current.delete(controller))

    return () => {
      active = false
      if (generationRef.current === generation) generationRef.current += 1
      requestsRef.current.forEach(request => request.abort())
      requestsRef.current.clear()
    }
  }, [activeViewerId, itemType, limit, retryVersion])

  const loadMore = useCallback(() => {
    if (activeViewerId === null || state.viewerId !== activeViewerId || state.status !== 'ready' || !state.hasMore || !state.nextCursor || loadingGenerationRef.current === generationRef.current) return
    const generation = generationRef.current
    const cursor = state.nextCursor
    const controller = new AbortController()
    requestsRef.current.add(controller)
    loadingGenerationRef.current = generation
    setState(current => ({ ...current, isLoadingMore: true, loadMoreError: null }))
    getFeed({ itemType, limit, cursor, signal: controller.signal })
      .then(page => {
        if (generation !== generationRef.current) return
        setState(current => appendFeedPage(current, page))
      })
      .catch(error => {
        if (generation === generationRef.current) setState(current => ({ ...current, isLoadingMore: false, loadMoreError: error }))
      })
      .finally(() => {
        requestsRef.current.delete(controller)
        if (loadingGenerationRef.current === generation) loadingGenerationRef.current = null
      })
  }, [activeViewerId, itemType, limit, state])

  const retry = useCallback(() => setRetryVersion(version => version + 1), [])
  const visibleState = state.viewerId === activeViewerId ? state : emptyFeedState(activeViewerId)

  return { ...visibleState, loadMore, retry }
}
