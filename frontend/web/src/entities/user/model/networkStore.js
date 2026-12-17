import { useSyncExternalStore } from 'react'
import { getCurrentUser, getSuggestedPeople, useInboxActorId } from '@/entities/user/api/userApi'
import { followUser, unfollowUser, listAllNetwork } from '@/entities/user/api/socialGraphApi'
import { tokenStore } from '@/shared/api'
import { getSessionUserId } from '@/entities/profile/model/profileQueries'

// Local-only prototype data. Existing feed authors retain the same identity.
const NETWORK_FIXTURES = [
  ...getSuggestedPeople(),
  { id: 'mai-tran', name: 'Mai Tran', initials: 'MT', subtitle: 'Parent · Da Nang', role: 'Parent', location: 'Da Nang' },
  { id: 'lan-pham', name: 'Lan Pham', initials: 'LP', subtitle: 'Parent · Da Nang', role: 'Parent', location: 'Da Nang' },
  { id: 'vinh-tan', name: 'Vinh Tan Huynh', initials: 'VT', subtitle: 'Tutor · 2+ yrs exp', role: 'Tutor', subject: 'Mathematics', experience: '2+ yrs exp' },
  { id: 'thu-le', name: 'Thu Le', initials: 'TL', subtitle: 'Tutor · 3+ yrs exp', role: 'Tutor', subject: 'Mathematics', experience: '3+ yrs exp' },
  { id: 'minh-nguyen', name: 'Minh Nguyen', initials: 'MN', subtitle: 'Tutor · Teaching experience', role: 'Tutor' },
]
const SOCIAL_GRAPH_USER_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i
export const NETWORK_PEOPLE = import.meta.env?.MODE === 'test' ? NETWORK_FIXTURES : []
const initialState = () => import.meta.env?.MODE === 'test'
  ? ({ pendingIds: ['mai-tran', 'lan-pham', 'minh-nguyen'], connectionIds: [], followedIds: [], dismissedIds: [] })
  : ({ pendingIds: [], connectionIds: [], followedIds: [], dismissedIds: [] })
