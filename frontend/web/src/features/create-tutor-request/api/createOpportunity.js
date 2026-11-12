import { tokenStore } from '@/shared/api'

export async function createOpportunity(opportunity) {
  if (!tokenStore.access) return opportunity
  const error = new Error('Marketplace request creation is blocked until fee, description, teaching-mode and location semantics are approved.')
  error.code = 'BACKEND_CONTRACT_GAP'
  throw error
}
