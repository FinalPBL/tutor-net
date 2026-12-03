import { useQuery, useMutation } from '@tanstack/react-query'
import { api } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import { useSessionUserId } from '@/entities/profile/model/profileQueries'

export const socialApiEnabled = import.meta.env.VITE_SOCIAL_API_ENABLED === 'true'

export function useSocialHomeFeed() {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: ['social-feed', userId],
    enabled: socialApiEnabled && Boolean(userId),
    refetchInterval: 2500,
    queryFn: async ({ signal }) => {
      const { data } = await api.get('/api/v1/feed', { params: { itemType: 'SOCIAL_POST' }, signal })
      return data.items.map(item => ({
        id: item.sourceId,
        type: item.itemType,
        remote: true,
        followedAuthor: item.followedAuthor,
        createdAt: Date.parse(item.publishedAt),
        author: {
          id: item.authorUserId,
          name: item.payload.authorName || 'TutorNET member',
          avatarUrl: item.payload.authorAvatarUrl,
          updatedAt: item.payload.authorSnapshotUpdatedAt,
        },
        content: item.payload.contentPreview,
        engagement: item.payload.engagement,
      }))
    },
  }, queryClient)
}

export function useSocialSuggestions() {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: ['social-suggestions', userId],
    enabled: socialApiEnabled && Boolean(userId),
    refetchInterval: 5_000,
    queryFn: async ({ signal }) => (await api.get('/api/v1/me/suggestions', { signal })).data,
  }, queryClient)
}

export function useSocialFollow(authorId) {
  const userId = useSessionUserId()
  return useMutation({
    mutationFn: followed => api[followed ? 'delete' : 'put']('/api/v1/me/following/' + authorId),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: ['social-feed', userId] })
      queryClient.invalidateQueries({ queryKey: ['social-suggestions', userId] })
    },
  }, queryClient)
}
