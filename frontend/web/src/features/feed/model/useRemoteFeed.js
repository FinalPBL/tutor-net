import { useEffect, useState } from 'react'
import { getFeed } from '@/features/feed/api/feedApi'

export function useRemoteFeed({ itemType, limit = 20 } = {}) {
  const [state, setState] = useState({ status: 'loading', items: [], nextCursor: null, hasMore: false, error: null })
  const [reload, setReload] = useState(0)

  useEffect(() => {
    let active = true
    getFeed({ itemType, limit })
      .then(page => active && setState({ status: 'ready', items: page.items ?? [], nextCursor: page.nextCursor ?? null, hasMore: Boolean(page.hasMore), error: null }))
      .catch(error => active && setState({ status: 'error', items: [], nextCursor: null, hasMore: false, error }))
    return () => { active = false }
  }, [itemType, limit, reload])

  return { ...state, refresh: () => setReload(value => value + 1) }
}
