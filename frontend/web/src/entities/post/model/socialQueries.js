import { useInfiniteQuery, useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { tokenStore } from '@/shared/api'
import { getSessionUserId, useSessionUserId } from '@/entities/profile'
import * as socialApi from '@/entities/post/api/socialContentApi'
import * as feedApi from '@/entities/post/api/feedApi'
import { normalizeComment, normalizeFeedPost, normalizeSocialPost } from '@/entities/post/model/socialContract'
import { FEED_POLL_MS, asLocalWrite, markLocal, mergeCommentPoll, mergeFeedPoll, pollMerge, showIncoming } from '@/entities/post/model/feedSync'

// The one Social Feed data layer of the Web app. Every Social Content cache entry lives under
// ['social', <token subject>, ...] and is dropped on a session change.
export const SOCIAL_ROOT = 'social'
export const socialKeys = Object.freeze({
  all: [SOCIAL_ROOT],
  posts: userId => [SOCIAL_ROOT, userId, 'posts'],
  feed: userId => [SOCIAL_ROOT, userId, 'feed'],
  // Posts created in this session that the Feed has not returned yet (eventual consistency).
  pending: userId => [SOCIAL_ROOT, userId, 'pending'],
  post: (userId, postId) => [SOCIAL_ROOT, userId, 'post', postId],
  comments: (userId, postId) => [SOCIAL_ROOT, userId, 'posts', postId, 'comments'],
  image: (userId, postId) => [SOCIAL_ROOT, userId, 'posts', postId, 'image'],
})

// A session change drops user-scoped Social Content data (likedByActor differs per account).
export function bindSocialSession(queryClient) {
  let subject = getSessionUserId()
  return tokenStore.subscribe(cause => {
    const next = getSessionUserId()
    if ((cause === 'storage' || cause === 'rotate') && next === subject) return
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

// ---- Cache helpers: one post can be in the post list, a feed page and its own detail entry.
// Changing a post updates every copy in place (no refetch of the list), so nothing on screen
// moves when a like, comment or follow changes.
const mapPages = (data, map) => data && ({ ...data, pages: data.pages.map(p => ({ ...p, items: map(p.items) })) })
function patchPosts(client, userId, match, patch) {
  const apply = post => (match(post) ? { ...post, ...(typeof patch === 'function' ? patch(post) : patch) } : post)
  client.setQueriesData({ queryKey: socialKeys.posts(userId), exact: true }, data => mapPages(data, items => items.map(apply)))
  client.setQueriesData({ queryKey: socialKeys.feed(userId), exact: true }, data => mapPages(data, items => items.map(item => (item.post ? { ...item, post: apply(item.post) } : item))))
  client.setQueryData(socialKeys.pending(userId), posts => posts?.map(apply))
}
export function patchSocialPost(client, userId, postId, patch) {
  markLocal('post', postId)
  asLocalWrite(() => {
    patchPosts(client, userId, post => post.id === postId, patch)
    client.setQueryData(socialKeys.post(userId, postId), current => current && { ...current, ...(typeof patch === 'function' ? patch(current) : patch) })
  })
}
// Follow state of one author on every loaded post (Feed answers it per item). No refetch: the
// ranking changes on the next load, never under the reader's eyes.
export function setAuthorFollowed(client, userId, authorUserId, followed) {
  markLocal('author', authorUserId)
  asLocalWrite(() => patchPosts(client, userId, post => post.authorUserId === authorUserId, { followedAuthor: followed }))
}
export function removeSocialPost(client, userId, postId) {
  markLocal('deleted', postId)
  asLocalWrite(() => client.setQueriesData({ queryKey: socialKeys.feed(userId), exact: true }, data => data && { ...data, incoming: data.incoming?.filter(item => item.post.id !== postId) }))
  client.setQueriesData({ queryKey: socialKeys.posts(userId), exact: true }, data => mapPages(data, items => items.filter(post => post.id !== postId)))
  asLocalWrite(() => client.setQueriesData({ queryKey: socialKeys.feed(userId), exact: true }, data => mapPages(data, items => items.filter(item => item.post?.id !== postId))))
  client.setQueryData(socialKeys.pending(userId), posts => posts?.filter(post => post.id !== postId))
  client.removeQueries({ queryKey: socialKeys.post(userId, postId) })
}
const snapshot = (client, userId) => client.getQueriesData({ queryKey: [SOCIAL_ROOT, userId] })
const restore = (client, saved) => asLocalWrite(() => saved?.forEach(([key, data]) => client.setQueryData(key, data)))

// GET /api/v1/posts, newest first, page by page (used when the Feed service is not reachable).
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

// The Feed Service is not reachable (not deployed, down, or not routed): the Home falls back to the
// newest Social Content posts and says so. A 4xx other than 404 is a real error.
export const isFeedUnavailable = error => !error?.response || [404, 502, 503, 504].includes(error.response.status)

// GET /api/v1/feed (SOCIAL_POST), in the Feed's ranked order, cursor paged. Items are
// { id: 'post-<id>', post }. Polled every FEED_POLL_MS while the tab is visible and read again on
// focus; each answer is merged by mergeFeedPoll, so posts on screen never move, local changes are
// not undone, and new posts wait in `data.incoming` (shown with showFeedIncoming).
export function useHomeFeed({ enabled = true } = {}) {
  const userId = useSessionUserId()
  const client = useQueryClient()
  return useInfiniteQuery({
    queryKey: socialKeys.feed(userId),
    enabled: Boolean(userId) && enabled,
    initialPageParam: null,
    queryFn: async ({ pageParam, signal }) => {
      const data = await feedApi.getFeed({ cursor: pageParam, signal })
      if (!data || !Array.isArray(data.items)) throw new Error('Unexpected Feed page')
      return { items: data.items.map(normalizeFeedPost).filter(Boolean).map(post => ({ id: `post-${post.id}`, post })), nextCursor: data.nextCursor ?? null, hasMore: data.hasMore === true }
    },
    getNextPageParam: last => (last.hasMore && last.nextCursor ? last.nextCursor : undefined),
    refetchInterval: FEED_POLL_MS,
    refetchIntervalInBackground: false,
    refetchOnWindowFocus: true,
    staleTime: FEED_POLL_MS - 1_000,
    structuralSharing: pollMerge((old, next) => {
      const { data, changed } = mergeFeedPoll(old, next)
      // Changed counts are read from the post itself (exact count and the viewer's like state).
      if (changed.length) queueMicrotask(() => changed.forEach(postId => client.invalidateQueries({ queryKey: socialKeys.post(userId, postId), exact: true })))
      return data
    }),
    retry: (count, error) => count < 1 && !isFeedUnavailable(error) && !(error?.response?.status >= 400 && error?.response?.status < 500),
  })
}

export function showFeedIncoming(client, userId, ids = null) {
  asLocalWrite(() => client.setQueryData(socialKeys.feed(userId), data => showIncoming(data, ids)))
}

// Posts created in this session and not yet in the Feed (shown first until the Feed has them).
export function usePendingPosts() {
  const userId = useSessionUserId()
  return useQuery({ queryKey: socialKeys.pending(userId), queryFn: () => [], initialData: [], staleTime: Infinity, enabled: false }).data ?? []
}
export function addPendingPost(client, userId, post) {
  if (post) client.setQueryData(socialKeys.pending(userId), (posts = []) => [{ ...post, followedAuthor: false }, ...posts.filter(item => item.id !== post.id)])
}
export function dropPendingPosts(client, userId, ids) {
  if (ids.size) client.setQueryData(socialKeys.pending(userId), (posts = []) => (posts.some(post => ids.has(post.id)) ? posts.filter(post => !ids.has(post.id)) : posts))
}

// GET /api/v1/posts/{id}: the viewer's like state for a post whose list entry does not carry it
// (Feed items). Fetched once per rendered post and cached; never polled.
export function useSocialPostDetail(postId, { enabled = true } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: socialKeys.post(userId, postId),
    enabled: Boolean(userId && postId) && enabled,
    queryFn: async ({ signal }) => normalizeSocialPost(await socialApi.getPost(postId, { signal })),
    staleTime: 60_000,
    retry: noClientRetry,
  })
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
// Never retried (a retry could publish twice); no mock fallback. `onCreated` lets the feed show
// the new post at once, before any projection (Feed) has received it.
export function useCreateSocialPost({ onCreated } = {}) {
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
    onSuccess: (post, _vars, _context, { client }) => {
      const userId = getSessionUserId()
      if (!userId) return
      client.invalidateQueries({ queryKey: socialKeys.posts(userId), exact: true })
      if (post) client.setQueryData(socialKeys.post(userId, post.id), post)
      addPendingPost(client, userId, post)
      onCreated?.(post, client, userId)
    },
  })
}

// Like / unlike (PUT / DELETE are idempotent). The change shows at once and is rolled back if the
// request fails; the server's count wins when it answers.
export function useSetPostLike() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'like'],
    retry: false,
    mutationFn: ({ postId, liked }) => socialApi.setPostLike(postId, liked),
    onMutate: async ({ postId, liked }, { client }) => {
      const userId = getSessionUserId()
      if (!userId) return {}
      await client.cancelQueries({ queryKey: socialKeys.post(userId, postId) })
      const saved = snapshot(client, userId)
      patchSocialPost(client, userId, postId, post => ({ liked, engagement: { ...post.engagement, likes: Math.max(0, post.engagement.likes + (liked ? 1 : -1)) } }))
      return { saved }
    },
    onError: (_e, _v, context, { client }) => restore(client, context?.saved),
    onSuccess: (result, { postId }, _context, { client }) => {
      const userId = getSessionUserId()
      if (!userId || !result) return
      patchSocialPost(client, userId, postId, post => ({ liked: result.liked, engagement: { ...post.engagement, likes: Number(result.likeCount) } }))
    },
  })
}

