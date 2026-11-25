import { useCallback, useSyncExternalStore } from 'react'

let savedOpportunityIds = new Set()
const listeners = new Set()

function notify() {
  listeners.forEach(listener => listener())
}

function subscribe(listener) {
  listeners.add(listener)
  return () => listeners.delete(listener)
}

export function isOpportunitySaved(opportunityId) {
  return Boolean(opportunityId && savedOpportunityIds.has(opportunityId))
}

export function toggleOpportunitySaved(opportunityId) {
  if (!opportunityId) return false
  const next = new Set(savedOpportunityIds)
  if (next.has(opportunityId)) next.delete(opportunityId)
  else next.add(opportunityId)
  savedOpportunityIds = next
  notify()
  return next.has(opportunityId)
}

export function useSavedOpportunity(opportunityId) {
  const getSnapshot = useCallback(() => isOpportunitySaved(opportunityId), [opportunityId])
  const saved = useSyncExternalStore(subscribe, getSnapshot, getSnapshot)
  const toggleSaved = useCallback(() => toggleOpportunitySaved(opportunityId), [opportunityId])
  return [saved, toggleSaved]
}
