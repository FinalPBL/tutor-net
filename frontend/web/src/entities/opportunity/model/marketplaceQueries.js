import { useInfiniteQuery, useMutation, useQueries, useQuery, useQueryClient } from '@tanstack/react-query'
import { tokenStore } from '@/shared/api'
import { getSessionUserId, useSessionUserId } from '@/entities/profile'
import * as marketplaceApi from '@/entities/opportunity/api/marketplaceApi'
import { normalizeOffer, normalizeOpportunity, normalizeRelationship } from '@/entities/opportunity/model/marketplaceContract'
import { isStaleOpportunityError } from '@/entities/opportunity/model/marketplaceErrors'

// Every Marketplace cache entry lives under ['marketplace', <userId>, ...] (token subject, used only
// to scope the cache; the Backend authorizes with the token itself).
export const MARKETPLACE_ROOT = 'marketplace'
export const marketplaceKeys = Object.freeze({
  all: [MARKETPLACE_ROOT],
  user: userId => [MARKETPLACE_ROOT, userId],
  mine: userId => [MARKETPLACE_ROOT, userId, 'opportunities', 'mine'],
  opportunity: (userId, id) => [MARKETPLACE_ROOT, userId, 'opportunities', id],
  open: userId => [MARKETPLACE_ROOT, userId, 'opportunities', 'open'],
  offers: (userId, opportunityId) => [MARKETPLACE_ROOT, userId, 'opportunities', opportunityId, 'offers'],
  myOffers: userId => [MARKETPLACE_ROOT, userId, 'offers', 'mine'],
  relationships: userId => [MARKETPLACE_ROOT, userId, 'learning-relationships', 'mine'],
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
    if ((cause === 'storage' || cause === 'rotate') && next === subject) return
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

// Writes one stored opportunity into the user's cache (detail + the /mine list), then refetches
// /mine so the list always ends up equal to the server.
function storeOpportunity(client, opportunity) {
  const userId = getSessionUserId()
  if (!userId || !opportunity?.id) return
  client.setQueryData(marketplaceKeys.opportunity(userId, opportunity.id), opportunity)
  client.setQueryData(marketplaceKeys.mine(userId), list => (Array.isArray(list) ? list.map(item => (item.id === opportunity.id ? opportunity : item)) : list))
  client.invalidateQueries({ queryKey: marketplaceKeys.mine(userId) })
}
function refreshOnStale(client, error) {
  const userId = getSessionUserId()
  if (userId && isStaleOpportunityError(error)) client.invalidateQueries({ queryKey: marketplaceKeys.mine(userId) })
}

// PUT /api/v1/opportunities/{id} with a full body. Never retried; no mock fallback.
export function useUpdateOpportunity() {
  return useMutation({
    mutationKey: [MARKETPLACE_ROOT, 'update-opportunity'],
    retry: false,
    mutationFn: ({ id, body }) => sessionScoped(signal => marketplaceApi.updateOpportunity(id, body, { signal })).then(normalizeOpportunity),
    onSuccess: (opportunity, _vars, _context, { client }) => storeOpportunity(client, opportunity),
    onError: (error, _vars, _context, { client }) => refreshOnStale(client, error),
  })
}

// POST /api/v1/opportunities/{id}/cancel. Never retried; no mock fallback.
export function useCancelOpportunity() {
  return useMutation({
    mutationKey: [MARKETPLACE_ROOT, 'cancel-opportunity'],
    retry: false,
    mutationFn: id => sessionScoped(signal => marketplaceApi.cancelOpportunity(id, { signal })).then(normalizeOpportunity),
    onSuccess: (opportunity, _id, _context, { client }) => storeOpportunity(client, opportunity),
    onError: (error, _id, _context, { client }) => refreshOnStale(client, error),
  })
}

const noClientRetry = (count, error) => count < 2 && !(error?.response?.status >= 400 && error?.response?.status < 500)
const list = (data, normalize, path) => {
  if (!Array.isArray(data)) throw new Error(`Unexpected response for ${path}`)
  return data.map(normalize).filter(Boolean)
}

// Pages reach the UI as arrays; a request listed on two pages (a newer one shifted the offsets) is
// shown once, on the first.
const openPagesAsArrays = data => {
  const seen = new Set()
  return { ...data, pages: data.pages.map(page => page.items.filter(item => !seen.has(item.id) && seen.add(item.id))) }
}
// FIX-21: new requests from learners appear without a reload: read again on focus and every
// OPEN_REFRESH_MS while the tab is visible (all loaded pages, same filters).
export const OPEN_REFRESH_MS = 30_000

// GET /api/v1/opportunities (OPEN only, newest first), page by page. X-Has-Next says whether there
// is a next page; without it, a page shorter than the page size is the last one. Pages reach the UI
// as plain arrays of requests. `subjectId` / `gradeId` (catalog ids) filter on the server; while a
// new filter loads, the previous list (or the unfiltered list already loaded, which the page also
// filters itself) stays on screen: no blank flash.
export function useOpenOpportunities({ enabled = true, subjectId = null, gradeId = null } = {}) {
  const userId = useSessionUserId()
  const client = useQueryClient()
  const filtered = Boolean(subjectId || gradeId)
  return useInfiniteQuery({
    queryKey: filtered ? [...marketplaceKeys.open(userId), { subjectId, gradeId }] : marketplaceKeys.open(userId),
    placeholderData: previous => previous ?? (filtered ? client.getQueryData(marketplaceKeys.open(userId)) : undefined),
    refetchOnWindowFocus: true,
    refetchInterval: OPEN_REFRESH_MS,
    refetchIntervalInBackground: false,
    staleTime: OPEN_REFRESH_MS / 2,
    enabled: Boolean(userId) && enabled,
    initialPageParam: 0,
    queryFn: async ({ pageParam, signal }) => {
      const { items, hasNext } = await marketplaceApi.listOpenOpportunities({ page: pageParam, subjectId, gradeId, signal })
      return { items: list(items, normalizeOpportunity, '/api/v1/opportunities'), hasNext }
    },
    getNextPageParam: (lastPage, pages) => ((lastPage.hasNext ?? lastPage.items.length === marketplaceApi.OPEN_PAGE_SIZE) ? pages.length : undefined),
    select: openPagesAsArrays,
    retry: noClientRetry,
  })
}

// GET /api/v1/opportunities/{id} (any status, any signed-in role).
export function useOpportunity(id, { enabled = true } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: marketplaceKeys.opportunity(userId, id),
    enabled: Boolean(userId && id) && enabled,
    queryFn: async ({ signal }) => normalizeOpportunity(await marketplaceApi.getOpportunity(id, { signal })),
    retry: noClientRetry,
  })
}