let state = initialState()
let remoteStates = new Map()
let networkRequestGenerations = new Map()
let pendingRefreshTargets = new Map()
let nextNetworkRequestGeneration = 0
let nextCrossTabSessionGeneration = 0
let crossTabSessionGeneration = nextCrossTabSessionGeneration
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
const sessionKey = (actorId, epoch) => actorId ? `${actorId}:${epoch}` : null
const EMPTY_REMOTE_STATE = Object.freeze({ pendingIds: Object.freeze([]), connectionIds: Object.freeze([]), followedIds: Object.freeze([]), dismissedIds: Object.freeze([]), unknownFollowIds: Object.freeze([]) })
export const getNetwork = (actorId = null, epoch = tokenStore.epoch) => {
  const key = sessionKey(actorId, epoch)
  if (key) return remoteStates.get(key) ?? EMPTY_REMOTE_STATE
  return import.meta.env?.MODE === 'test' ? state : EMPTY_REMOTE_STATE
}
export function useNetwork() {
  const actorId = useInboxActorId()
  const epoch = useNetworkSessionEpoch()
  const getSnapshot = () => getNetwork(actorId, epoch)
  return useSyncExternalStore(subscribe, getSnapshot, getSnapshot)
}
export function useNetworkSessionEpoch() {
  return useSyncExternalStore(subscribeNetworkSessionEpoch, () => tokenStore.epoch, () => tokenStore.epoch)
}
export const subscribeNetworkSessionEpoch = listener => tokenStore.subscribe(listener)
export function beginNetworkSnapshotRequest(actorId, epoch = tokenStore.epoch) {
  const key = sessionKey(actorId, epoch)
  if (!key || !currentSession(actorId, epoch)) return null
  const generation = ++nextNetworkRequestGeneration
  networkRequestGenerations.set(key, generation)
  return generation
}
export function isCurrentNetworkSnapshotRequest(actorId, epoch, generation) {
  const key = sessionKey(actorId, epoch)
  return Boolean(key && generation != null && networkRequestGenerations.get(key) === generation && currentSession(actorId, epoch))
}
function update(next) { state = next; listeners.forEach(listener => listener()) }
function updateForSession(key, next) { if (!key) return; remoteStates.set(key, next); listeners.forEach(listener => listener()) }
function currentSession(actorId, epoch) { return SOCIAL_GRAPH_USER_ID.test(actorId ?? '') && actorId === getSessionUserId() && epoch === tokenStore.epoch }
function setUnknownFollows(actorId, ids, epoch) {
  const key = sessionKey(actorId, epoch)
  if (!key || !currentSession(actorId, epoch) || ids.length === 0) return
  const current = getNetwork(actorId, epoch)
  updateForSession(key, { ...current, unknownFollowIds: [...new Set([...(current.unknownFollowIds ?? []), ...ids])] })
}
function setConnectedState(actorId, id, connected, epoch) {
  const key = sessionKey(actorId, epoch)
  if (!key || !currentSession(actorId, epoch) || typeof connected !== 'boolean') return
  const current = getNetwork(actorId, epoch)
  const connectionIds = connected
    ? [...new Set([...current.connectionIds, id])]
    : current.connectionIds.filter(item => item !== id)
  updateForSession(key, { ...current, connectionIds })
}
export function hydrateNetworkRelationships(actorId, { followingIds, connectionIds }, epoch = tokenStore.epoch, generation = null) {
  const key = sessionKey(actorId, epoch)
  if (!key || !currentSession(actorId, epoch) || (generation != null && !isCurrentNetworkSnapshotRequest(actorId, epoch, generation))) return false
  const current = getNetwork(actorId, epoch)
  updateForSession(key, {
    ...current,
    followedIds: [...new Set(followingIds)],
    connectionIds: [...new Set(connectionIds)],
    unknownFollowIds: [],
  })
  return true
}
export function hydrateFollowedIds(actorId, ids, epoch = tokenStore.epoch, generation = null, connectionIds = null) {
  const key = sessionKey(actorId, epoch)
  if (!key || !currentSession(actorId, epoch) || (generation != null && !isCurrentNetworkSnapshotRequest(actorId, epoch, generation))) return false
  const current = getNetwork(actorId, epoch)
  updateForSession(key, { ...current, followedIds: [...new Set(ids)], ...(connectionIds ? { connectionIds: [...new Set(connectionIds)] } : {}), unknownFollowIds: [] })
  return true
}
export async function refreshFollowStatusRemote(id, actorId = getSessionUserId(), epoch = tokenStore.epoch) {
  if (!SOCIAL_GRAPH_USER_ID.test(id ?? '')) throw Object.assign(new Error('Social Graph target must be a UUID.'), { code: 'INVALID_USER_ID' })
  if (!currentSession(actorId, epoch)) throw new Error('Your session changed. Refresh the page and try again.')
  const key = sessionKey(actorId, epoch)
  const generation = beginNetworkSnapshotRequest(actorId, epoch)
  const pendingTargets = pendingRefreshTargets.get(key) ?? new Set()
  pendingTargets.add(id)
  pendingRefreshTargets.set(key, pendingTargets)
  try {
    const [followingIds, connectionIds] = await Promise.all([listAllNetwork('following'), listAllNetwork('connections')])
    if (!isCurrentNetworkSnapshotRequest(actorId, epoch, generation)) {
      setUnknownFollows(actorId, [...(pendingRefreshTargets.get(key) ?? [])], epoch)
      return getNetwork(actorId, epoch).followedIds.includes(id)
    }
    hydrateFollowedIds(actorId, followingIds, epoch, generation, connectionIds)
    pendingRefreshTargets.delete(key)
    return followingIds.includes(id)
  } catch (cause) {
    if (!currentSession(actorId, epoch)) return false
    setUnknownFollows(actorId, [...(pendingRefreshTargets.get(key) ?? [])], epoch)
    if (!isCurrentNetworkSnapshotRequest(actorId, epoch, generation)) return getNetwork(actorId, epoch).followedIds.includes(id)
    throw Object.assign(new Error('Could not confirm this follow status. Retry the status check.'), { code: 'SOCIAL_GRAPH_STATUS_UNKNOWN', cause })
  }
}
export function resolveInvitation(id, accept) {
  if (import.meta.env?.MODE !== 'test') return false
  if (!state.pendingIds.includes(id)) return false
  update({ ...state, pendingIds: state.pendingIds.filter(item => item !== id), connectionIds: accept ? [...new Set([...state.connectionIds, id])] : state.connectionIds })
  return true
}
export function toggleFollow(id) {
  if (import.meta.env?.MODE !== 'test') return false
  if (!id) return
  update({ ...state, followedIds: state.followedIds.includes(id) ? state.followedIds.filter(item => item !== id) : [...state.followedIds, id] })
}
export async function toggleFollowRemote(id, actorId = getSessionUserId(), epoch = tokenStore.epoch) {
  if (!SOCIAL_GRAPH_USER_ID.test(id ?? '')) throw Object.assign(new Error('Social Graph target must be a UUID.'), { code: 'INVALID_USER_ID' })
  if (!actorId || actorId !== getSessionUserId() || epoch !== tokenStore.epoch) throw new Error('Your session changed. Refresh the page and try again.')
  if (id === actorId) throw Object.assign(new Error('You cannot follow yourself.'), { code: 'SELF_FOLLOW' })
  const mutationSessionGeneration = crossTabSessionGeneration
  if (getNetwork(actorId, epoch).unknownFollowIds?.includes(id)) {
    await refreshFollowStatusRemote(id, actorId, epoch)
    if (!currentSession(actorId, epoch)) throw new Error('Your session changed. Refresh the page and try again.')
  }
  const followed = getNetwork(actorId, epoch).followedIds.includes(id)
  let result
  try {
    result = followed ? await unfollowUser(id) : await followUser(id)
  } catch (error) {
    if (currentSession(actorId, epoch)) {
      try { await refreshFollowStatusRemote(id, actorId, epoch) }
      catch (reconcileError) {
        if (reconcileError?.code === 'SOCIAL_GRAPH_STATUS_UNKNOWN') throw reconcileError
      }
    }
    throw error
  }
  if (!currentSession(actorId, epoch)) {
    // A mutation from an older session must never write into the new session's state.
    // If the same actor has signed back in, however, reconcile the server's authoritative
    // relationship state under the new epoch so the UI does not falsely show Follow.
    if (getSessionUserId() === actorId) await refreshFollowStatusRemote(id, actorId, tokenStore.epoch)
    return result
  }
  if (crossTabSessionGeneration !== mutationSessionGeneration) {
    await refreshFollowStatusRemote(id, actorId, epoch)
    return result
  }
  setConnectedState(actorId, id, result?.connected, epoch)
  await refreshFollowStatusRemote(id, actorId, epoch)
  return result
}
export function dismissRecommendation(id) {
  if (import.meta.env?.MODE !== 'test') return false
  if (!state.dismissedIds.includes(id)) update({ ...state, dismissedIds: [...state.dismissedIds, id] })
}
export const getConnectionsCount = snapshot => getCurrentUser().connectionsCount + snapshot.connectionIds.length
export const selectRecommendations = (people, snapshot) => people.filter(person => !snapshot.dismissedIds.includes(person.id) && !snapshot.pendingIds.includes(person.id) && !snapshot.connectionIds.includes(person.id))
export function resetNetwork() { remoteStates = new Map(); networkRequestGenerations = new Map(); pendingRefreshTargets = new Map(); update(initialState()) }

tokenStore.subscribe(cause => {
  if (cause === 'set' || cause === 'clear') {
    remoteStates = new Map()
    networkRequestGenerations = new Map()
    pendingRefreshTargets = new Map()
    listeners.forEach(listener => listener())
  } else if (cause === 'storage') {
    crossTabSessionGeneration = ++nextCrossTabSessionGeneration
    const actorId = getSessionUserId()
    if (actorId) {
      for (const key of remoteStates.keys()) if (!key.startsWith(`${actorId}:`)) remoteStates.delete(key)
      for (const key of networkRequestGenerations.keys()) if (!key.startsWith(`${actorId}:`)) networkRequestGenerations.delete(key)
      for (const key of pendingRefreshTargets.keys()) if (!key.startsWith(`${actorId}:`)) pendingRefreshTargets.delete(key)
    } else {
      remoteStates = new Map()
      networkRequestGenerations = new Map()
      pendingRefreshTargets = new Map()
    }
    listeners.forEach(listener => listener())
  }
})
