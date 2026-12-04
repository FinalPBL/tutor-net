import { api } from '@/shared/api'

export const getFeedPosts = () => []

export async function publishSocialPost({ content, attachments = [] }) {
  if (attachments.length > 1) throw Object.assign(new Error('Social Content supports one image per post.'), { code: 'UNSUPPORTED_ATTACHMENT_COUNT' })
  const imageObjectKey = attachments[0]?.objectKey
  const { data } = await api.post('/api/v1/posts', { content, ...(imageObjectKey ? { imageObjectKey } : {}) })
  return data
}