// GET /api/v1/offers/mine (TUTOR).
export function useMyOffers({ enabled = true } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: marketplaceKeys.myOffers(userId),
    enabled: Boolean(userId) && enabled,
    queryFn: async ({ signal }) => list(await marketplaceApi.listMyOffers({ signal }), normalizeOffer, '/api/v1/offers/mine'),
    // FIX-22: an offer sent from another tab or device shows when the tutor comes back here.
    refetchOnWindowFocus: true,
    retry: noClientRetry,
  })
}

// GET /api/v1/opportunities/{id}/offers (owner LEARNER).
// Same cache entry for the request card counts and the request detail page, so opening a
// request after the list does not load its offers again within `staleTime`.
export function useOpportunityOffers(opportunityId, { enabled = true, staleTime = 0 } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: marketplaceKeys.offers(userId, opportunityId),
    enabled: Boolean(userId && opportunityId) && enabled,
    staleTime,
    queryFn: async ({ signal }) => list(await marketplaceApi.listOpportunityOffers(opportunityId, { signal }), normalizeOffer, 'offers'),
    retry: noClientRetry,
  })
}

// The offers of several requests at once (My Requests filter): the same cache entries as
// useOpportunityOffers, so a card and the page never load one request's offers twice.
export function useOffersForOpportunities(opportunityIds, { enabled = true, staleTime = 0 } = {}) {
  const userId = useSessionUserId()
  return useQueries({
    queries: opportunityIds.map(opportunityId => ({
      queryKey: marketplaceKeys.offers(userId, opportunityId),
      enabled: Boolean(userId && opportunityId) && enabled,
      staleTime,
      queryFn: async ({ signal }) => list(await marketplaceApi.listOpportunityOffers(opportunityId, { signal }), normalizeOffer, 'offers'),
      retry: noClientRetry,
    })),
  })
}

// GET /api/v1/learning-relationships/mine (as learner or tutor).
export function useMyRelationships({ enabled = true } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: marketplaceKeys.relationships(userId),
    enabled: Boolean(userId) && enabled,
    queryFn: async ({ signal }) => list(await marketplaceApi.listMyRelationships({ signal }), normalizeRelationship, '/api/v1/learning-relationships/mine'),
    retry: noClientRetry,
  })
}

// POST /api/v1/opportunities/{id}/offers (TUTOR). Never retried (a retry could duplicate the offer).
export function useSubmitOffer() {
  return useMutation({
    mutationKey: [MARKETPLACE_ROOT, 'submit-offer'],
    retry: false,
    mutationFn: ({ opportunityId, message }) => sessionScoped(signal => marketplaceApi.submitOffer(opportunityId, message, { signal })).then(normalizeOffer),
    onSettled: (_offer, _error, _vars, _context, { client }) => {
      const userId = getSessionUserId()
      if (userId) client.invalidateQueries({ queryKey: marketplaceKeys.myOffers(userId) })
    },
  })
}

// Accept (201 relationship; other PENDING offers → REJECTED; request → CLOSED) or reject one offer
// (owner LEARNER). Both refresh every list the decision changes.
function useOfferDecision(kind) {
  return useMutation({
    mutationKey: [MARKETPLACE_ROOT, `${kind}-offer`],
    retry: false,
    mutationFn: ({ offerId }) => sessionScoped(signal => (kind === 'accept' ? marketplaceApi.acceptOffer(offerId, { signal }).then(normalizeRelationship) : marketplaceApi.rejectOffer(offerId, { signal }).then(normalizeOffer))),
    onSettled: (_result, _error, { opportunityId }, _context, { client }) => {
      const userId = getSessionUserId()
      if (!userId) return
      client.invalidateQueries({ queryKey: marketplaceKeys.offers(userId, opportunityId) })
      client.invalidateQueries({ queryKey: marketplaceKeys.mine(userId) })
      client.invalidateQueries({ queryKey: marketplaceKeys.opportunity(userId, opportunityId) })
      client.invalidateQueries({ queryKey: marketplaceKeys.relationships(userId) })
    },
  })
}
export const useAcceptOffer = () => useOfferDecision('accept')
export const useRejectOffer = () => useOfferDecision('reject')
