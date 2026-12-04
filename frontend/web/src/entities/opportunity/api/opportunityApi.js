import { OFFER_STATUS, OPPORTUNITY_STATUS, TUTOR_GRADE_IDS } from '@/shared/constants'
import { getOpportunityViewState } from '@/entities/opportunity/model/getOpportunityViewState'

export const getRecommendedOpportunities = (posts = [], applications = []) => {
  return posts
    .map(post => post.request)
    .filter(Boolean)
    .filter(item => {
      if (!TUTOR_GRADE_IDS.includes(item.gradeId)) return false
      const offer = applications.find(application => application.opportunityId === item.id)
      return !getOpportunityViewState(item, offer).badgeStatus
  })
}
// No applications endpoint is published in the current Marketplace contract.
// Production therefore renders the honest empty state until that contract exists.
export const getApplications = () => []
export const getApplication = (opportunityId, applications = []) =>
  applications.find(application => application.opportunityId === opportunityId)
export const getApplicationStatus = (postId, applications = []) =>
  getApplication(postId, applications)?.status

export const validateAcceptedOffers = (posts, applications) =>
  applications
    .filter(application => application.status === OFFER_STATUS.ACCEPTED)
    .every(application => posts.some(post => post.request?.id === application.opportunityId && post.request.status === OPPORTUNITY_STATUS.MATCHED))


// Current tutor's application collection is the source; never infer an offer from a budget.
export function getAcceptedOffer(opportunityId, applications = []) {
  const offer = getApplication(opportunityId, applications)
  const rate = offer?.rate
  return offer?.status === OFFER_STATUS.ACCEPTED && rate &&
    Number.isFinite(rate.min) && Number.isFinite(rate.max) && rate.min >= 0 && rate.max >= rate.min &&
    rate.currency && rate.unit ? offer : undefined
}
