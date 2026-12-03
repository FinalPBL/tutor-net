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

// Feed item (SOCIAL_POST) → the same post shape. Feed keeps a 500-character preview and no
// like state for the viewer: `liked` is null and `preview` is true until the post itself is read
// from Social Content. `followedAuthor` is the Feed's answer for the viewer.
export function normalizeFeedPost(item) {
  if (!item || typeof item !== 'object' || !item.sourceId || item.itemType !== FEED_ITEM_TYPES.SOCIAL_POST) return null
  const payload = item.payload ?? {}
  const engagement = payload.engagement ?? {}
  return {
    id: item.sourceId,
    type: FEED_ITEM_TYPES.SOCIAL_POST,
    source: 'feed',
    authorUserId: item.authorUserId ?? null,
    content: payload.contentPreview ?? '',
    preview: true,
    imageObjectKey: payload.imageObjectKey ?? null,
    createdAt: time(item.publishedAt),
    engagement: { likes: Number(payload.likeCount ?? engagement.likes ?? 0), comments: Number(payload.commentCount ?? engagement.comments ?? 0) },
    liked: null,
    followedAuthor: item.followedAuthor === true,
  }
}

// Comment (PR #93 adds likeCount and likedByActor).
export function normalizeComment(dto) {
  if (!dto || typeof dto !== 'object' || !dto.id) return null
  return {
    id: dto.id, postId: dto.postId, authorUserId: dto.authorUserId ?? null, content: dto.content ?? '', createdAt: time(dto.createdAt),
    likeCount: Number(dto.likeCount ?? 0), liked: dto.likedByActor === true,
  }
}

const initialsOf = name => name.split(/\s+/).filter(Boolean).slice(0, 2).map(part => [...part][0]).join('').toUpperCase() || 'TN'
const ROLE_LABEL = { TUTOR: 'Tutor', LEARNER: 'Learner' }

export function relativeTime(createdAt, now = Date.now()) {
  if (!createdAt) return ''
  const minutes = Math.max(0, Math.round((now - createdAt) / 60000))
  return minutes < 1 ? 'Just now' : minutes < 60 ? `${minutes}m` : minutes < 1440 ? `${Math.round(minutes / 60)}h` : `${Math.round(minutes / 1440)}d`
}

// Header data for a post or comment author.
// - The viewer: their own Profile name (or "You").
// - Others: the Profile directory card (published profiles only). Without a card the author is
//   not visible to the viewer: a neutral label, no link, nothing guessed.
// `kind` (tutor | learner) is set only when the card says which public profile exists.
export function socialAuthor(authorUserId, { sessionUserId, card = null, ownName = null, createdAt, now = Date.now() } = {}) {
  const mine = Boolean(sessionUserId) && authorUserId === sessionUserId
  const name = mine ? ownName || 'You' : card?.fullName?.trim() || 'TutorNET member'
  const kind = !mine && card ? (card.role === 'TUTOR' ? 'tutor' : card.role === 'LEARNER' ? 'learner' : null) : null
  const ago = relativeTime(createdAt, now)
  return {
    id: authorUserId, name, initials: mine && !ownName ? 'ME' : initialsOf(name), mine, kind,
    subtitle: [kind ? ROLE_LABEL[card.role] : null, ago].filter(Boolean).join(' · '),
  }
}
