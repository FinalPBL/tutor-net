import { validateMedia } from '@/features/create-post/model/validateMedia'
import { MEDIA_RULES } from '@/features/create-post/model/constants'
import { POST_MAX_LENGTH, POST_VISIBILITY } from '@/features/create-post/model/constants'

export async function createPost(user, { content, attachments = [], visibility = POST_VISIBILITY.PUBLIC } = {}, { publish = unavailablePublish } = {}) {
  if ((!content.trim() && !attachments.length) || content.length > POST_MAX_LENGTH) throw new Error('Add text or an attachment, up to 1000 characters.')
  if (!Object.values(POST_VISIBILITY).includes(visibility)) throw new Error('Select a valid visibility.')
  if (attachments.some(file => !Object.values(MEDIA_RULES).some(rule => rule.types.includes(file.type)))) throw new Error('Unsupported attachment type.')
  for (const [kind, rule] of Object.entries(MEDIA_RULES)) {
    if (validateMedia(attachments.filter(file => rule.types.includes(file.type)), kind).some(item => item.error)) throw new Error('Some attachments exceed the allowed file limits.')
  }
  return publish({ user, content: content.trim(), attachments, visibility })
}

async function unavailablePublish() {
  throw Object.assign(new Error('Social content creation is unavailable until the service contract is integrated.'), { code: 'SOCIAL_CONTENT_API_UNAVAILABLE' })
}
