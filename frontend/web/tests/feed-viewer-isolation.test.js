import { afterEach, beforeEach, describe, expect, test, vi } from 'vitest'

const hookRuntime = vi.hoisted(() => ({
  cursor: 0,
  slots: [],
  pendingEffects: [],
  scheduleRender: null,
}))

vi.mock('react', async importOriginal => {
  const actual = await importOriginal()
  const sameDependencies = (left, right) => left && right && left.length === right.length && left.every((value, index) => Object.is(value, right[index]))

  return {
    ...actual,
    useState(initialValue) {
      const index = hookRuntime.cursor++
      const slot = hookRuntime.slots[index] ?? (hookRuntime.slots[index] = {
        value: typeof initialValue === 'function' ? initialValue() : initialValue,
      })
      return [slot.value, nextValue => {
        slot.value = typeof nextValue === 'function' ? nextValue(slot.value) : nextValue
        hookRuntime.scheduleRender?.()
      }]
    },
    useRef(initialValue) {
      const index = hookRuntime.cursor++
      const slot = hookRuntime.slots[index] ?? (hookRuntime.slots[index] = { value: { current: initialValue } })
      return slot.value
    },
    useMemo(compute, dependencies) {
      const index = hookRuntime.cursor++
      const slot = hookRuntime.slots[index] ?? (hookRuntime.slots[index] = {})
      if (!sameDependencies(slot.dependencies, dependencies)) {
        slot.value = compute()
        slot.dependencies = dependencies
      }
      return slot.value
    },
    useCallback(callback, dependencies) {
      const index = hookRuntime.cursor++
      const slot = hookRuntime.slots[index] ?? (hookRuntime.slots[index] = {})
      if (!sameDependencies(slot.dependencies, dependencies)) {
        slot.callback = callback
        slot.dependencies = dependencies
      }
      return slot.callback
    },
    useEffect(effect, dependencies) {
      const index = hookRuntime.cursor++
      const slot = hookRuntime.slots[index] ?? (hookRuntime.slots[index] = {})
      if (!sameDependencies(slot.dependencies, dependencies)) {
        hookRuntime.pendingEffects.push({ slot, effect, dependencies })
      }
    },
  }
})

vi.mock('@/features/feed/api/feedApi', () => ({ getFeed: vi.fn() }))
vi.mock('@/features/feed/api/hiddenPostsApi', () => ({ getHiddenPostIds: vi.fn(), hidePostRemote: vi.fn() }))

import { getFeed } from '@/features/feed/api/feedApi'
import { getHiddenPostIds, hidePostRemote } from '@/features/feed/api/hiddenPostsApi'
import { tokenStore } from '@/shared/api'
import { getSessionUserId } from '@/entities/profile/model/profileQueries'
import { useRemoteFeed } from '@/features/feed/model/useRemoteFeed'

const ACTOR_A = '11111111-1111-4111-8111-111111111111'
const ACTOR_B = '22222222-2222-4222-8222-222222222222'
const jwtFor = sub => `header.${btoa(JSON.stringify({ sub }))}.signature`

function deferred() {
  let resolve
  let reject
  const promise = new Promise((resolvePromise, rejectPromise) => {
    resolve = resolvePromise
    reject = rejectPromise
  })
  return { promise, resolve, reject }
}

function renderHook(initialProps) {
  let props = initialProps
  let current
  let mounted = true
  let renderQueued = false

  const commitEffects = () => {
    const effects = hookRuntime.pendingEffects
    hookRuntime.pendingEffects = []
    effects.forEach(({ slot, effect, dependencies }) => {
      slot.cleanup?.()
      slot.dependencies = dependencies
      slot.cleanup = effect()
    })
  }

  const FeedHarness = (commit = true) => {
    hookRuntime.cursor = 0
    hookRuntime.pendingEffects = []
    current = useRemoteFeed(props)
    if (commit) commitEffects()
  }

  hookRuntime.scheduleRender = () => {
    if (renderQueued || !mounted) return
    renderQueued = true
    queueMicrotask(() => {
      renderQueued = false
      if (mounted) FeedHarness()
    })
  }
  FeedHarness()

  return {
    get current() { return current },
    rerender(nextProps, { commit = true } = {}) {
      props = nextProps
      FeedHarness(commit)
    },
    commitEffects,
    unmount() {
      mounted = false
      hookRuntime.slots.forEach(slot => slot.cleanup?.())
      hookRuntime.scheduleRender = null
    },
  }
}

async function flushHookUpdates() {
  for (let index = 0; index < 8; index += 1) await Promise.resolve()
}

