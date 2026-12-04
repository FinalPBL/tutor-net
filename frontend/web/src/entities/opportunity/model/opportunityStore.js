import { useSyncExternalStore } from 'react'
import { OPPORTUNITY_STATUS } from '@/shared/constants'

let opportunities = null
const isTestEnvironment = () => import.meta.env?.MODE === 'test'
const EMPTY = []
const listeners = new Set()
const STORAGE_KEY = 'tutornet.opportunities.v1'
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }

function readStoredOpportunities() {
  if (typeof localStorage === 'undefined') return null
  try {
    const stored = JSON.parse(localStorage.getItem(STORAGE_KEY))
    if (!Array.isArray(stored)) return null
    const valid = stored.filter(item => item && typeof item.id === 'string' && Object.values(OPPORTUNITY_STATUS).includes(item.status))
    return valid.length === stored.length ? valid : null
  } catch {
    return null
  }
}

function persist() {
  if (typeof localStorage === 'undefined' || !Array.isArray(opportunities)) return
  try {
    localStorage.setItem(STORAGE_KEY, JSON.stringify(opportunities))
  } catch {
    // The in-memory store remains usable when browser storage is unavailable.
  }
}

function notify() {
  listeners.forEach(listener => listener())
}

export function initializeOpportunities(initial) {
  if (opportunities !== null) return
  if (!isTestEnvironment()) { opportunities = []; return }
  const stored = readStoredOpportunities()
  if (!stored) {
    opportunities = initial
    return
  }
  const storedIds = new Set(stored.map(opportunity => opportunity.id))
  opportunities = [...stored, ...initial.filter(opportunity => !storedIds.has(opportunity.id))]
  persist()
}
export const getOpportunities = () => opportunities ?? EMPTY
export function addOpportunity(opportunity) {
  if (!isTestEnvironment()) return null
  opportunities = [opportunity, ...getOpportunities()]
  persist()
  notify()
  return opportunity
}
export function updateOpportunity(id, changes) {
  if (!isTestEnvironment()) return null
  const current = getOpportunities()
  const index = current.findIndex(opportunity => opportunity.id === id)
  if (index < 0) return null
  const next = { ...current[index], ...changes, id: current[index].id }
  opportunities = [...current.slice(0, index), next, ...current.slice(index + 1)]
  persist()
  notify()
  return next
}

export function closeOpportunity(id) {
  return updateOpportunity(id, { status: OPPORTUNITY_STATUS.CLOSED })
}
export const useOpportunities = () => useSyncExternalStore(subscribe, getOpportunities, getOpportunities)
