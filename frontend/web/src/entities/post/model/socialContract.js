import { FEED_ITEM_TYPES } from '@/shared/constants'

// Social Content contract → the feed post shape the Home feed already renders.
// Post: id, authorUserId, content, imageObjectKey, status, createdAt, updatedAt, likeCount,
// commentCount, likedByActor. There is no author profile, visibility or attachment list.
export const SOCIAL_IMAGE_RULES = Object.freeze({ types: ['image/jpeg', 'image/png', 'image/webp'], maxSize: 10 * 1024 * 1024, sizeLabel: '10 MB', maxCount: 1 })

const time = value => {
  const ms = value ? Date.parse(value) : NaN
  return Number.isNaN(ms) ? 0 : ms
}

export function normalizeSocialPost(dto) {
  if (!dto || typeof dto !== 'object' || !dto.id) return null
  return {
    id: dto.id,
    type: FEED_ITEM_TYPES.SOCIAL_POST,
    source: 'social-content',
    authorUserId: dto.authorUserId ?? null,
    content: dto.content ?? '',
    imageObjectKey: dto.imageObjectKey ?? null,
    status: dto.status ?? null,
    createdAt: time(dto.createdAt),
    updatedAt: time(dto.updatedAt),
    engagement: { likes: Number(dto.likeCount ?? 0), comments: Number(dto.commentCount ?? 0) },
    liked: dto.likedByActor === true,
  }
}

export function normalizeComment(dto) {
  if (!dto || typeof dto !== 'object' || !dto.id) return null
  return { id: dto.id, postId: dto.postId, authorUserId: dto.authorUserId ?? null, content: dto.content ?? '', createdAt: time(dto.createdAt) }
}

const initialsOf = name => name.split(/\s+/).filter(Boolean).slice(0, 2).map(part => part[0]).join('').toUpperCase() || 'TN'
// Header data for PostHeader. Names come only from a public learner profile; otherwise a neutral label.
export function socialAuthor(authorUserId, { sessionUserId, publicName, createdAt, now = Date.now() } = {}) {
  const mine = Boolean(sessionUserId) && authorUserId === sessionUserId
  const name = mine ? 'You' : publicName || 'TutorNET member'
  const minutes = createdAt ? Math.max(0, Math.round((now - createdAt) / 60000)) : null
  const ago = minutes == null ? '' : minutes < 1 ? 'Just now' : minutes < 60 ? `${minutes}m` : minutes < 1440 ? `${Math.round(minutes / 60)}h` : `${Math.round(minutes / 1440)}d`
  return { id: authorUserId, name, initials: mine ? 'ME' : initialsOf(publicName || 'TutorNET member'), subtitle: ago }
}
