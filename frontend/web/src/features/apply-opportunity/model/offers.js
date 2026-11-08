import { OFFER_STATUS } from '@/shared/constants'

export function addLocalOffer(applications, opportunity, offer) {
  if (applications.some(item => item.opportunityId === opportunity.id)) return applications
  return [{
    ...offer,
    id: crypto.randomUUID(),
    opportunityId: opportunity.id,
    title: opportunity.title,
    status: OFFER_STATUS.PENDING,
    appliedAgo: 'Applied just now',
  }, ...applications]
}
