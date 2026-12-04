import { useEffect, useState } from 'react'
import { listNetwork } from '@/entities/user/api/socialGraphApi'

export function useRemoteNetwork() {
  const [state, setState] = useState({ status: 'loading', followers: [], following: [], connections: [], error: null })
  useEffect(() => {
    if (import.meta.env?.MODE === 'test') return undefined
    let active = true
    Promise.all(['followers', 'following', 'connections'].map(kind => listNetwork(kind)))
      .then(([followers, following, connections]) => active && setState({ status: 'ready', followers: followers.items ?? [], following: following.items ?? [], connections: connections.items ?? [], error: null }))
      .catch(error => active && setState({ status: 'error', followers: [], following: [], connections: [], error }))
    return () => { active = false }
  }, [])
  return state
}
