import { describe, expect, test, vi } from 'vitest'
import * as marketplaceApi from '@/entities/opportunity/api/marketplaceApi'

const opportunityId = '00000000-0000-4000-8000-000000000001'
const offerId = '00000000-0000-4000-8000-000000000002'
const offer = {
  id: offerId,
  opportunityId,
  tutorUserId: '00000000-0000-4000-8000-000000000003',
  message: 'I can help with algebra.',
  status: 'PENDING',
  createdAt: '2026-12-18T09:00:00Z',
  updatedAt: '2026-12-18T09:00:00Z',
  savedByLearner: true,
}

describe('Marketplace applicant offers API', () => {
  test('loads one contract page and indicates another page from a full raw-array response', async () => {
    const request = vi.fn().mockResolvedValue({ data: [offer, { ...offer, id: '00000000-0000-4000-8000-000000000004' }] })
    const signal = new AbortController().signal

    const result = await marketplaceApi.getOpportunityOffersPage(opportunityId, { page: 1, size: 2, signal }, request)

    expect(request).toHaveBeenCalledWith(`/api/v1/opportunities/${opportunityId}/offers`, { params: { page: 1, size: 2 }, signal })
    expect(result).toEqual({ items: [offer, { ...offer, id: '00000000-0000-4000-8000-000000000004' }], page: 1, size: 2, hasNext: true })
  })

  test('saves and unsaves an offer through the request-scoped idempotent endpoints', async () => {
    const put = vi.fn().mockResolvedValue({ status: 204 })
    const remove = vi.fn().mockResolvedValue({ status: 204 })
    const config = { __expectedSessionEpoch: 7 }

    await marketplaceApi.saveOpportunityOffer(opportunityId, offerId, put, config)
    await marketplaceApi.unsaveOpportunityOffer(opportunityId, offerId, remove, config)

    const path = `/api/v1/opportunities/${opportunityId}/offers/${offerId}/save`
    expect(put).toHaveBeenCalledWith(path, undefined, config)
    expect(remove).toHaveBeenCalledWith(path, config)
  })

  test('rejects invalid pagination and malformed applicant pages before exposing data', async () => {
    const request = vi.fn()
    await expect(marketplaceApi.getOpportunityOffersPage(opportunityId, { page: 10001, size: 20 }, request)).rejects.toThrow('Invalid applicant pagination')
    await expect(marketplaceApi.getOpportunityOffersPage(opportunityId, { page: 0, size: 20 }, vi.fn().mockResolvedValue({ data: [{ ...offer, savedByLearner: undefined }] }))).rejects.toMatchObject({ code: 'MARKETPLACE_INVALID_RESPONSE' })
    expect(request).not.toHaveBeenCalled()
  })
})
