import { useQuery } from '@tanstack/react-query'
import { queryClient as appQueryClient } from '@/shared/api/queryClient'
import * as profileApi from '@/entities/profile/api/profileApi'
import { PROFILE_ROOT, useAvatarImage, useSessionUserId } from '@/entities/profile/model/profileQueries'

// Person cards (name, avatar path, role) of other users from POST /profiles/directory/lookup.
// One cache entry per person, but every id asked for in the same tick goes out in ONE lookup
// (at most 30 ids per request): a feed page of N posts costs one request, not N.
// A person the Profile Service does not return is not visible to the viewer: the card is null and
// nothing is guessed (BE-034; the API does not say why).
export const directoryKey = (viewerId, userId) => [PROFILE_ROOT, viewerId, 'directory', userId]

export function createDirectoryLoader(lookup = profileApi.lookupProfiles, max = profileApi.DIRECTORY_LOOKUP_MAX) {
  let pending = new Map()
  let scheduled = false
  async function flush() {
    scheduled = false
    const batch = pending
    pending = new Map()
    const ids = [...batch.keys()]
    for (let start = 0; start < ids.length; start += max) {
      const chunk = ids.slice(start, start + max)
      try {
        const cards = await lookup(chunk)
        const byId = new Map((Array.isArray(cards) ? cards : []).filter(card => card?.userId).map(card => [card.userId, card]))
        for (const id of chunk) batch.get(id).forEach(waiter => waiter.resolve(byId.get(id) ?? null))
      } catch (error) {
        for (const id of chunk) batch.get(id).forEach(waiter => waiter.reject(error))
      }
    }
  }
  return function load(userId) {
    return new Promise((resolve, reject) => {
      if (!pending.has(userId)) pending.set(userId, [])
      pending.get(userId).push({ resolve, reject })
      if (!scheduled) { scheduled = true; setTimeout(flush, 0) }
    })
  }
}

const loader = createDirectoryLoader()

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

// { card, isPending, failed, retry } for one person. Never for the viewer (use My Profile).
export function usePersonCard(userId, { enabled = true } = {}) {
  const viewerId = useSessionUserId()
  const query = useQuery({
    queryKey: directoryKey(viewerId, userId),
    queryFn: () => loader(userId),
    enabled: enabled && Boolean(viewerId && UUID.test(userId ?? '') && userId !== viewerId),
    staleTime: 5 * 60_000,
    retry: (count, error) => count < 1 && !(error?.response?.status >= 400 && error?.response?.status < 500),
  }, appQueryClient)
  return {
    card: query.data ?? null,
    isPending: query.isPending && query.fetchStatus !== 'idle',
    failed: query.isError,
    retry: () => query.refetch(),
  }
}

// Signed avatar link for a person card (same signed-link handling as My Profile).
export function usePersonAvatar(card) {
  return useAvatarImage(card?.avatarUrl ? { avatarUrl: card.avatarUrl, updatedAt: null } : null)
}
