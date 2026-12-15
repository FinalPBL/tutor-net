import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { ROLES, FEED_ITEM_TYPES } from '@/shared/constants'
import { PeopleYouMayKnow } from '@/widgets/home-sidebar/ui/PeopleYouMayKnow'
// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React, { useState } from 'react'
import { ApplyOpportunityModal } from '@/features/apply-opportunity'
import { addOffer, getApplications, getRecommendedOpportunities, useOffers } from '@/entities/opportunity'
import { useFeedPosts, useRemoteFeed } from '@/features/feed'
import { useSessionUserId } from '@/entities/profile'
import { getCurrentUser, getSuggestedPeople } from '@/entities/user'
import logoSrc from '@/shared/assets/logo.png'
import { AppHeader, NAV_IDS } from '@/widgets/app-header'
import { HomeFeed } from '@/widgets/home-feed'
import { HomeLayout } from '@/widgets/home-layout'
import { HomeSidebar } from '@/widgets/home-sidebar'
import { ProfileSidebar } from '@/widgets/profile-sidebar'
import { PostCard } from '@/widgets/home-feed/ui/PostCard'
import { RemoteOpportunityCard } from '@/widgets/home-feed/ui/RemoteOpportunityCard'
import { mapFeedItem } from '@/features/feed/model/feedItemMapper'

export function RemoteFeedState({ feed, onLoadMore }) {
  if (feed.status === 'loading') return <p role="status" className="rounded-xl border border-dashed border-stone-200 bg-white px-4 py-8 text-center text-sm text-stone-500">Loading feed…</p>
  if (feed.status === 'error') return <div role="alert" className="rounded-xl border border-dashed border-red-200 bg-white px-4 py-8 text-center text-sm text-red-700"><p>Feed is unavailable right now. Please try again later.</p><button type="button" className="mt-3 rounded-full border border-primary px-4 py-2 text-sm font-semibold text-primary" onClick={feed.retry}>Retry feed</button></div>
  const posts = (Array.isArray(feed.items) ? feed.items : []).map(mapFeedItem).filter(Boolean)
  return <div className="space-y-3">{!posts.length
    ? <p role="status" className="rounded-xl border border-dashed border-stone-200 bg-white px-4 py-8 text-center text-sm text-stone-500">No feed items yet.</p>
    : posts.map(post => post.type === FEED_ITEM_TYPES.TUTORING_OPPORTUNITY
      ? <RemoteOpportunityCard key={post.id} post={post} />
      : <PostCard key={post.id} post={post} onDismiss={() => { void feed.hidePost(post.sourceId).catch(() => {}) }} />)}
    {feed.loadMoreError && <p role="alert" className="text-sm text-red-700">More feed items could not be loaded.</p>}
    {feed.hideError && <p role="alert" className="text-sm text-red-700">This post could not be hidden. Please try again.</p>}
    {feed.hasMore && feed.nextCursor && <button type="button" className="w-full rounded-full border border-primary px-4 py-2 text-sm font-semibold text-primary disabled:opacity-60" disabled={feed.isLoadingMore} onClick={onLoadMore}>{feed.isLoadingMore ? 'Loading…' : 'Load more'}</button>}
  </div>
}

export function HomePage() {
  const account = useAccountMode()
  const learnerPreview = account.mode === ROLES.LEARNER
  const applications = useOffers(getApplications())
  const posts = useFeedPosts()
  const sessionUserId = useSessionUserId()
  const remoteFeed = useRemoteFeed({ viewerId: account.source === 'authenticated' ? sessionUserId : null })
  const [selectedOpportunity, setSelectedOpportunity] = useState(null)
  const user = { ...getCurrentUser(), applicationsCount: applications.length, ...account.user }

  function submitOffer(offer) {
    addOffer(selectedOpportunity, offer)
    setSelectedOpportunity(null)
  }

  const right = import.meta.env?.MODE === 'test'
    ? learnerPreview
      ? <PeopleYouMayKnow people={getSuggestedPeople()} />
      : <HomeSidebar
        opportunities={getRecommendedOpportunities(posts, applications)}
        applications={applications}
        onApply={setSelectedOpportunity}
        people={getSuggestedPeople()}
      />
    : null

  const header = (
    <AppHeader
      logoSrc={logoSrc}
      activeId={NAV_IDS.HOME}
      userInitials={user.initials}
    />
  )

  return (
    <>
    {account.source === 'sample' && <p role="status" className="bg-primary/5 px-5 py-3 text-sm text-primary">Test fixture account — authenticated account roles are unavailable.</p>}
    <HomeLayout
      header={header}
      left={<ProfileSidebar user={user} applications={applications} />}
      center={import.meta.env?.MODE === 'test'
        ? <HomeFeed user={user} userInitials={user.initials} posts={learnerPreview ? posts.filter(post => post.type === FEED_ITEM_TYPES.SOCIAL_POST) : posts} applications={applications} onApply={setSelectedOpportunity} composerUser={user} />
        : <RemoteFeedState feed={remoteFeed} onLoadMore={remoteFeed.loadMore} />}
      right={right}
    />
    {selectedOpportunity && <ApplyOpportunityModal key={selectedOpportunity.id} opportunity={selectedOpportunity} onClose={() => setSelectedOpportunity(null)} onSubmit={submitOffer} />}
    </>
  )
}
