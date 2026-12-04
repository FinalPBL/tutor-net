import { useSyncExternalStore } from 'react'

// Marketplace reads/writes are server-owned. Until the page consumes their published
// endpoints, production exposes empty state instead of persisting business records locally.
const EMPTY = []
const subscribe = () => () => {}
export const initializeOpportunities = () => {}
export const getOpportunities = () => EMPTY
export const addOpportunity = () => null
export const updateOpportunity = () => null
export const closeOpportunity = () => null
export const useOpportunities = () => useSyncExternalStore(subscribe, getOpportunities, getOpportunities)