export function useDeleteSocialPost() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'delete-post'],
    retry: false,
    mutationFn: postId => socialApi.deletePost(postId),
    onSuccess: (_r, postId, _context, { client }) => {
      const userId = getSessionUserId()
      if (userId) removeSocialPost(client, userId, postId)
    },
  })
}

// GET /api/v1/posts/{id}/comments, newest first, COMMENTS_PAGE_SIZE per page. The UI shows them
// oldest at the top and loads earlier ones on demand. Fetched when the comments are opened, then
// polled while they stay open and the tab is visible (mergeCommentPoll keeps local likes).
export function usePostComments(postId, { enabled = true } = {}) {
  const userId = useSessionUserId()
  return useInfiniteQuery({
    queryKey: socialKeys.comments(userId, postId),
    enabled: Boolean(userId && postId) && enabled,
    initialPageParam: 0,
    queryFn: async ({ pageParam, signal }) => page(await socialApi.listComments(postId, { page: pageParam, size: socialApi.COMMENTS_PAGE_SIZE, signal }), normalizeComment),
    getNextPageParam: last => (hasMore(last) ? last.page + 1 : undefined),
    refetchInterval: FEED_POLL_MS,
    refetchIntervalInBackground: false,
    refetchOnWindowFocus: true,
    staleTime: FEED_POLL_MS - 1_000,
    structuralSharing: pollMerge(mergeCommentPoll),
    retry: noClientRetry,
  })
}

