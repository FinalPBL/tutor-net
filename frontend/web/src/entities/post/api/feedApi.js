import { api } from '@/shared/api'

// Feed Service (PR #93 FeedController): the viewer's ranked feed, cursor paged.
// Answers { items, nextCursor, hasMore }; an item is { itemId, itemType, sourceId, authorUserId,
// followedAuthor, publishedAt, payload }.
export const FEED_PAGE_SIZE = 10
export async function getFeed({ cursor, limit = FEED_PAGE_SIZE, itemType = 'SOCIAL_POST', signal } = {}) {
  return (await api.get('/api/v1/feed', { params: { itemType, limit, ...(cursor ? { cursor } : {}) }, signal })).data
}
