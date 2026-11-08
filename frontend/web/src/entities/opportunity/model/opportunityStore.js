import { useSyncExternalStore } from 'react'

let opportunities = null
const EMPTY = []
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }

export function initializeOpportunities(initial) {
  if (opportunities === null) opportunities = initial
}
export const getOpportunities = () => opportunities ?? EMPTY
export function addOpportunity(opportunity) {
  opportunities = [opportunity, ...getOpportunities()]
  listeners.forEach(listener => listener())
  return opportunity
}
export const useOpportunities = () => useSyncExternalStore(subscribe, getOpportunities, getOpportunities)
