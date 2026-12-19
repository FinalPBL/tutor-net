import { api } from '@/shared/api'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
export const OPPORTUNITY_OFFERS_PAGE_SIZE = 20

function requireOpportunityId(opportunityId) {
  if (!UUID.test(opportunityId ?? '')) {
    throw Object.assign(new Error('Opportunity ID must be a UUID.'), { code: 'INVALID_REQUEST_VALUE' })
  }
}

function requireOfferId(offerId) {
  if (!UUID.test(offerId ?? '')) {
    throw Object.assign(new Error('Offer ID must be a UUID.'), { code: 'INVALID_REQUEST_VALUE' })
  }
}

function validApplicantOffer(offer, opportunityId) {
  return offer && typeof offer === 'object'
    && UUID.test(offer.id ?? '')
    && offer.opportunityId === opportunityId
    && UUID.test(offer.tutorUserId ?? '')
    && typeof offer.message === 'string'
    && typeof offer.status === 'string'
    && typeof offer.createdAt === 'string'
    && typeof offer.updatedAt === 'string'
    && typeof offer.savedByLearner === 'boolean'
}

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

export async function getOpportunityOffersPage(opportunityId, { page = 0, size = OPPORTUNITY_OFFERS_PAGE_SIZE, signal, expectedSessionEpoch } = {}, request = api.get) {
  requireOpportunityId(opportunityId)
  if (!Number.isInteger(page) || page < 0 || page > 10000
    || !Number.isInteger(size) || size < 1 || size > 50) {
    throw new RangeError('Invalid applicant pagination')
  }
  const config = { params: { page, size }, signal }
  if (Number.isSafeInteger(expectedSessionEpoch)) config.__expectedSessionEpoch = expectedSessionEpoch
  const { data } = await request(`/api/v1/opportunities/${opportunityId}/offers`, config)
  if (!Array.isArray(data) || data.some(offer => !validApplicantOffer(offer, opportunityId))) {
    throw Object.assign(new Error('Marketplace returned an invalid applicant page.'), { code: 'MARKETPLACE_INVALID_RESPONSE' })
  }
  return { items: data, page, size, hasNext: data.length === size }
}

function opportunityOfferSavePath(opportunityId, offerId) {
  requireOpportunityId(opportunityId)
  requireOfferId(offerId)
  return `/api/v1/opportunities/${opportunityId}/offers/${offerId}/save`
}

export async function saveOpportunityOffer(opportunityId, offerId, request = api.put, config = {}) {
  await request(opportunityOfferSavePath(opportunityId, offerId), undefined, config)
}

export async function unsaveOpportunityOffer(opportunityId, offerId, request = api.delete, config = {}) {
  await request(opportunityOfferSavePath(opportunityId, offerId), config)
}
