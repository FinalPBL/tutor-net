import { useQuery } from '@tanstack/react-query'
import { api } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import { profileKeys, useSessionUserId } from './profileQueries'

export function usePublicProfile(targetId) {
  const viewer = useSessionUserId()
  return useQuery({
    queryKey: [...profileKeys.user(viewer), 'public', targetId],
    enabled: Boolean(viewer && targetId),
    retry: false,
    queryFn: async ({ signal }) => {
      const { data: summary } = await api.get('/api/v1/profiles/' + targetId + '/summary', { signal })
      if (summary.role !== 'TUTOR') return summary
      const { data: tutor } = await api.get('/api/v1/tutors/' + targetId, { signal })
      return { ...tutor, role: summary.role }
    },
  }, queryClient)
}
