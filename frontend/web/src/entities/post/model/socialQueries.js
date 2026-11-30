import { useInfiniteQuery, useMutation, useQuery } from '@tanstack/react-query'
import { tokenStore } from '@/shared/api'
import { getSessionUserId, useSessionUserId, profileApi } from '@/entities/profile'
import * as socialApi from '@/entities/post/api/socialContentApi'
import { normalizeComment, normalizeSocialPost } from '@/entities/post/model/socialContract'

// Every Social Content cache entry lives under ['social', <token subject>, ...].
export const SOCIAL_ROOT = 'social'
export const socialKeys = Object.freeze({
  all: [SOCIAL_ROOT],
  posts: userId => [SOCIAL_ROOT, userId, 'posts'],
  comments: (userId, postId) => [SOCIAL_ROOT, userId, 'posts', postId, 'comments'],
  image: (userId, postId) => [SOCIAL_ROOT, userId, 'posts', postId, 'image'],
  author: authorId => [SOCIAL_ROOT, 'authors', authorId],
})

// A session change drops user-scoped Social Content data (likedByActor differs per account).
export function bindSocialSession(queryClient) {
  let subject = getSessionUserId()
  return tokenStore.subscribe(cause => {
    const next = getSessionUserId()
    if (cause === 'storage' && next === subject) return
    subject = next
    queryClient.cancelQueries({ queryKey: socialKeys.all })
    queryClient.removeQueries({ queryKey: socialKeys.all })
  })
}

const noClientRetry = (count, error) => count < 2 && !(error?.response?.status >= 400 && error?.response?.status < 500)
const page = (data, normalize) => {
  if (!data || !Array.isArray(data.items)) throw new Error('Unexpected Social Content page')
  return { items: data.items.map(normalize).filter(Boolean), page: data.page, size: data.size, total: data.totalElements }
}
const hasMore = last => (last.page + 1) * last.size < last.total

// GET /api/v1/posts, newest first, page by page.
export function useSocialPosts({ enabled = true } = {}) {
  const userId = useSessionUserId()
  return useInfiniteQuery({
    queryKey: socialKeys.posts(userId),
    enabled: Boolean(userId) && enabled,
    initialPageParam: 0,
    queryFn: async ({ pageParam, signal }) => page(await socialApi.listPosts({ page: pageParam, signal }), normalizeSocialPost),
    getNextPageParam: last => (hasMore(last) ? last.page + 1 : undefined),
    retry: noClientRetry,
  })
}

// Author display name from a public learner profile; 404 (no public profile) is a normal answer.
export function usePublicAuthorName(authorId, { enabled = true } = {}) {
  const query = useQuery({
    queryKey: socialKeys.author(authorId),
    enabled: Boolean(authorId) && enabled,
    queryFn: async ({ signal }) => {
      try {
        return (await profileApi.getPublicLearner(authorId, { signal }))?.fullName ?? null
      } catch (error) {
        if ([403, 404].includes(error?.response?.status)) return null
        throw error
      }
    },
    staleTime: 10 * 60 * 1000,
    retry: false,
  })
  return query.data ?? null
}

// GET /api/v1/posts/{id}/image-url: a short-lived signed read URL.
export function usePostImageUrl(postId, { enabled = true } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: socialKeys.image(userId, postId),
    enabled: Boolean(userId && postId) && enabled,
    queryFn: async ({ signal }) => (await socialApi.getPostImageUrl(postId, { signal }))?.url ?? null,
    staleTime: 4 * 60 * 1000,
    retry: noClientRetry,
  })
}

// Create a post; with an image, first a presigned upload URL, then the PUT, then the post.
// Never retried (a retry could publish twice); no mock fallback.
export function useCreateSocialPost() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'create-post'],
    retry: false,
    mutationFn: async ({ content, image, signal }) => {
      let imageObjectKey
      if (image) {
        const upload = await socialApi.createImageUpload({ contentType: image.type, contentLength: image.size }, { signal })
        await socialApi.putToPresignedUrl(upload.url, image, upload.contentType ?? image.type, { signal })
        imageObjectKey = upload.objectKey
      }
      return normalizeSocialPost(await socialApi.createPost({ content, imageObjectKey }, { signal }))
    },
    onSuccess: (_post, _vars, _context, { client }) => {
      const userId = getSessionUserId()
      if (userId) client.invalidateQueries({ queryKey: socialKeys.posts(userId) })
    },
  })
}

// Like / unlike (PUT / DELETE are idempotent); the cached post takes the server's answer.
export function useSetPostLike() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'like'],
    retry: false,
    mutationFn: ({ postId, liked }) => socialApi.setPostLike(postId, liked),
    onSuccess: (result, { postId }, _context, { client }) => {
      const userId = getSessionUserId()
      if (!userId || !result) return
      client.setQueryData(socialKeys.posts(userId), data => data && ({
        ...data,
        pages: data.pages.map(p => ({ ...p, items: p.items.map(post => (post.id === postId ? { ...post, liked: result.liked, engagement: { ...post.engagement, likes: Number(result.likeCount) } } : post)) })),
      }))
    },
  })
}

export function useDeleteSocialPost() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'delete-post'],
    retry: false,
    mutationFn: postId => socialApi.deletePost(postId),
    onSettled: (_r, _e, _id, _context, { client }) => {
      const userId = getSessionUserId()
      if (userId) client.invalidateQueries({ queryKey: socialKeys.posts(userId) })
    },
  })
}

// GET /api/v1/posts/{id}/comments (first page; the list says when there are more).
export function usePostComments(postId, { enabled = true } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: socialKeys.comments(userId, postId),
    enabled: Boolean(userId && postId) && enabled,
    queryFn: async ({ signal }) => page(await socialApi.listComments(postId, { signal }), normalizeComment),
    retry: noClientRetry,
  })
}

function refreshPost(client, postId) {
  const userId = getSessionUserId()
  if (!userId) return
  client.invalidateQueries({ queryKey: socialKeys.comments(userId, postId) })
  client.invalidateQueries({ queryKey: socialKeys.posts(userId) })
}
export function useCreateComment() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'create-comment'],
    retry: false,
    mutationFn: ({ postId, content }) => socialApi.createComment(postId, content).then(normalizeComment),
    onSuccess: (_c, { postId }, _context, { client }) => refreshPost(client, postId),
  })
}
export function useDeleteComment() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'delete-comment'],
    retry: false,
    mutationFn: ({ commentId }) => socialApi.deleteComment(commentId),
    onSettled: (_r, _e, { postId }, _context, { client }) => refreshPost(client, postId),
  })
}
