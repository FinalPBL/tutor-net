import { MARKETPLACE_STATUS, useMyOffers, useMyOpportunities, useOffersForOpportunities } from '@/entities/opportunity'

const OFFERS_STALE_TIME = 30_000

// The accepted offer of each relationship, found only through the relationship's `acceptedOfferId`
// (the contract has no request id, BE-024). Tutor: GET /offers/mine. Learner: the offers of their
// CLOSED requests (GET /opportunities/mine + /opportunities/{id}/offers, same cache as My Requests).
// When no offer carries that id, nothing is linked: no request, subject or fee is guessed.
export function useAcceptedOffers(role) {
  const tutor = role === 'tutor'
  const myOffers = useMyOffers({ enabled: tutor })
  const mine = useMyOpportunities({ enabled: !tutor })
  const closedIds = tutor ? [] : (mine.data ?? []).filter(request => request.status === MARKETPLACE_STATUS.CLOSED).map(request => request.id)
  const learnerOffers = useOffersForOpportunities(closedIds, { enabled: !tutor, staleTime: OFFERS_STALE_TIME })
  const offers = tutor ? (myOffers.data ?? []) : learnerOffers.flatMap(query => query.data ?? [])
  const byId = new Map(offers.map(offer => [offer.id, offer]))
  const pending = tutor ? myOffers.isPending : (mine.isPending || learnerOffers.some(query => query.isPending && query.fetchStatus !== 'idle'))
  return { byId, isPending: pending }
}
