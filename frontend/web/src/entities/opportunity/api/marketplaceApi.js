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
