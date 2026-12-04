import { validateMedia } from '@/features/create-post/model/validateMedia'
import { MEDIA_RULES } from '@/features/create-post/model/constants'
import { POST_MAX_LENGTH, POST_VISIBILITY } from '@/features/create-post/model/constants'
import { publishSocialPost } from '@/entities/post'

export async function createPost(user, { content, attachments = [], visibility = POST_VISIBILITY.PUBLIC } = {}, { publish = publishSocialPost } = {}) {
  if ((!content.trim() && !attachments.length) || content.length > POST_MAX_LENGTH) throw new Error('Add text or an attachment, up to 1000 characters.')
  if (!Object.values(POST_VISIBILITY).includes(visibility)) throw new Error('Select a valid visibility.')
  if (attachments.some(file => !Object.values(MEDIA_RULES).some(rule => rule.types.includes(file.type)))) throw new Error('Unsupported attachment type.')
  for (const [kind, rule] of Object.entries(MEDIA_RULES)) {
    if (validateMedia(attachments.filter(file => rule.types.includes(file.type)), kind).some(item => item.error)) throw new Error('Some attachments exceed the allowed file limits.')
  }
  return publish({ user, content: content.trim(), attachments, visibility })
}
