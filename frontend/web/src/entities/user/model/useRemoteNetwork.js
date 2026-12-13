import { useCallback, useEffect, useState } from 'react'
import { listAllNetwork } from '@/entities/user/api/socialGraphApi'
import { tokenStore } from '@/shared/api'
import { getSessionUserId } from '@/entities/profile/model/profileQueries'
import { useInboxActorId } from '@/entities/user/api/userApi'
import { beginNetworkSnapshotRequest, getNetwork, hydrateNetworkRelationships, isCurrentNetworkSnapshotRequest, useNetworkSessionEpoch } from './networkStore'

const emptyNetwork = (actorId, epoch, status = 'loading', error = null) => ({ actorId, epoch, status, followers: [], following: [], connections: [], error })

export async function loadRemoteNetwork(actorId, epoch) {
  const generation = beginNetworkSnapshotRequest(actorId, epoch)
  if (generation == null) return null
  try {
    const [followers, following, connections] = await Promise.all([
      listAllNetwork('followers'), listAllNetwork('following'), listAllNetwork('connections'),
    ])
    if (tokenStore.epoch !== epoch || getSessionUserId() !== actorId) return null
    hydrateNetworkRelationships(actorId, { followingIds: following, connectionIds: connections }, epoch, generation)
    if (!isCurrentNetworkSnapshotRequest(actorId, epoch, generation)) {
      const current = getNetwork(actorId, epoch)
      return { actorId, epoch, status: 'ready', followers, following: current.followedIds, connections: current.connectionIds, error: null }
    }
    return { actorId, epoch, status: 'ready', followers, following, connections, error: null }
  } catch (error) {
    if (tokenStore.epoch !== epoch || getSessionUserId() !== actorId) return null
    throw error
  }
}

export function useRemoteNetwork() {
  const actorId = useInboxActorId()
  const epoch = useNetworkSessionEpoch()
  const [retryCount, setRetryCount] = useState(0)
  const [state, setState] = useState(() => emptyNetwork(null, null))
  const retry = useCallback(() => setRetryCount(count => count + 1), [])
  useEffect(() => {
    if (import.meta.env?.MODE === 'test') return undefined
    if (!actorId) {
      let active = true
      queueMicrotask(() => { if (active) setState(emptyNetwork(null, epoch, 'ready')) })
      return () => { active = false }
    }
    let active = true
    queueMicrotask(() => { if (active) setState(emptyNetwork(actorId, epoch)) })
    loadRemoteNetwork(actorId, epoch)
      .then(next => { if (active && next) setState(next) })
      .catch(error => {
        if (active && tokenStore.epoch === epoch && getSessionUserId() === actorId) setState(emptyNetwork(actorId, epoch, 'error', error))
      })
    return () => { active = false }
  }, [actorId, epoch, retryCount])
  if (state.actorId !== actorId || state.epoch !== epoch) return { actorId, epoch, status: actorId ? 'loading' : 'ready', followers: [], following: [], connections: [], error: null }
  return { ...state, retry }
}
