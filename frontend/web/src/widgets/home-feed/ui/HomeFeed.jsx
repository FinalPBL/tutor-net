import { useAccountMode } from '@/features/account-mode/model/accountMode'
import { ROLES } from '@/shared/constants'
import { useEffect, useId, useMemo, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { getApplication, withdrawOffer } from '@/entities/opportunity'
import { sharePost } from '@/features/share-post'
import { Composer } from '@/widgets/home-feed/ui/Composer'
import { FeedTabs } from '@/widgets/home-feed/ui/FeedTabs'
import { PostCard } from '@/widgets/home-feed/ui/PostCard'
import { FEED_TABS, filterFeedPosts } from '@/widgets/home-feed/model/feedTabs'
import { HOME_STYLES } from '@/shared/ui/homeStyles'

const hiddenPostsKey = actorId => `tutornet:hidden-feed-posts:${actorId || 'anonymous'}`
function readHiddenPosts(key) {
  if (typeof window === 'undefined') return []
  try {
    const parsed = JSON.parse(window.localStorage.getItem(key) ?? '[]')
    return Array.isArray(parsed) ? parsed.filter(id => typeof id === 'string') : []
  } catch { return [] }
}

export function HomeFeed({ user, userInitials, posts, applications, onApply, composerUser, onCreateRequest }) {
  const account = useAccountMode()
  const panelId = useId()
  const navigate = useNavigate()
  const storageKey = hiddenPostsKey(user?.id)
  const [hiddenPostIds, setHiddenPostIds] = useState(() => readHiddenPosts(storageKey))
  const [selectedTab, setSelectedTab] = useState('all')
  const visiblePosts = posts.filter((post) => !hiddenPostIds.includes(post.id))
  const filteredPosts = useMemo(() => filterFeedPosts(visiblePosts, selectedTab), [selectedTab, visiblePosts])

  useEffect(() => {
    let active = true
    queueMicrotask(() => { if (active) setHiddenPostIds(readHiddenPosts(storageKey)) })
    return () => { active = false }
  }, [storageKey])
  const hidePost = (postId) => setHiddenPostIds((current) => {
    const next = current.includes(postId) ? current : [...current, postId]
    try { window.localStorage.setItem(storageKey, JSON.stringify(next)) } catch { /* local persistence is best effort */ }
    return next
  })
  const handleSend = post => sharePost(post.id, post.author?.name ? `${post.author.name}'s post` : 'TutorNET post')

  return (
    <>
      <Composer user={composerUser} userInitials={userInitials} onCreateRequest={onCreateRequest} />
      <FeedTabs panelId={panelId} selectedTab={selectedTab} onChange={setSelectedTab} />
      <div id={panelId} role="tabpanel" aria-label={FEED_TABS.find(tab => tab.id === selectedTab)?.label} tabIndex={0} className={`${HOME_STYLES.feedContent} focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}>
      {!filteredPosts.length && (
        <p role="status" className="rounded-xl border border-dashed border-stone-200 bg-white px-4 py-8 text-center text-sm text-stone-500">
          No posts in this category yet.
        </p>
      )}
      {visiblePosts.map((post) => (
        <div key={post.id} style={{ display: filteredPosts.includes(post) ? 'contents' : 'none' }}>
        <PostCard
          post={post}
          onDismiss={hidePost}
          offer={getApplication(post.request?.id, applications)}
          onOpen={post.request ? () => navigate(ROUTES.opportunityDetail(post.request.id), { state: { origin: 'home' } }) : undefined}
          applications={applications}
          onWithdraw={() => withdrawOffer(post.request.id)}
          onApply={post.request?.createdBy === user?.id ? undefined : onApply}
          canApply={account.mode === ROLES.TUTOR && post.request?.createdBy !== user?.id}
          onSend={() => handleSend(post)}
        />
        </div>
      ))}
      </div>
    </>
  )
}
