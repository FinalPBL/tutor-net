import { keepPreviousData, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { tokenStore } from '@/shared/api'
import { getSessionUserId, useSessionUserId } from '@/entities/profile'


// Every admin cache entry lives under ['admin', <session user id>, ...] and is dropped when the
// session changes, so another account never sees what an administrator loaded.
export const adminKeys = Object.freeze({
  all: ['admin'],
  scope: userId => ['admin', userId],
})
export function bindAdminSession(queryClient) {
  let subject = getSessionUserId()
  return tokenStore.subscribe(cause => {
    const next = getSessionUserId()
    if ((cause === 'storage' || cause === 'rotate') && next === subject) return
    subject = next
    queryClient.cancelQueries({ queryKey: adminKeys.all })
    queryClient.removeQueries({ queryKey: adminKeys.all })
  })
}

const noClientRetry = (count, error) => count < 1 && !(error?.response?.status >= 400 && error?.response?.status < 500)

// One read: `key` is appended to the session scope; `fn` receives the AbortSignal.
export function useAdminQuery(key, fn, { enabled = true, paged = false } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: [...adminKeys.scope(userId), ...key],
    queryFn: ({ signal }) => fn(signal),
    enabled: Boolean(userId) && enabled,
    retry: noClientRetry,
    placeholderData: paged ? keepPreviousData : undefined,
  })
}

// One write: never retried; on success the listed key prefixes are refetched.
export function useAdminMutation(fn, invalidate = []) {
  const client = useQueryClient()
  const userId = useSessionUserId()
  return useMutation({
    mutationFn: fn,
    retry: false,
    onSuccess: () => Promise.all(invalidate.map(key => client.invalidateQueries({ queryKey: [...adminKeys.scope(userId), ...key] }))),
  })
}

