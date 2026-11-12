import { OFFER_STATUS, OPPORTUNITY_STATUS, CURRENCIES, RATE_UNITS, TUTOR_GRADE_IDS } from '@/shared/constants'
import { getOpportunityViewState } from '@/entities/opportunity/model/getOpportunityViewState'
import { api, tokenStore } from '@/shared/api'

export async function createOpportunity(request) {
  if (!tokenStore.access) {
    const error = new Error('Authentication is required to create an opportunity.')
    error.code = 'AUTH_REQUIRED'
    throw error
  }
  if (![request.subjectId, request.gradeId].every(value =>
    typeof value === 'string' && /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i.test(value))) {
    const error = new Error('Marketplace requires published UUID subject and grade identifiers.')
    error.code = 'BACKEND_CONTRACT_GAP'
    throw error
  }
  const { data } = await api.post('/api/v1/opportunities', request)
  return data
}

export async function getMyOpportunities() {
  const { data } = await api.get('/api/v1/opportunities/mine')
  return data
}

export async function getOpenOpportunities({ page = 0, size = 20 } = {}) {
  const { data } = await api.get('/api/v1/opportunities', { params: { page, size } })
  return data
}

const rate = (min, max = min) => ({ min, max, currency: CURRENCIES.VND, unit: RATE_UNITS.SESSION })
const APPLICATIONS = [
  { id: 'a-1', opportunityId: 'opportunity-feed-1', title: 'Math Tutor · Grade 8', appliedAgo: 'Applied 2d ago', rate: rate(150000), message: 'I can help with exam preparation.', status: OFFER_STATUS.ACCEPTED },
  { id: 'a-2', opportunityId: 'opportunity-feed-3', title: 'English Tutor · Grade 6', appliedAgo: 'Applied 5h ago', rate: rate(120000), message: 'I teach conversational English.', status: OFFER_STATUS.PENDING },
  { id: 'a-3', opportunityId: 'opportunity-feed-6', title: 'Physics Tutor · Grade 9', appliedAgo: 'Applied 1w ago', rate: rate(180000), message: 'Available on weekends.', status: OFFER_STATUS.REJECTED },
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
export const getApplications = () => APPLICATIONS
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
