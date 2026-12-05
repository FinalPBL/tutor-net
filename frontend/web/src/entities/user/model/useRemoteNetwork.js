import { useEffect, useState } from 'react'
import { listNetwork, listRecommendations } from '@/entities/user/api/socialGraphApi'

export function useRemoteNetwork() {
  const [state, setState] = useState({ status: 'loading', followers: [], following: [], connections: [], error: null, recommendationsStatus: 'loading', recommendations: [], recommendationsError: null })
  useEffect(() => {
    let active = true
    Promise.all(['followers', 'following', 'connections'].map(kind => listNetwork(kind)))
      .then(([followers, following, connections]) => active && setState(current => ({ ...current, status: 'ready', followers: followers.items ?? [], following: following.items ?? [], connections: connections.items ?? [], error: null })))
      .catch(error => active && setState(current => ({ ...current, status: 'error', followers: [], following: [], connections: [], error })))
    listRecommendations()
      .then(result => active && setState(current => ({ ...current, recommendationsStatus: 'ready', recommendations: Array.isArray(result.items) ? result.items : [], recommendationsError: null })))
      .catch(error => active && setState(current => ({ ...current, recommendationsStatus: 'error', recommendations: [], recommendationsError: error })))
    return () => { active = false }
  }, [])
  return state
}
