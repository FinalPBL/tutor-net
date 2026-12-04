import { useSyncExternalStore } from 'react'
import { getCurrentUser } from '@/entities/user/api/userApi'
import { followUser, unfollowUser } from '@/entities/user/api/socialGraphApi'

// Invitations and recommendations have no published Social Graph contract yet.
// Keep production state honest until those endpoints exist; follow/unfollow uses the real API.
export const NETWORK_PEOPLE = []
const initialState = () => ({ pendingIds: [], connectionIds: [], followedIds: [], dismissedIds: [] })
let state = initialState()
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getNetwork = () => state
export const useNetwork = () => useSyncExternalStore(subscribe, getNetwork, getNetwork)
const update = next => { state = next; listeners.forEach(listener => listener()) }
export const resolveInvitation = () => false
export const toggleFollow = () => false
export async function toggleFollowRemote(id) {
  const followed = state.followedIds.includes(id)
  const result = followed ? await unfollowUser(id) : await followUser(id)
  if (result?.changed !== false) update({ ...state, followedIds: followed ? state.followedIds.filter(item => item !== id) : [...new Set([...state.followedIds, id])] })
  return result
}
export const dismissRecommendation = () => false
export const getConnectionsCount = snapshot => getCurrentUser().connectionsCount + snapshot.connectionIds.length
export const selectRecommendations = (people, snapshot) => people.filter(person => !snapshot.dismissedIds.includes(person.id) && !snapshot.pendingIds.includes(person.id) && !snapshot.connectionIds.includes(person.id))
export function resetNetwork() { update(initialState) }
