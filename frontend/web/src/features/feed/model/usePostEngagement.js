import { useMutation, useQuery } from '@tanstack/react-query'
import { useSessionUserId } from '@/entities/profile/model/profileQueries'
import { api } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'

export function usePostEngagement(postId, commentsOpen, page) {
  const userId = useSessionUserId()
  const path = '/api/v1/posts/' + postId
  const detailKey = ['social-post', userId, postId]
  const commentsKey = ['social-comments', userId, postId]
  const detail = useQuery({
    queryKey: detailKey, enabled: Boolean(userId && postId), staleTime: 60_000,
    queryFn: async ({ signal }) => (await api.get(path, { signal })).data,
  }, queryClient)
  const comments = useQuery({
    queryKey: [...commentsKey, page], enabled: Boolean(userId && postId && commentsOpen),
    refetchInterval: 5_000,
    queryFn: async ({ signal }) => (await api.get(path + '/comments', { signal, params: { page } })).data,
  }, queryClient)
  const like = useMutation({
    mutationFn: async liked => (await api[liked ? 'put' : 'delete'](path + '/like')).data,
    onMutate: () => queryClient.cancelQueries({ queryKey: detailKey }),
    onSuccess: result => {
      queryClient.setQueryData(detailKey, current => ({ ...current, likedByActor: result.liked, likeCount: result.likeCount }))
      queryClient.invalidateQueries({ queryKey: ['social-feed', userId] })
    },
  }, queryClient)
  const addComment = useMutation({
    mutationFn: content => api.post(path + '/comments', { content }),
    onSuccess: () => {
      queryClient.invalidateQueries({ queryKey: commentsKey })
      queryClient.invalidateQueries({ queryKey: ['social-feed', userId] })
    },
  }, queryClient)
  return { detail, comments, like, addComment }
}
