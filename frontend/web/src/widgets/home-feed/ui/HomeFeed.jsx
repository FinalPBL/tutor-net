import { useId, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { sharePost } from '@/features/share-post'
import { PillButton } from '@/shared/ui'
import { Composer } from '@/widgets/home-feed/ui/Composer'
import { FeedTabs } from '@/widgets/home-feed/ui/FeedTabs'
import { SocialPostCard } from '@/widgets/home-feed/ui/SocialPostCard'
import { MarketplaceRequestCard } from '@/widgets/opportunity-card'
import { FEED_TABS, filterFeedPosts } from '@/widgets/home-feed/model/feedTabs'
import { HOME_STYLES } from '@/shared/ui/homeStyles'

// Home feed of real items: Social Content posts and, for tutors, OPEN Marketplace requests.
// `items` are { id, type, createdAt, post? | request?, view?, offer? } built by the Home page.
export function HomeFeed({ userInitials, items, composerUser, onCreateRequest, loading = false, error = null, onRetry, hasMore = false, loadingMore = false, onLoadMore }) {
  const panelId = useId()
  const navigate = useNavigate()
  const [hiddenIds, setHiddenIds] = useState([])
  const [selectedTab, setSelectedTab] = useState('all')
  const visible = items.filter(item => !hiddenIds.includes(item.id))
  const filtered = useMemo(() => filterFeedPosts(visible, selectedTab), [selectedTab, visible])
  const hide = id => setHiddenIds(current => [...current, id])

  return (
    <>
      <Composer user={composerUser} userInitials={userInitials} onCreateRequest={onCreateRequest} />
      <FeedTabs panelId={panelId} selectedTab={selectedTab} onChange={setSelectedTab} />
      <div id={panelId} role="tabpanel" aria-label={FEED_TABS.find(tab => tab.id === selectedTab)?.label} tabIndex={0} aria-busy={loading || loadingMore} className={`${HOME_STYLES.feedContent} focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}>
        {loading ? <p role="status" className="rounded-xl border border-stone-200 bg-white px-4 py-8 text-center text-sm text-stone-500">Loading posts…</p>
          : error ? <div role="alert" className="rounded-xl border border-red-200 bg-white px-4 py-8 text-center text-sm text-red-700">{error}{onRetry && <div className="mt-3"><PillButton onClick={onRetry}>Try again</PillButton></div>}</div>
            : !filtered.length && <p role="status" className="rounded-xl border border-dashed border-stone-200 bg-white px-4 py-8 text-center text-sm text-stone-500">No posts in this category yet.</p>}
        {filtered.map(item => item.request
          ? <MarketplaceRequestCard key={item.id} request={item.request} view={item.view} offer={item.offer} onOpen={() => navigate(ROUTES.opportunityDetail(item.request.id), { state: { origin: 'home' } })} />
          : <SocialPostCard key={item.id} post={item.post} onDismiss={() => hide(item.id)} onSend={() => sharePost(item.post.id, 'TutorNET post')} />)}
        {hasMore && <PillButton onClick={onLoadMore} disabled={loadingMore} className="w-full">{loadingMore ? 'Loading…' : 'Load more posts'}</PillButton>}
      </div>
    </>
  )
}
