import { useMutation, useQuery } from '@tanstack/react-query'
import { useSessionUserId } from '@/entities/profile/model/profileQueries'
import { api } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'

export const COMMENTS_PAGE_SIZE = 5
const postCommentsKey = (userId, postId) => ['social-comments', userId, postId]

export function useCommentActions(postId, commentId) {
  const userId = useSessionUserId()
  const commentsKey = postCommentsKey(userId, postId)
  const path = '/api/v1/comments/' + commentId

  const reaction = useMutation({
    mutationFn: async liked => (await api[liked ? 'put' : 'delete'](path + '/like')).data,
    onMutate: () => queryClient.cancelQueries({ queryKey: commentsKey }),
    onSuccess: result => {
      queryClient.setQueriesData({ queryKey: commentsKey }, current => current && ({
        ...current,
        items: current.items.map(item => item.id === commentId
          ? { ...item, likeCount: result.likeCount, likedByActor: result.liked }
          : item),
      }))
    },
    onSettled: () => queryClient.invalidateQueries({ queryKey: commentsKey }),
  }, queryClient)
  const deletion = useMutation({
    mutationFn: () => api.delete(path),
    onMutate: () => queryClient.cancelQueries({ queryKey: commentsKey }),
    onSuccess: () => {
      queryClient.setQueriesData({ queryKey: commentsKey }, current => current && ({
        ...current,
        items: current.items.filter(item => item.id !== commentId),
        totalElements: Math.max(0, current.totalElements - 1),
      }))
      queryClient.invalidateQueries({ queryKey: commentsKey })
      queryClient.invalidateQueries({ queryKey: ['social-feed', userId] })
    },
  }, queryClient)

  return { userId, reaction, deletion }
}

export function usePostEngagement(postId, commentsOpen, page) {
  const userId = useSessionUserId()
  const path = '/api/v1/posts/' + postId
  const detailKey = ['social-post', userId, postId]
  const commentsKey = postCommentsKey(userId, postId)
  const detail = useQuery({
    queryKey: detailKey, enabled: Boolean(userId && postId), staleTime: 60_000,
    queryFn: async ({ signal }) => (await api.get(path, { signal })).data,
  }, queryClient)
  const comments = useQuery({
    queryKey: [...commentsKey, page], enabled: Boolean(userId && postId && commentsOpen),
    refetchInterval: 5_000,
    queryFn: async ({ signal }) => (await api.get(path + '/comments', { signal, params: { page, size: COMMENTS_PAGE_SIZE } })).data,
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
