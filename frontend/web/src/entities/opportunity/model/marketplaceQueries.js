import { useMutation, useQuery } from '@tanstack/react-query'
import { tokenStore } from '@/shared/api'
import { getSessionUserId, useSessionUserId } from '@/entities/profile'
import * as marketplaceApi from '@/entities/opportunity/api/marketplaceApi'
import { normalizeOpportunity } from '@/entities/opportunity/model/marketplaceContract'

// Every Marketplace cache entry lives under ['marketplace', <userId>, ...] (token subject, used only
// to scope the cache; the Backend authorizes with the token itself).
export const MARKETPLACE_ROOT = 'marketplace'
export const marketplaceKeys = Object.freeze({
  all: [MARKETPLACE_ROOT],
  user: userId => [MARKETPLACE_ROOT, userId],
  mine: userId => [MARKETPLACE_ROOT, userId, 'opportunities', 'mine'],
  opportunity: (userId, id) => [MARKETPLACE_ROOT, userId, 'opportunities', id],
})

const inFlight = new Set()
function sessionScoped(run) {
  const controller = new AbortController()
  inFlight.add(controller)
  return Promise.resolve().then(() => run(controller.signal)).finally(() => inFlight.delete(controller))
}

// A session change aborts Marketplace writes in flight and drops user-scoped Marketplace data.
export function bindMarketplaceSession(queryClient) {
  let subject = getSessionUserId()
  return tokenStore.subscribe(cause => {
    const next = getSessionUserId()
    if (cause === 'storage' && next === subject) return
    subject = next
    for (const controller of inFlight) controller.abort()
    inFlight.clear()
    queryClient.cancelQueries({ queryKey: marketplaceKeys.all })
    queryClient.removeQueries({ queryKey: marketplaceKeys.all })
  })
}

// POST /api/v1/opportunities. Never retried (not idempotent); no mock fallback on failure.
export function useCreateOpportunity() {
  return useMutation({
    mutationKey: [MARKETPLACE_ROOT, 'create-opportunity'],
    retry: false,
    mutationFn: body => sessionScoped(signal => marketplaceApi.createOpportunity(body, { signal })).then(normalizeOpportunity),
    onSuccess: (opportunity, _body, _context, { client }) => {
      const userId = getSessionUserId()
      if (!userId || !opportunity?.id) return
      client.setQueryData(marketplaceKeys.opportunity(userId, opportunity.id), opportunity)
      client.invalidateQueries({ queryKey: marketplaceKeys.mine(userId) })
    },
  })
}

// GET /api/v1/opportunities/mine: every request of the signed-in Learner, all statuses, unpaged
// (the contract returns a bare array). Newest first. Errors stay errors (never an empty list);
// 4xx answers are not retried. `enabled` lets the page skip the call for accounts without the
// Learner role (the Backend would answer 403).
const byNewest = (a, b) => String(b.createdAt ?? '').localeCompare(String(a.createdAt ?? ''))
export function useMyOpportunities({ enabled = true } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: marketplaceKeys.mine(userId),
    enabled: Boolean(userId) && enabled,
    queryFn: async ({ signal }) => {
      const data = await marketplaceApi.listMyOpportunities({ signal })
      if (!Array.isArray(data)) throw new Error('Unexpected response for /api/v1/opportunities/mine')
      return data.map(normalizeOpportunity).filter(Boolean).sort(byNewest)
    },
    retry: (count, error) => count < 2 && !(error?.response?.status >= 400 && error?.response?.status < 500),
  })
}
