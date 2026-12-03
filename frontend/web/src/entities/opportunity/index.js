export { getRecommendedOpportunities, getApplications, getApplication, getAcceptedOffer, getApplicationStatus, validateAcceptedOffers } from '@/entities/opportunity/api/opportunityApi'
export { getOpportunityViewState } from '@/entities/opportunity/model/getOpportunityViewState'
export { getApplicantCount } from '@/entities/opportunity/model/getApplicantCount'
export { addOffer, getOffers, initializeOffers, useOffers, withdrawOffer } from '@/entities/opportunity/model/offerStore'
export { getApplicationSummary, sortApplicationsBySentTime } from '@/entities/opportunity/model/applicationSelectors'

export { getProfileMatch } from '@/entities/opportunity/model/getProfileMatch'
export { isOpportunitySaved, toggleOpportunitySaved, useSavedOpportunity } from '@/entities/opportunity/model/savedOpportunityStore'

export { OpportunityCardBody } from '@/entities/opportunity/ui/OpportunityCardBody'

export { addOpportunity, closeOpportunity, getOpportunities, initializeOpportunities, updateOpportunity, useOpportunities } from '@/entities/opportunity/model/opportunityStore'

// Marketplace Service (real API).
export * as marketplaceApi from '@/entities/opportunity/api/marketplaceApi'
export { MARKETPLACE_TEACHING_MODES, MARKETPLACE_STATUS, MARKETPLACE_DAYS, MARKETPLACE_LIMITS, toContractTeachingMode, fromContractTeachingMode, teachingModeFields, toCreateOpportunityRequest, toUpdateOpportunityRequest, normalizeOpportunity, MARKETPLACE_OFFER_STATUS, normalizeOffer, normalizeRelationship } from '@/entities/opportunity/model/marketplaceContract'
export { isDuplicateOfferError, MARKETPLACE_ERROR_CODES, getMarketplaceFieldErrors, mapOpportunityFieldErrors, getCreateOpportunityErrorMessage, getMyOpportunitiesErrorMessage, getUpdateOpportunityErrorMessage, getCancelOpportunityErrorMessage, isStaleOpportunityError, isAbortedRequest, getOfferErrorMessage, getMarketplaceLoadErrorMessage } from '@/entities/opportunity/model/marketplaceErrors'
export { marketplaceKeys, bindMarketplaceSession, useCreateOpportunity, useMyOpportunities, useUpdateOpportunity, useCancelOpportunity, useOpenOpportunities, useOpportunity, useMyOffers, useOpportunityOffers, useOffersForOpportunities, useMyRelationships, useSubmitOffer, useAcceptOffer, useRejectOffer } from '@/entities/opportunity/model/marketplaceQueries'
export { STATUS_LABELS, statusLabel, formatFee, formatLocation, formatCreated, describeRequest, matchesSearch, toFilterableRequest, toServerFilters } from '@/entities/opportunity/model/opportunityView'
export { LearningRelationshipsCard } from '@/entities/opportunity/ui/LearningRelationshipsCard'
export { groupRelationshipsByPerson, relationshipPartnerId, relationshipsAs, partnerAnchor } from '@/entities/opportunity/model/relationshipView'

export { RequestHeading, RequestMetadata, RequestFooter } from './ui/RequestPresentation'
