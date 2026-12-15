import { FEED_ITEM_TYPES } from '@/shared/constants'

function text(value) {
  return typeof value === 'string' && value.trim() ? value.trim() : undefined
}

function initials(name) {
  return name.split(/\s+/).map(part => part[0]).join('').slice(0, 2).toUpperCase() || 'TN'
}

function authorFor(item, payload) {
  const name = text(payload.authorName) ?? 'TutorNET member'
  return {
    id: item.authorUserId,
    name,
    initials: initials(name),
    avatarUrl: text(payload.authorAvatarUrl),
    subtitle: item.publishedAt ?? '',
  }
}

export function mapFeedItem(item) {
  if (!item || !item.itemType || !item.itemId || !item.sourceId) return null
  const payload = item.payload && typeof item.payload === 'object' ? item.payload : {}
  const author = authorFor(item, payload)

  if (item.itemType === FEED_ITEM_TYPES.SOCIAL_POST || item.itemType === 'SOCIAL_POST') {
    return {
      id: item.itemId,
      sourceId: item.sourceId,
      type: FEED_ITEM_TYPES.SOCIAL_POST,
      author,
      content: text(payload.contentPreview) ?? '',
      createdAt: item.publishedAt,
      engagement: {
        likes: Number.isFinite(payload.likeCount) ? payload.likeCount : Number(payload.engagement?.likes) || 0,
        comments: Number.isFinite(payload.commentCount) ? payload.commentCount : Number(payload.engagement?.comments) || 0,
      },
    }
  }

  if (item.itemType === FEED_ITEM_TYPES.TUTORING_OPPORTUNITY || item.itemType === 'TUTORING_OPPORTUNITY') {
    return {
      id: item.itemId,
      type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY,
      author,
      createdAt: item.publishedAt,
      source: 'remote',
      request: {
        id: item.sourceId,
        title: text(payload.title) ?? 'Tutoring opportunity',
        description: text(payload.descriptionPreview),
        subjectId: text(payload.subjectId),
        subjectName: text(payload.subjectName),
        gradeId: text(payload.gradeId),
        gradeName: text(payload.gradeName),
        teachingMode: text(payload.teachingMode),
        locationSummary: text(payload.locationSummary),
        onlinePlatform: text(payload.onlinePlatform),
        sessionsPerWeek: payload.sessionsPerWeek,
        feeSummary: text(payload.feeSummary),
      },
    }
  }

  return null
}

export function toRemoteOpportunityDetail(opportunity) {
  return { source: 'remote', opportunity }
}
