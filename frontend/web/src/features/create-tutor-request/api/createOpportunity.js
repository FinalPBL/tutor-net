import { api } from '@/shared/api'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

export function toMarketplacePayload(opportunity) {
  if (!UUID.test(opportunity.subjectId ?? '') || !UUID.test(opportunity.gradeId ?? '')) {
    throw Object.assign(new Error('Marketplace requests require Skill catalog UUIDs.'), { code: 'INVALID_CATALOG_ID' })
  }
  const min = Number(opportunity.rate?.min)
  const max = Number(opportunity.rate?.max)
  if (!Number.isFinite(min) || min !== max) {
    throw Object.assign(new Error('Marketplace requests support one feeAmount, not a budget range.'), { code: 'UNSUPPORTED_BUDGET_RANGE' })
  }
  const feeUnit = { session: 'SESSION', hour: 'HOUR', month: 'MONTH' }[opportunity.rate?.unit]
  if (!feeUnit) throw Object.assign(new Error('Marketplace feeUnit is required for a feeAmount.'), { code: 'INVALID_FEE_UNIT' })
  const teachingMode = opportunity.teachingMode === 'HYBRID' ? 'BOTH' : opportunity.teachingMode
  if (!['ONLINE', 'OFFLINE', 'BOTH'].includes(teachingMode)) throw new Error('Marketplace teachingMode is invalid.')
  return {
    subjectId: opportunity.subjectId,
    gradeId: opportunity.gradeId,
    title: opportunity.title,
    description: opportunity.description?.trim() || 'Tutor request',
    teachingMode,
    feeAmount: min,
    feeUnit,
    feeNegotiable: false,
    timePreferences: opportunity.preferredTimes ?? [],
  }
}

export async function createOpportunity(opportunity, { request = api } = {}) {
  const payload = toMarketplacePayload(opportunity)
  const response = opportunity.id
    ? await request.put(`/api/v1/opportunities/${encodeURIComponent(opportunity.id)}`, payload)
    : await request.post('/api/v1/opportunities', payload)
  if (!UUID.test(response.data?.id ?? '') || (opportunity.id && response.data.id !== opportunity.id)) {
    throw new Error('Marketplace returned an invalid opportunity ID.')
  }
  return response.data
}
