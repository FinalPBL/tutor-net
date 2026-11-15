import { OFFER_STATUS, OPPORTUNITY_STATUS, CURRENCIES, RATE_UNITS, TUTOR_GRADE_IDS } from '@/shared/constants'
import { getOpportunityViewState } from '@/entities/opportunity/model/getOpportunityViewState'
import { getActiveMockAccountId, getMockAccount } from '@/features/auth-login/model/mockAccounts'
import { isLoggedIn } from '@/entities/session'

const rate = (min, max = min) => ({ min, max, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION })
const APPLICATIONS = [
  { id: 'a-1', applicantId: 'demo-tutor-001', opportunityId: 'opportunity-feed-1', title: 'Math Tutor · Grade 8', appliedAgo: 'Applied 2d ago', rate: rate(150000), message: 'I can help with exam preparation.', status: OFFER_STATUS.ACCEPTED },
  { id: 'a-2', applicantId: 'demo-tutor-001', opportunityId: 'opportunity-feed-3', title: 'English Tutor · Grade 6', appliedAgo: 'Applied 5h ago', rate: rate(120000), message: 'I teach conversational English.', status: OFFER_STATUS.PENDING },
  { id: 'a-3', applicantId: 'demo-tutor-001', opportunityId: 'opportunity-feed-6', title: 'Physics Tutor · Grade 9', appliedAgo: 'Applied 1w ago', rate: rate(180000), message: 'Available on weekends.', status: OFFER_STATUS.REJECTED },
]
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
export const getApplications = () => {
  if (typeof localStorage === 'undefined' || !isLoggedIn()) return APPLICATIONS
  const account = getMockAccount(getActiveMockAccountId())
  return account ? APPLICATIONS.filter(application => application.applicantId === account.id) : APPLICATIONS
}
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
