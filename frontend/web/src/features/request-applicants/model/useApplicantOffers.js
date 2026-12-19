import { useInfiniteQuery, useMutation } from '@tanstack/react-query'
import { useSyncExternalStore } from 'react'
import { getOpportunityOffersPage, saveOpportunityOffer, unsaveOpportunityOffer, OPPORTUNITY_OFFERS_PAGE_SIZE } from '@/entities/opportunity'
import { getSessionUserId, useSessionUserId } from '@/entities/profile/model/profileQueries'
import { tokenStore } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'

export const APPLICANT_OFFERS_QUERY_ROOT = 'marketplace-applicant-offers'

let applicantOfferSubject = getSessionUserId()
tokenStore.subscribe(cause => {
  const nextSubject = getSessionUserId()
  if ((cause === 'rotate' || cause === 'storage') && nextSubject === applicantOfferSubject) return
  applicantOfferSubject = nextSubject
  queryClient.cancelQueries({ queryKey: [APPLICANT_OFFERS_QUERY_ROOT] })
  queryClient.removeQueries({ queryKey: [APPLICANT_OFFERS_QUERY_ROOT] })
})

export function applicantOffersQueryKey(userId, sessionEpoch, opportunityId) {
  return [APPLICANT_OFFERS_QUERY_ROOT, userId, sessionEpoch, opportunityId]
}

export function useApplicantOffers(opportunityId) {
  const userId = useSessionUserId()
  const sessionEpoch = useSyncExternalStore(tokenStore.subscribe, () => tokenStore.epoch, () => 0)
  const queryKey = applicantOffersQueryKey(userId, sessionEpoch, opportunityId)
  const query = useInfiniteQuery({
    queryKey,
    queryFn: ({ pageParam, signal }) => getOpportunityOffersPage(opportunityId, {
      page: pageParam,
      size: OPPORTUNITY_OFFERS_PAGE_SIZE,
      signal,
      expectedSessionEpoch: sessionEpoch,
    }),
    initialPageParam: 0,
    getNextPageParam: lastPage => lastPage.hasNext && lastPage.page < 10000 ? lastPage.page + 1 : undefined,
    enabled: Boolean(userId),
    retry: false,
  }, queryClient)
  return { ...query, userId, sessionEpoch, queryKey }
}

export function useToggleApplicantSaved({ opportunityId, offerId, savedByLearner, userId, sessionEpoch, queryKey }) {
  return useMutation({
    mutationFn: async () => {
      if (!userId || userId !== getSessionUserId() || sessionEpoch !== tokenStore.epoch) {
        throw Object.assign(new Error('Your session changed. Refresh the applicant list.'), { code: 'SESSION_CHANGED' })
      }
      const config = { __expectedSessionEpoch: sessionEpoch }
      if (savedByLearner) await unsaveOpportunityOffer(opportunityId, offerId, undefined, config)
      else await saveOpportunityOffer(opportunityId, offerId, undefined, config)
      return { nextSaved: !savedByLearner, userId, sessionEpoch }
    },
    onSuccess: ({ nextSaved, userId: savedUserId, sessionEpoch: savedEpoch }) => {
      if (savedUserId !== getSessionUserId() || savedEpoch !== tokenStore.epoch) return
      queryClient.setQueryData(queryKey, current => current && ({
        ...current,
        pages: current.pages.map(page => ({
          ...page,
          items: page.items.map(offer => offer.id === offerId ? { ...offer, savedByLearner: nextSaved } : offer),
        })),
      }))
    },
  }, queryClient)
}
