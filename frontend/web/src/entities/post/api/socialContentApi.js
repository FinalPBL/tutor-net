import { api } from '@/shared/api'

// Social Content Service through the shared Axios client and the single VITE_API_URL.
// Contract: services/social-content-service SocialContentController (verified in Phase 3A).
// Lists answer { items, page, size, totalElements }.
const POSTS = '/api/v1/posts'
export const POSTS_PAGE_SIZE = 10
export const COMMENTS_PAGE_SIZE = 10

export async function listPosts({ page = 0, size = POSTS_PAGE_SIZE, signal } = {}) {
  return (await api.get(POSTS, { params: { page, size }, signal })).data
}
export async function createPost({ content, imageObjectKey }, { signal } = {}) {
  return (await api.post(POSTS, imageObjectKey ? { content, imageObjectKey } : { content }, { signal })).data
}
// One post with the viewer's own like state (`likedByActor`).
export async function getPost(postId, { signal } = {}) {
  return (await api.get(`${POSTS}/${encodeURIComponent(postId)}`, { signal })).data
}
export async function deletePost(postId, { signal } = {}) {
  await api.delete(`${POSTS}/${encodeURIComponent(postId)}`, { signal })
}
// PUT likes (idempotent), DELETE unlikes; both answer { liked, likeCount }.
export async function setPostLike(postId, liked, { signal } = {}) {
  const url = `${POSTS}/${encodeURIComponent(postId)}/like`
  return (await (liked ? api.put(url, undefined, { signal }) : api.delete(url, { signal }))).data
}
export async function getPostImageUrl(postId, { signal } = {}) {
  return (await api.get(`${POSTS}/${encodeURIComponent(postId)}/image-url`, { signal })).data
}
export async function listComments(postId, { page = 0, size = COMMENTS_PAGE_SIZE, signal } = {}) {
  return (await api.get(`${POSTS}/${encodeURIComponent(postId)}/comments`, { params: { page, size }, signal })).data
}
export async function createComment(postId, content, { signal } = {}) {
  return (await api.post(`${POSTS}/${encodeURIComponent(postId)}/comments`, { content }, { signal })).data
}
export async function deleteComment(commentId, { signal } = {}) {
  await api.delete(`/api/v1/comments/${encodeURIComponent(commentId)}`, { signal })
}
// PR #93: PUT likes a comment (idempotent), DELETE unlikes; both answer { liked, likeCount }.
export async function setCommentLike(commentId, liked, { signal } = {}) {
  const url = `/api/v1/comments/${encodeURIComponent(commentId)}/like`
  return (await (liked ? api.put(url, undefined, { signal }) : api.delete(url, { signal }))).data
}

// Image upload: the service issues a short-lived presigned PUT URL for one image
// (image/jpeg, image/png, image/webp; at most 10 MB), then the post references its objectKey.
export async function createImageUpload({ contentType, contentLength }, { signal } = {}) {
  return (await api.post('/api/v1/images/upload-url', { contentType, contentLength }, { signal })).data
}
// The presigned URL already carries its authorization: the file goes straight to object storage
// with fetch, never through the API client (which would attach the user's bearer token).
export async function putToPresignedUrl(url, file, contentType, { signal } = {}) {
  const response = await fetch(url, { method: 'PUT', body: file, headers: { 'Content-Type': contentType }, signal })
  if (!response.ok) throw Object.assign(new Error(`Image upload failed (${response.status})`), { status: response.status })
}
