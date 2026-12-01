import { MARKETPLACE_OFFER_STATUS } from '@/entities/opportunity/model/marketplaceContract'

// Moved to the opportunity entity (shared with Find Requests and My Applications).
export { STATUS_LABELS, statusLabel, formatFee, formatLocation, formatCreated, describeRequest, matchesSearch } from '@/entities/opportunity/model/opportunityView'

// Offer counts of one request: total, PENDING, and the accepted offer (if any).
export function summarizeOffers(offers) {
  const list = offers ?? []
  return {
    total: list.length,
    pending: list.filter(offer => offer.status === MARKETPLACE_OFFER_STATUS.PENDING).length,
    accepted: list.find(offer => offer.status === MARKETPLACE_OFFER_STATUS.ACCEPTED) ?? null,
  }
}
