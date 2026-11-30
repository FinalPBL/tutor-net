export { getRecommendedOpportunities, getApplications, getApplication, getAcceptedOffer, getApplicationStatus, validateAcceptedOffers } from '@/entities/opportunity/api/opportunityApi'
export { getOpportunityViewState } from '@/entities/opportunity/model/getOpportunityViewState'
export { getApplicantCount } from '@/entities/opportunity/model/getApplicantCount'
export { addOffer, getOffers, initializeOffers, useOffers, withdrawOffer } from '@/entities/opportunity/model/offerStore'
export { getApplicationSummary, sortApplicationsBySentTime } from '@/entities/opportunity/model/applicationSelectors'

export { getProfileMatch } from '@/entities/opportunity/model/getProfileMatch'
export { isOpportunitySaved, toggleOpportunitySaved, useSavedOpportunity } from '@/entities/opportunity/model/savedOpportunityStore'

export { OpportunityCardBody } from '@/entities/opportunity/ui/OpportunityCardBody'

export { addOpportunity, closeOpportunity, getOpportunities, initializeOpportunities, updateOpportunity, useOpportunities } from '@/entities/opportunity/model/opportunityStore'

// Marketplace Service (real API, Phase 2B: create only).
export * as marketplaceApi from '@/entities/opportunity/api/marketplaceApi'
export { MARKETPLACE_TEACHING_MODES, MARKETPLACE_STATUS, MARKETPLACE_DAYS, MARKETPLACE_LIMITS, toContractTeachingMode, fromContractTeachingMode, teachingModeFields, toCreateOpportunityRequest, toUpdateOpportunityRequest, normalizeOpportunity } from '@/entities/opportunity/model/marketplaceContract'
export { MARKETPLACE_ERROR_CODES, getMarketplaceFieldErrors, mapOpportunityFieldErrors, getCreateOpportunityErrorMessage, getMyOpportunitiesErrorMessage, getUpdateOpportunityErrorMessage, getCancelOpportunityErrorMessage, isStaleOpportunityError, isAbortedRequest } from '@/entities/opportunity/model/marketplaceErrors'
export { marketplaceKeys, bindMarketplaceSession, useCreateOpportunity, useMyOpportunities, useUpdateOpportunity, useCancelOpportunity } from '@/entities/opportunity/model/marketplaceQueries'
