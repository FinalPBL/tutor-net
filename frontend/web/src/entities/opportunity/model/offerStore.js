import { useSyncExternalStore } from 'react'
import { OFFER_STATUS, OPPORTUNITY_STATUS } from '@/shared/constants'

let applications = null
let applicationsOwner = null
const listeners = new Set()

function notify() {
  listeners.forEach(listener => listener())
}

export function initializeOffers(initialOffers) {
  const owner = initialOffers[0]?.applicantId ?? 'public'
  if (applications === null || applicationsOwner !== owner) {
    applications = initialOffers
    applicationsOwner = owner
  }
  return applications
}

export function getOffers() {
  return applications ?? []
}

export function subscribeOffers(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function addOffer(opportunity, offer) {
  const current = getOffers()
  if (opportunity?.status !== OPPORTUNITY_STATUS.OPEN || current.some(item => item.opportunityId === opportunity.id)) return current

  applications = [{
    ...offer,
    id: crypto.randomUUID(),
    opportunityId: opportunity.id,
    title: opportunity.title,
    status: OFFER_STATUS.PENDING,
    appliedAgo: 'Applied just now',
  }, ...current]
  notify()
  return applications
}

export function withdrawOffer(opportunityId) {
  const current = getOffers()
  const target = current.find(item => item.opportunityId === opportunityId)
  if (!target || target.status !== OFFER_STATUS.PENDING) return current
  const nextApplications = current.map(item => item === target
    ? { ...item, status: OFFER_STATUS.WITHDRAWN, appliedAgo: 'Withdrawn just now' }
    : item)
  applications = nextApplications
  notify()
  return applications
}

export function useOffers(initialOffers = []) {
  initializeOffers(initialOffers)
  return useSyncExternalStore(subscribeOffers, getOffers, getOffers)
}