describe('useRemoteFeed viewer isolation and retry', () => {
  let hook
  let storedAccessToken

  beforeEach(() => {
    hookRuntime.cursor = 0
    hookRuntime.slots = []
    hookRuntime.pendingEffects = []
    hookRuntime.scheduleRender = null
    vi.resetAllMocks()
    storedAccessToken = jwtFor(ACTOR_A)
    vi.stubGlobal('localStorage', {
      getItem: key => key === 'access_token' ? storedAccessToken : null,
      setItem: (key, value) => { if (key === 'access_token') storedAccessToken = value },
      removeItem: key => { if (key === 'access_token') storedAccessToken = null },
    })
    tokenStore.set(jwtFor(ACTOR_A), null)
  })

  afterEach(() => {
    hook?.unmount()
    hook = null
    tokenStore.clear()
    vi.unstubAllGlobals()
  })

  test('does not fetch a feed for a viewer different from the bearer subject', () => {
    hook = renderHook({ itemType: 'SOCIAL_POST', viewerId: ACTOR_B })

    expect(hook.current.status).toBe('ready')
    expect(hook.current.items).toEqual([])
    expect(getFeed).not.toHaveBeenCalled()
    expect(getHiddenPostIds).not.toHaveBeenCalled()
  })

  test('clears the prior viewer and ignores an aborted page reply after account switch and logout', async () => {
    const requests = []
    getFeed.mockImplementation(args => {
      const request = deferred()
      requests.push({ args, ...request })
      return request.promise
    })

    hook = renderHook({ itemType: 'SOCIAL_POST', limit: 20, viewerId: ACTOR_A })
    requests[0].resolve({ items: [{ itemId: 'a-1' }], nextCursor: 'a-next', hasMore: true })
    await flushHookUpdates()
    expect(hook.current.items).toEqual([{ itemId: 'a-1' }])

    hook.current.loadMore()
    await flushHookUpdates()
    expect(requests[1].args.cursor).toBe('a-next')

    tokenStore.set(jwtFor(ACTOR_B), null)
    hook.rerender({ itemType: 'SOCIAL_POST', limit: 20, viewerId: ACTOR_B }, { commit: false })
    expect(hook.current.items).toEqual([])
    expect(hook.current.status).toBe('loading')
    hook.commitEffects()
    expect(requests[1].args.signal.aborted).toBe(true)

    requests[1].resolve({ items: [{ itemId: 'a-2' }], nextCursor: null, hasMore: false })
    await flushHookUpdates()
    expect(hook.current.items).toEqual([])

    requests[2].resolve({ items: [{ itemId: 'b-1' }], nextCursor: 'b-next', hasMore: true })
    await flushHookUpdates()
    expect(hook.current.items).toEqual([{ itemId: 'b-1' }])

    hook.current.loadMore()
    await flushHookUpdates()
    tokenStore.clear()
    hook.rerender({ itemType: 'SOCIAL_POST', limit: 20, viewerId: null }, { commit: false })
    expect(hook.current.items).toEqual([])
    hook.commitEffects()
    expect(requests[3].args.signal.aborted).toBe(true)
    expect(getFeed).toHaveBeenCalledTimes(4)

    requests[3].resolve({ items: [{ itemId: 'b-2' }], nextCursor: null, hasMore: false })
    await flushHookUpdates()
    expect(hook.current.items).toEqual([])
    expect(hook.current.hasMore).toBe(false)
  })

  test('retries an initial Feed failure and displays the loaded page', async () => {
    const first = deferred()
    const retry = deferred()
    getFeed.mockReturnValueOnce(first.promise).mockReturnValueOnce(retry.promise)

    hook = renderHook({ itemType: 'SOCIAL_POST', limit: 20, viewerId: ACTOR_A })
    first.reject(new Error('offline'))
    await flushHookUpdates()
    expect(hook.current.status).toBe('error')

    hook.current.retry()
    await flushHookUpdates()
    expect(getFeed).toHaveBeenCalledTimes(2)
    retry.resolve({ items: [{ itemId: 'a-1' }], nextCursor: null, hasMore: false })
    await flushHookUpdates()
    expect(hook.current.status).toBe('ready')
    expect(hook.current.items).toEqual([{ itemId: 'a-1' }])
  })

  test('loads actor hidden IDs before rendering and filters every page', async () => {
    const hidden = deferred()
    const first = deferred()
    const second = deferred()
    getHiddenPostIds.mockReturnValue(hidden.promise)
    getFeed.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    hook = renderHook({ itemType: 'SOCIAL_POST', viewerId: ACTOR_A })

    first.resolve({ items: [{ itemId: 'feed-visible-1', sourceId: 'post-visible-1' }, { itemId: 'feed-hidden-1', sourceId: 'post-hidden-1' }], nextCursor: 'next', hasMore: true })
    await flushHookUpdates()
    expect(hook.current.status).toBe('loading')
    expect(hook.current.items).toEqual([])

    hidden.resolve(['post-hidden-1'])
    await flushHookUpdates()
    expect(hook.current.items).toEqual([{ itemId: 'feed-visible-1', sourceId: 'post-visible-1' }])

    hook.current.loadMore()
    second.resolve({ items: [{ itemId: 'feed-hidden-1', sourceId: 'post-hidden-1' }, { itemId: 'feed-visible-2', sourceId: 'post-visible-2' }], nextCursor: null, hasMore: false })
    await flushHookUpdates()
    expect(hook.current.items).toEqual([{ itemId: 'feed-visible-1', sourceId: 'post-visible-1' }, { itemId: 'feed-visible-2', sourceId: 'post-visible-2' }])
  })

  test('ignores a stale hidden-list response after actor switch', async () => {
    const hiddenA = deferred()
    const hiddenB = deferred()
    getHiddenPostIds.mockReturnValueOnce(hiddenA.promise).mockReturnValueOnce(hiddenB.promise)
    getFeed.mockResolvedValue({ items: [{ itemId: 'shared-post' }], nextCursor: null, hasMore: false })
    hook = renderHook({ itemType: 'SOCIAL_POST', viewerId: ACTOR_A })
    tokenStore.set(jwtFor(ACTOR_B), null)
    hook.rerender({ itemType: 'SOCIAL_POST', viewerId: ACTOR_B }, { commit: false })
    hook.commitEffects()

    hiddenA.resolve(['shared-post'])
    await flushHookUpdates()
    expect(hook.current.items).toEqual([])

    hiddenB.resolve([])
    await flushHookUpdates()
    expect(hook.current.items).toEqual([{ itemId: 'shared-post' }])
  })

  test('rejects hide when the actor changes before mutation dispatch', async () => {
    tokenStore.set(jwtFor(ACTOR_A), null)
    getHiddenPostIds.mockResolvedValue([])
    getFeed.mockResolvedValue({ items: [{ itemId: 'feed-post', sourceId: 'post-id' }], nextCursor: null, hasMore: false })
    hook = renderHook({ itemType: 'SOCIAL_POST', viewerId: ACTOR_A })
    await flushHookUpdates()

    const pendingHide = hook.current.hidePost('post-id')
    tokenStore.set(jwtFor(ACTOR_B), null)
    await expect(pendingHide).rejects.toMatchObject({ code: 'STALE_HIDE_SESSION' })
    expect(hidePostRemote).not.toHaveBeenCalled()
  })

  test('passes the initiating epoch to the hide request boundary', async () => {
    tokenStore.set(jwtFor(ACTOR_A), null)
    getHiddenPostIds.mockResolvedValue([])
    getFeed.mockResolvedValue({ items: [{ itemId: 'feed-post', sourceId: 'post-id' }], nextCursor: null, hasMore: false })
    hidePostRemote.mockResolvedValue(undefined)
    hook = renderHook({ itemType: 'SOCIAL_POST', viewerId: getSessionUserId() })
    await flushHookUpdates()

    await hook.current.hidePost('post-id')
    expect(hidePostRemote).toHaveBeenCalledWith('post-id', { expectedEpoch: expect.any(Number) })
  })

  test('hides the prior page immediately when the same viewer changes feed filters', async () => {
    const first = deferred()
    const second = deferred()
    getFeed.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    hook = renderHook({ itemType: 'SOCIAL_POST', viewerId: ACTOR_A })
    first.resolve({ items: [{ itemId: 'post' }], nextCursor: 'next', hasMore: true })
    await flushHookUpdates()

    hook.rerender({ itemType: 'TUTORING_OPPORTUNITY', viewerId: ACTOR_A }, { commit: false })
    expect(hook.current.status).toBe('loading')
    expect(hook.current.items).toEqual([])
    hook.current.loadMore()
    expect(getFeed).toHaveBeenCalledTimes(1)

    hook.commitEffects()
    second.resolve({ items: [{ itemId: 'opportunity' }], nextCursor: null, hasMore: false })
    await flushHookUpdates()
    expect(hook.current.items).toEqual([{ itemId: 'opportunity' }])
  })
})
