export function getApplicantCount(opportunity, offers = []) {
  const hasOffer = Array.isArray(offers)
    ? offers.some(item => item.opportunityId === opportunity.id)
    : Boolean(offers)
  return hasOffer ? opportunity.applicantCount : Math.max(0, opportunity.applicantCount - 1)
}
