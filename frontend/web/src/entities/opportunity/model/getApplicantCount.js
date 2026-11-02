import { OFFER_STATUS } from '@/shared/constants'

export function getApplicantCount(opportunity, offers = []) {
  const hasOffer = Array.isArray(offers)
    ? offers.some(item => item.opportunityId === opportunity.id && item.status !== OFFER_STATUS.WITHDRAWN)
    : Boolean(offers && offers.status !== OFFER_STATUS.WITHDRAWN)
  return hasOffer ? opportunity.applicantCount : Math.max(0, opportunity.applicantCount - 1)
}
