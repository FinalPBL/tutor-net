import { useMemo } from 'react'
import { getFeedPosts, getCreatedPosts, useCreatedPosts } from '@/entities/post'
import { getOpportunities, initializeOpportunities, useOpportunities } from '@/entities/opportunity'
import { FEED_ITEM_TYPES } from '@/shared/constants'

const fixtures = import.meta.env?.MODE === 'test' ? getFeedPosts() : []
initializeOpportunities(fixtures.filter(post => post.request).map(post => post.request))
const fixtureIds = new Set(fixtures.filter(post => post.request).map(post => post.request.id))

function composeFeed(opportunities, socialPosts) {
  const newRequests = opportunities.filter(request => !fixtureIds.has(request.id)).map(request => ({
    id: 'feed-' + request.id, type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY,
    author: request.poster, request, createdAt: request.createdAt,
    engagement: { likes: 0, comments: 0 },
  }))
  const byId = new Map(opportunities.map(request => [request.id, request]))
  return [...socialPosts, ...newRequests, ...fixtures.map(post =>
    post.request ? { ...post, request: byId.get(post.request.id) ?? post.request } : post,
  )].sort((a, b) => (b.createdAt ?? 0) - (a.createdAt ?? 0))
}

export const getPostsForFeed = () => composeFeed(getOpportunities(), getCreatedPosts())
export function useFeedPosts() {
  const opportunities = useOpportunities()
  const socialPosts = useCreatedPosts()
  return useMemo(() => composeFeed(opportunities, socialPosts), [opportunities, socialPosts])
}
