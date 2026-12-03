import { replaceEqualDeep, useQuery, useMutation } from '@tanstack/react-query'
import { api } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import { useSessionUserId } from '@/entities/profile/model/profileQueries'

export const socialApiEnabled = import.meta.env.VITE_SOCIAL_API_ENABLED === 'true'

export function preserveVisibleFeedOrder(previous, incoming) {
  if (!previous?.length || !incoming.length) return incoming
  const current = new Map(incoming.map(post => [post.id, post]))
  const previousIds = new Set(previous.map(post => post.id))
  const previousNewest = Math.max(...previous.map(post => post.createdAt))
  const visible = previous.map(post => current.get(post.id)).filter(Boolean)
  const arrivals = incoming.filter(post => !previousIds.has(post.id))
  const newer = arrivals.filter(post => post.createdAt >= previousNewest)
  const older = arrivals.filter(post => !(post.createdAt >= previousNewest))

  // Update counters and follow badges in place. A fresh load uses the server ranking.
  return replaceEqualDeep(previous, [...newer, ...visible, ...older])
}

export function useSocialHomeFeed() {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: ['social-feed', userId],
    enabled: socialApiEnabled && Boolean(userId),
    refetchInterval: 2500,
    structuralSharing: preserveVisibleFeedOrder,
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
