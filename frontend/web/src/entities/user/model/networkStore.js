import { useSyncExternalStore } from 'react'
import { getCurrentUser, getSuggestedPeople } from '@/entities/user/api/userApi'

// Local-only prototype data. Existing feed authors retain the same identity.
export const NETWORK_PEOPLE = [
  ...getSuggestedPeople(),
  { id: 'mai-tran', name: 'Mai Tran', initials: 'MT', subtitle: 'Parent · Da Nang', role: 'Parent', location: 'Da Nang' },
  { id: 'lan-pham', name: 'Lan Pham', initials: 'LP', subtitle: 'Parent · Da Nang', role: 'Parent', location: 'Da Nang' },
  { id: 'vinh-tan', name: 'Vinh Tan Huynh', initials: 'VT', subtitle: 'Tutor · 2+ yrs exp', role: 'Tutor', subject: 'Mathematics', experience: '2+ yrs exp' },
  { id: 'thu-le', name: 'Thu Le', initials: 'TL', subtitle: 'Tutor · 3+ yrs exp', role: 'Tutor', subject: 'Mathematics', experience: '3+ yrs exp' },
  { id: 'minh-nguyen', name: 'Minh Nguyen', initials: 'MN', subtitle: 'Tutor · Teaching experience', role: 'Tutor' },
]
const initialState = () => ({ pendingIds: ['mai-tran', 'lan-pham', 'minh-nguyen'], connectionIds: [], followedIds: [], dismissedIds: [] })
let state = initialState()
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getNetwork = () => state
export const useNetwork = () => useSyncExternalStore(subscribe, getNetwork, getNetwork)
function update(next) { state = next; listeners.forEach(listener => listener()) }
export function resolveInvitation(id, accept) {
  if (!state.pendingIds.includes(id)) return false
  update({ ...state, pendingIds: state.pendingIds.filter(item => item !== id), connectionIds: accept ? [...new Set([...state.connectionIds, id])] : state.connectionIds })
  return true
}
export function toggleFollow(id) {
  if (!id) return
  update({ ...state, followedIds: state.followedIds.includes(id) ? state.followedIds.filter(item => item !== id) : [...state.followedIds, id] })
}
export function dismissRecommendation(id) {
  if (!state.dismissedIds.includes(id)) update({ ...state, dismissedIds: [...state.dismissedIds, id] })
}
export const getConnectionsCount = snapshot => getCurrentUser().connectionsCount + snapshot.connectionIds.length
export const selectRecommendations = (people, snapshot) => people.filter(person => !snapshot.dismissedIds.includes(person.id) && !snapshot.pendingIds.includes(person.id) && !snapshot.connectionIds.includes(person.id))
export function resetNetwork() { update(initialState()) }