const bumpComments = (client, userId, postId, delta) =>
  patchSocialPost(client, userId, postId, post => ({ engagement: { ...post.engagement, comments: Math.max(0, post.engagement.comments + delta) } }))

export function useCreateComment() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'create-comment'],
    retry: false,
    mutationFn: ({ postId, content }) => socialApi.createComment(postId, content).then(normalizeComment),
    onSuccess: (_c, { postId }, _context, { client }) => {
      const userId = getSessionUserId()
      if (!userId) return
      client.invalidateQueries({ queryKey: socialKeys.comments(userId, postId) })
      bumpComments(client, userId, postId, 1)
    },
  })
}

export function useDeleteComment() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'delete-comment'],
    retry: false,
    mutationFn: ({ commentId }) => socialApi.deleteComment(commentId),
    onSuccess: (_r, { commentId, postId }, _context, { client }) => {
      const userId = getSessionUserId()
      if (!userId) return
      asLocalWrite(() => client.setQueryData(socialKeys.comments(userId, postId), data => data && ({
        ...data, pages: data.pages.map(p => ({ ...p, items: p.items.filter(comment => comment.id !== commentId), total: Math.max(0, p.total - 1) })),
      })))
      bumpComments(client, userId, postId, -1)
    },
  })
}

// Like / unlike a comment (PR #93), shown at once and rolled back on failure.
function patchComment(client, key, commentId, patch) {
  markLocal('comment', commentId)
  asLocalWrite(() => client.setQueryData(key, data => data && ({
    ...data, pages: data.pages.map(p => ({ ...p, items: p.items.map(comment => (comment.id === commentId ? { ...comment, ...patch(comment) } : comment)) })),
  })))
}
export function useSetCommentLike() {
  return useMutation({
    mutationKey: [SOCIAL_ROOT, 'comment-like'],
    retry: false,
    mutationFn: ({ commentId, liked }) => socialApi.setCommentLike(commentId, liked),
    onMutate: async ({ commentId, postId, liked }, { client }) => {
      const userId = getSessionUserId()
      if (!userId) return {}
      const key = socialKeys.comments(userId, postId)
      await client.cancelQueries({ queryKey: key })
      const saved = client.getQueryData(key)
      patchComment(client, key, commentId, comment => ({ liked, likeCount: Math.max(0, comment.likeCount + (liked ? 1 : -1)) }))
      return { key, saved }
    },
    onError: (_e, _v, context, { client }) => { if (context?.key) asLocalWrite(() => client.setQueryData(context.key, context.saved)) },
    onSuccess: (result, { commentId }, context, { client }) => {
      if (context?.key && result) patchComment(client, context.key, commentId, () => ({ liked: result.liked, likeCount: Number(result.likeCount) }))
    },
  })
}
