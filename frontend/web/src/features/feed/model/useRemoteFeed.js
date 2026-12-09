import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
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
  const [retryVersion, setRetryVersion] = useState(0)
  const request = useMemo(() => ({ viewerId: activeViewerId, itemType, limit, retryVersion }), [activeViewerId, itemType, limit, retryVersion])
  const [state, setState] = useState(null)
  const visibleState = state?.request === request ? state.feed : emptyFeedState(activeViewerId)
  const generationRef = useRef(0)
  const loadingGenerationRef = useRef(null)
  const requestsRef = useRef(new Set())

  useEffect(() => {
    if (request.viewerId === null) return undefined
    const generation = ++generationRef.current
    let active = true
    loadingGenerationRef.current = null

    const requests = requestsRef.current
    const controller = new AbortController()
    requests.add(controller)
    getFeed({ itemType: request.itemType, limit: request.limit, signal: controller.signal })
      .then(page => active && generation === generationRef.current && setState({ request, feed: {
        ...emptyFeedState(request.viewerId),
        status: 'ready',
        items: page.items ?? [],
        nextCursor: page.nextCursor ?? null,
        hasMore: Boolean(page.hasMore && page.nextCursor),
      } }))
      .catch(error => active && generation === generationRef.current && setState({ request, feed: {
        ...emptyFeedState(request.viewerId),
        status: 'error',
        error,
      } }))
      .finally(() => requests.delete(controller))

    return () => {
      active = false
      if (generationRef.current === generation) generationRef.current += 1
      requests.forEach(controller => controller.abort())
      requests.clear()
    }
  }, [request])

  const loadMore = useCallback(() => {
    if (state?.request !== request || state.feed.status !== 'ready' || !state.feed.hasMore || !state.feed.nextCursor || loadingGenerationRef.current === generationRef.current) return
    const generation = generationRef.current
    const cursor = state.feed.nextCursor
    const controller = new AbortController()
    requestsRef.current.add(controller)
    loadingGenerationRef.current = generation
    const updateFeed = update => setState(current => current?.request === request ? { request, feed: update(current.feed) } : current)
    updateFeed(current => ({ ...current, isLoadingMore: true, loadMoreError: null }))
    getFeed({ itemType: request.itemType, limit: request.limit, cursor, signal: controller.signal })
      .then(page => {
        if (generation !== generationRef.current) return
        updateFeed(current => appendFeedPage(current, page))
      })
      .catch(error => {
        if (generation === generationRef.current) updateFeed(current => ({ ...current, isLoadingMore: false, loadMoreError: error }))
      })
      .finally(() => {
        requestsRef.current.delete(controller)
        if (loadingGenerationRef.current === generation) loadingGenerationRef.current = null
      })
  }, [request, state])

  const retry = useCallback(() => setRetryVersion(version => version + 1), [])
  return { ...visibleState, loadMore, retry }
}
