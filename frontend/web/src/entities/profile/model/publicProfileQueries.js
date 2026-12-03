import { useQuery } from '@tanstack/react-query'
import { api } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import { profileKeys, useSessionUserId } from './profileQueries'

async function getPublicProfileSummary(targetId, signal) {
  const { data } = await api.get('/api/v1/profiles/' + encodeURIComponent(targetId) + '/summary', { signal })
  return data
}

export function usePublicProfileSummary(targetId) {
  const viewer = useSessionUserId()
  return useQuery({
    queryKey: [...profileKeys.user(viewer), 'public-summary', targetId],
    enabled: Boolean(viewer && targetId),
    staleTime: 30_000,
    refetchInterval: 30_000,
    retry: false,
    queryFn: ({ signal }) => getPublicProfileSummary(targetId, signal),
  }, queryClient)
}

export function usePublicProfile(targetId) {
  const viewer = useSessionUserId()
  return useQuery({
    queryKey: [...profileKeys.user(viewer), 'public', targetId],
    enabled: Boolean(viewer && targetId),
    retry: false,
    queryFn: async ({ signal }) => {
      const summary = await getPublicProfileSummary(targetId, signal)
      if (summary.role !== 'TUTOR') return summary
      const { data: tutor } = await api.get('/api/v1/tutors/' + targetId, { signal })
      return { ...tutor, role: summary.role }
    },
  }, queryClient)
}
