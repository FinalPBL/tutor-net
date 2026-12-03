import { api } from '@/shared/api'

// Marketplace Service (FR-06) through the shared Axios client and the single VITE_API_URL.
// Contract verified live in Phase 2A: docs/integration/marketplace-service.md.
const OPPORTUNITIES = '/api/v1/opportunities'

export async function createOpportunity(body, { signal } = {}) {
  return (await api.post(OPPORTUNITIES, body, { signal })).data
}

export async function getOpportunity(id, { signal } = {}) {
  return (await api.get(`${OPPORTUNITIES}/${encodeURIComponent(id)}`, { signal })).data
}

export async function listMyOpportunities({ signal } = {}) {
  return (await api.get(`${OPPORTUNITIES}/mine`, { signal })).data
}

// PUT replaces the whole opportunity (same body as create); owner LEARNER, OPEN only (409 otherwise).
export async function updateOpportunity(id, body, { signal } = {}) {
  return (await api.put(`${OPPORTUNITIES}/${encodeURIComponent(id)}`, body, { signal })).data
}

// Owner LEARNER, OPEN only; pending offers become REJECTED on the server.
export async function cancelOpportunity(id, { signal } = {}) {
  return (await api.post(`${OPPORTUNITIES}/${encodeURIComponent(id)}/cancel`, undefined, { signal })).data
}

// OPEN requests, newest first, as a bare array (size 1–50). feat/marketplace-service adds the page
// metadata as X-Total-Count / X-Has-Next headers; without them (older server) a page shorter than
// `size` is the last one. Returns { items, hasNext (null when unknown), total (null when unknown) }.
export const OPEN_PAGE_SIZE = 20
export async function listOpenOpportunities({ page = 0, size = OPEN_PAGE_SIZE, subjectId = null, gradeId = null, signal } = {}) {
  const params = { page, size, ...(subjectId && { subjectId }), ...(gradeId && { gradeId }) }
  const response = await api.get(OPPORTUNITIES, { params, signal })
  const hasNext = response.headers?.['x-has-next']
  const total = Number.parseInt(response.headers?.['x-total-count'], 10)
  return { items: response.data, hasNext: hasNext === 'true' ? true : hasNext === 'false' ? false : null, total: Number.isFinite(total) ? total : null }
}

// Offers. A TUTOR submits (message only) and lists their own; the owner LEARNER lists, accepts
// (creates a learning relationship, closes the request) or rejects.
export async function submitOffer(opportunityId, message, { signal } = {}) {
  return (await api.post(`${OPPORTUNITIES}/${encodeURIComponent(opportunityId)}/offers`, message ? { message } : {}, { signal })).data
}
export async function listOpportunityOffers(opportunityId, { signal } = {}) {
  return (await api.get(`${OPPORTUNITIES}/${encodeURIComponent(opportunityId)}/offers`, { signal })).data
}
export async function listMyOffers({ signal } = {}) {
  return (await api.get('/api/v1/offers/mine', { signal })).data
}
export async function acceptOffer(offerId, { signal } = {}) {
  return (await api.post(`/api/v1/offers/${encodeURIComponent(offerId)}/accept`, undefined, { signal })).data
}
export async function rejectOffer(offerId, { signal } = {}) {
  return (await api.post(`/api/v1/offers/${encodeURIComponent(offerId)}/reject`, undefined, { signal })).data
}
export async function listMyRelationships({ signal } = {}) {
  return (await api.get('/api/v1/learning-relationships/mine', { signal })).data
}
