import { api } from '@/shared/api'
import { queryClient } from '@/shared/api/queryClient'
import { socialApiEnabled } from '@/features/feed/model/useSocialHomeFeed'
import { validateMedia } from '@/features/create-post/model/validateMedia'
import { MEDIA_RULES } from '@/features/create-post/model/constants'
import { addSocialPost } from '@/entities/post'
import { FEED_ITEM_TYPES, LOCATIONS } from '@/shared/constants'
import { mockDelay } from '@/shared/utils/mockDelay'
import { POST_MAX_LENGTH, POST_VISIBILITY, MOCK_POST_DELAY_MS } from '@/features/create-post/model/constants'

export async function createPost(user, { content, attachments = [], visibility = POST_VISIBILITY.PUBLIC }) {
  if ((!content.trim() && !attachments.length) || content.length > POST_MAX_LENGTH) throw new Error('Add text or an attachment, up to 1000 characters.')
  if (!Object.values(POST_VISIBILITY).includes(visibility)) throw new Error('Select a valid visibility.')
  if (attachments.some(file => !Object.values(MEDIA_RULES).some(rule => rule.types.includes(file.type)))) throw new Error('Unsupported attachment type.')
  for (const [kind, rule] of Object.entries(MEDIA_RULES)) {
    if (validateMedia(attachments.filter(file => rule.types.includes(file.type)), kind).some(item => item.error)) throw new Error('Some attachments exceed the allowed file limits.')
  }
  if (socialApiEnabled) {
    if (visibility !== POST_VISIBILITY.PUBLIC || attachments.length) {
      throw new Error('This feed currently supports public text posts.')
    }
    if (!content.trim()) throw new Error('Add text to publish a post.')
    const { data } = await api.post('/api/v1/posts', { content: content.trim() })
    await queryClient.invalidateQueries({ queryKey: ['social-feed'] })
    return data
  }
  await mockDelay(MOCK_POST_DELAY_MS)
  return addSocialPost({
    id: crypto.randomUUID(), type: FEED_ITEM_TYPES.SOCIAL_POST,
    author: { id: user.id, name: user.name, initials: user.initials, subtitle: `${user.roles[0]} · ${user.location ?? LOCATIONS.DA_NANG} · Just now` },
    content: content.trim(), attachments, visibility, createdAt: Date.now(),
    engagement: { likes: 0, comments: 0 },
  })
}
