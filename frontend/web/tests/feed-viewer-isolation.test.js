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

import { getFeed } from '@/features/feed/api/feedApi'
import { useRemoteFeed } from '@/features/feed/model/useRemoteFeed'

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

  beforeEach(() => {
    hookRuntime.cursor = 0
    hookRuntime.slots = []
    hookRuntime.pendingEffects = []
    hookRuntime.scheduleRender = null
    vi.resetAllMocks()
  })

  afterEach(() => {
    hook?.unmount()
    hook = null
  })

  test('clears the prior viewer and ignores an aborted page reply after account switch and logout', async () => {
    const requests = []
    getFeed.mockImplementation(args => {
      const request = deferred()
      requests.push({ args, ...request })
      return request.promise
    })

    hook = renderHook({ itemType: 'SOCIAL_POST', limit: 20, viewerId: 'actor-a' })
    requests[0].resolve({ items: [{ itemId: 'a-1' }], nextCursor: 'a-next', hasMore: true })
    await flushHookUpdates()
    expect(hook.current.items).toEqual([{ itemId: 'a-1' }])

    hook.current.loadMore()
    await flushHookUpdates()
    expect(requests[1].args.cursor).toBe('a-next')

    hook.rerender({ itemType: 'SOCIAL_POST', limit: 20, viewerId: 'actor-b' }, { commit: false })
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

    hook = renderHook({ itemType: 'SOCIAL_POST', limit: 20, viewerId: 'actor-a' })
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

  test('hides the prior page immediately when the same viewer changes feed filters', async () => {
    const first = deferred()
    const second = deferred()
    getFeed.mockReturnValueOnce(first.promise).mockReturnValueOnce(second.promise)
    hook = renderHook({ itemType: 'SOCIAL_POST', viewerId: 'actor-a' })
    first.resolve({ items: [{ itemId: 'post' }], nextCursor: 'next', hasMore: true })
    await flushHookUpdates()

    hook.rerender({ itemType: 'TUTORING_OPPORTUNITY', viewerId: 'actor-a' }, { commit: false })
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
