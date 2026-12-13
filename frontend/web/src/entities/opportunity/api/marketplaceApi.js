import { api } from '@/shared/api'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i

export async function getOpportunity(opportunityId, request = api.get) {
  if (!UUID.test(opportunityId ?? '')) {
    throw Object.assign(new Error('Opportunity ID must be a UUID.'), { code: 'INVALID_REQUEST_VALUE' })
  }
  const { data } = await request(`/api/v1/opportunities/${opportunityId}`)
  if (data?.id !== opportunityId || !UUID.test(data?.learnerUserId ?? '')) {
    throw Object.assign(new Error('Marketplace returned an invalid opportunity.'), { code: 'DEPENDENCY_UNAVAILABLE' })
  }
  return data
}
