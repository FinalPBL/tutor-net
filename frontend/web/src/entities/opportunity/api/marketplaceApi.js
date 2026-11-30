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
