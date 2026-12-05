import { api } from '@/shared/api'

export const getFeedPosts = () => []

export async function publishSocialPost({ content, attachments = [], visibility = 'PUBLIC' }) {
  if (visibility !== 'PUBLIC') throw Object.assign(new Error('Connections-only posts are not available until the published Social Content contract supports visibility.'), { code: 'UNSUPPORTED_POST_VISIBILITY' })
  if (attachments.length > 1) throw Object.assign(new Error('Social Content supports one image per post.'), { code: 'UNSUPPORTED_ATTACHMENT_COUNT' })
  const imageObjectKey = attachments[0]?.objectKey
  const { data } = await api.post('/api/v1/posts', { content, ...(imageObjectKey ? { imageObjectKey } : {}) })
  return data
}
