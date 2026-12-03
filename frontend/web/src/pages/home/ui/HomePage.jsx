import { useEffect, useMemo } from 'react'
import { useQueryClient } from '@tanstack/react-query'
import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { useFollow } from '@/features/follow-user'
import { ROLES, FEED_ITEM_TYPES } from '@/shared/constants'
import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
import { describeRequest, getMarketplaceLoadErrorMessage, useMyOffers, useOpenOpportunities } from '@/entities/opportunity'
import { dropPendingPosts, getSocialErrorMessage, isFeedUnavailable, showFeedIncoming, useHomeFeed, usePendingPosts, useSocialPosts } from '@/entities/post'
import { useSessionUserId } from '@/entities/profile'
import { useSkillLookup } from '@/entities/skill'
import { getCurrentUser } from '@/entities/user'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeFeed } from '@/widgets/home-feed'
import { HomeLayout } from '@/widgets/home-layout'
import { HomeActivity } from '@/widgets/profile-sidebar/ui/HomeActivity'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import { mergeRanked } from '../model/mergeRanked'

const EMPTY = []
const time = value => (value ? Date.parse(value) || 0 : 0)

// Home: the ranked Feed of community posts (Feed Service) with each post read from Social Content;
// posts created here show first until the Feed has them. When the Feed is not reachable, the
// newest Social Content posts are shown instead and the page says so. Tutors also see OPEN
// Marketplace requests; a Marketplace failure never hides the posts.
export function HomePage() {
  const account = useAccountMode()
  const tutorMode = account.mode === ROLES.TUTOR
  const userId = useSessionUserId()
  const client = useQueryClient()
  const feed = useHomeFeed()
  const feedDown = feed.isError && isFeedUnavailable(feed.error)
  const latest = useSocialPosts({ enabled: feedDown })
  const pending = usePendingPosts()
  const open = useOpenOpportunities({ enabled: tutorMode })
  const offers = useMyOffers({ enabled: tutorMode })
  const lookup = useSkillLookup()
  const myOffers = offers.data ?? EMPTY
  const user = { ...getCurrentUser(), applicationsCount: myOffers.length, ...account.user }

  // One entry per post: a ranking change between pages can return a post twice.
  const ranked = useMemo(() => {
    const all = feedDown
      ? (latest.data?.pages ?? EMPTY).flatMap(page => page.items).map(post => ({ id: `post-${post.id}`, post }))
      : (feed.data?.pages ?? EMPTY).flatMap(page => page.items)
    const seen = new Set()
    return all.filter(item => !seen.has(item.post.id) && seen.add(item.post.id))
  }, [feedDown, latest.data, feed.data])
  // New posts found by the Feed poll wait above the list; the viewer's own new posts take the
  // place of their pending copy at once (same spot, nothing moves).
  const incoming = feedDown ? EMPTY : feed.data?.incoming ?? EMPTY
  useEffect(() => {
    const mine = new Set(pending.map(post => post.id))
    const own = new Set(incoming.filter(item => mine.has(item.post.id)).map(item => item.post.id))
    if (own.size) showFeedIncoming(client, userId, own)
  }, [incoming, pending, client, userId])

  // Pending posts the Feed now returns are no longer pending.
  useEffect(() => {
    const seen = new Set(ranked.map(item => item.post.id))
    dropPendingPosts(client, userId, new Set(pending.filter(post => seen.has(post.id)).map(post => post.id)))
  }, [ranked, pending, client, userId])

  const items = useMemo(() => {
    const seen = new Set(ranked.map(item => item.post.id))
    const fresh = pending.filter(post => !seen.has(post.id)).map(post => ({ id: `post-${post.id}`, post }))
    const social = [...fresh, ...ranked].map(item => ({ ...item, type: FEED_ITEM_TYPES.SOCIAL_POST, createdAt: item.post.createdAt }))
    if (!tutorMode) return social
    const offerFor = new Map(myOffers.map(offer => [offer.opportunityId, offer]))
    const requests = (open.data?.pages ?? EMPTY).flat().filter(request => request.learnerUserId !== userId).map(request => ({
      id: `request-${request.id}`, type: FEED_ITEM_TYPES.TUTORING_OPPORTUNITY, createdAt: time(request.createdAt),
      request, view: describeRequest(request, lookup), offer: offerFor.get(request.id),
    })).sort((a, b) => b.createdAt - a.createdAt)
    return mergeRanked(social, requests)
  }, [ranked, pending, open.data, tutorMode, myOffers, userId, lookup])

  const posts = feedDown ? latest : feed
  const loading = posts.isPending && !pending.length
  const error = posts.isError && !(posts === feed && feedDown) ? getSocialErrorMessage(posts.error, 'load') : null
  const notices = [
    feedDown && 'Ranking is not available right now; showing the newest posts.',
    tutorMode && open.isError && getMarketplaceLoadErrorMessage(open.error),
  ].filter(Boolean)
  // Follow is offered only where the Backend says whether the viewer follows the author: Feed items.
  const follow = useFollow()
  const followFor = post => (post.source === 'feed' && post.authorUserId && post.authorUserId !== userId
    ? { followed: post.followedAuthor, pending: follow.isPending(post.authorUserId), toggle: () => follow.set(post.authorUserId, !post.followedAuthor), error: follow.errorFor(post.authorUserId) }
    : null)
  const header = <AppHeader logoSrc={logoSrc} activeId={NAV_IDS.HOME} userInitials={user.initials} />

  return (
    <HomeLayout
      header={header}
      left={<ProfileSidebar user={user} showActivity={false} />}
      center={<HomeFeed userInitials={user.initials} items={items} composerUser={user}
        loading={loading} error={error} notices={notices} followFor={followFor}
        incomingCount={incoming.length} onShowIncoming={() => showFeedIncoming(client, userId)} onRetry={() => { posts.refetch(); if (tutorMode) open.refetch() }}
        hasMore={Boolean(posts.hasNextPage || (tutorMode && open.hasNextPage))} loadingMore={posts.isFetchingNextPage || open.isFetchingNextPage}
        onLoadMore={() => { if (posts.hasNextPage) posts.fetchNextPage(); if (tutorMode && open.hasNextPage) open.fetchNextPage() }} />}
      right={<>{tutorMode && <HomeActivity offers={offers} />}<PeopleYouMayKnow /></>}
    />
  )
}
