import { FEED_ITEM_TYPES } from '@/shared/constants'

export const FEED_TABS = Object.freeze([
  { id: 'all', label: 'All Posts' },
  { id: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY, label: 'Tutoring Requests' },
  { id: FEED_ITEM_TYPES.SOCIAL_POST, label: 'Community Posts' },
])

export function filterFeedPosts(posts, selectedTab) {
  return selectedTab === 'all' ? posts : posts.filter(post => post.type === selectedTab)
}
