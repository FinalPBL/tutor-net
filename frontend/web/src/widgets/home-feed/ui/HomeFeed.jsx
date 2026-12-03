import { useId, useMemo, useRef, useState } from 'react'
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
// `notices` are non-blocking messages (fallback source, a failed Marketplace list); `followFor(post)`
// returns the follow control of a post's author, or null. `incomingCount` new posts found since the
// list was shown wait behind a button, so the list never moves while it is read.
export function HomeFeed({ userInitials, items, composerUser, onCreateRequest, loading = false, error = null, notices = [], onRetry, hasMore = false, loadingMore = false, onLoadMore, followFor, incomingCount = 0, onShowIncoming }) {
  const panelId = useId()
  const panel = useRef(null)
  const showIncoming = () => {
    onShowIncoming?.()
    panel.current?.scrollIntoView({ behavior: 'smooth', block: 'start' })
  }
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
      {/* The panel holds focusable cards and controls, so it is not a tab stop itself (no outline
          around the whole feed); every control inside keeps its own focus ring. Cards sit 12–16px apart. */}
      <div ref={panel} id={panelId} role="tabpanel" aria-label={FEED_TABS.find(tab => tab.id === selectedTab)?.label} aria-busy={loading || loadingMore} className={`${HOME_STYLES.feedContent} flex flex-col gap-3 sm:gap-4`}>
        <div aria-live="polite" className="empty:hidden">{incomingCount > 0 && <PillButton variant="solid" onClick={showIncoming} className="w-full">{incomingCount === 1 ? 'Show 1 new post' : `Show ${incomingCount} new posts`}</PillButton>}</div>
        {notices.map(text => <p key={text} role="status" className="border-l-2 border-amber-300 pl-3 text-xs leading-5 text-stone-600">{text}</p>)}
        {loading ? <p role="status" className="rounded-xl border border-stone-200 bg-white px-4 py-4 text-center text-sm text-stone-500">Loading posts…</p>
          : error ? <div role="alert" className="flex flex-wrap items-center justify-between gap-2 rounded-xl border border-stone-200 bg-white px-4 py-3 text-sm text-stone-700"><span className="min-w-0">{error}</span>{onRetry && <PillButton onClick={onRetry}>Try again</PillButton>}</div>
            : !filtered.length && <p role="status" className="rounded-xl border border-dashed border-stone-200 bg-white px-4 py-4 text-center text-sm text-stone-500">No posts in this category yet.</p>}
        {filtered.map(item => item.request
          ? <MarketplaceRequestCard key={item.id} request={item.request} view={item.view} offer={item.offer} onOpen={() => navigate(ROUTES.opportunityDetail(item.request.id), { state: { origin: 'home' } })} />
          : <SocialPostCard key={item.id} post={item.post} follow={followFor?.(item.post)} onDismiss={() => hide(item.id)} onSend={() => sharePost(item.post.id, 'TutorNET post')} />)}
        {hasMore && <PillButton onClick={onLoadMore} disabled={loadingMore} className="w-full">{loadingMore ? 'Loading…' : 'Load more posts'}</PillButton>}
      </div>
    </>
  )
}
