import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import { getFeed } from '@/features/feed/api/feedApi'
import { getHiddenPostIds, hidePostRemote } from '@/features/feed/api/hiddenPostsApi'
import { tokenStore } from '@/shared/api'
import { getSessionUserId } from '@/entities/profile/model/profileQueries'

function filterHidden(items, hiddenPostIds) {
  const hidden = new Set(hiddenPostIds ?? [])
  return (Array.isArray(items) ? items : []).filter(item => !hidden.has(item?.sourceId))
}

export function appendFeedPage(current, page, hiddenPostIds = current.hiddenPostIds) {
  const seen = new Set()
  const items = [...(current.items ?? []), ...filterHidden(page.items, hiddenPostIds)].filter(item => {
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
    hiddenPostIds: hiddenPostIds ?? [],
    hideError: null,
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
    Promise.all([getHiddenPostIds({ signal: controller.signal }), getFeed({ itemType: request.itemType, limit: request.limit, signal: controller.signal })])
      .then(([hiddenPostIds, page]) => active && generation === generationRef.current && setState({ request, feed: {
        ...emptyFeedState(request.viewerId),
        status: 'ready',
        items: filterHidden(page.items, hiddenPostIds),
        nextCursor: page.nextCursor ?? null,
        hasMore: Boolean(page.hasMore && page.nextCursor),
        hiddenPostIds,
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
        updateFeed(current => appendFeedPage(current, page, current.hiddenPostIds))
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
  const hidePost = useCallback((postId) => {
    const generation = generationRef.current
    const actorId = request.viewerId
    const epoch = tokenStore.epoch
    return Promise.resolve().then(() => {
      if (tokenStore.epoch !== epoch || getSessionUserId() !== actorId) {
        const error = new Error('Your session changed. Hide was not sent.')
        error.code = 'STALE_HIDE_SESSION'
        throw error
      }
      return hidePostRemote(postId, { expectedEpoch: epoch })
    }).then(() => {
      if (generation !== generationRef.current) return
      setState(current => current?.request === request ? { request, feed: {
        ...current.feed,
        items: current.feed.items.filter(item => item?.sourceId !== postId),
        hiddenPostIds: [...new Set([...current.feed.hiddenPostIds, postId])],
        hideError: null,
      } } : current)
    }).catch(error => {
      if (generation === generationRef.current) setState(current => current?.request === request ? { request, feed: { ...current.feed, hideError: error } } : current)
      throw error
    })
  }, [request])
  return { ...visibleState, loadMore, retry, hidePost }
}
