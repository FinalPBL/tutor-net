import { useQuery } from '@tanstack/react-query'
import { useSessionUserId } from '@/entities/profile'
import * as graphApi from '@/entities/social-graph/api/socialGraphApi'

// Under the 'social' root, so it is dropped on a session change with the rest of the social data.
export const graphKeys = Object.freeze({ suggestions: userId => ['social', userId, 'suggestions'] })

// Not reachable (Social Graph not deployed, down, not routed, or suggestions not enabled there).
export const isGraphUnavailable = error => !error?.response || [404, 501, 502, 503, 504].includes(error.response.status)

// People you may know. Fetched on mount, never polled.
export function useSuggestions({ enabled = true } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: graphKeys.suggestions(userId),
    enabled: Boolean(userId) && enabled,
    queryFn: async ({ signal }) => {
      const data = await graphApi.getSuggestions({ signal })
      return Array.isArray(data) ? data.filter(person => person?.userId) : []
    },
    staleTime: 60_000,
    refetchOnWindowFocus: false,
    retry: (count, error) => count < 1 && !isGraphUnavailable(error),
  })
}
