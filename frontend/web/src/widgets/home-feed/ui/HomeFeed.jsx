import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { getApplication, withdrawOffer } from '@/entities/opportunity'
import { Composer } from '@/widgets/home-feed/ui/Composer'
import { PostCard } from '@/widgets/home-feed/ui/PostCard'

function handleSend() {}

export function HomeFeed({ userInitials, posts, applications, onApply }) {
  const navigate = useNavigate()
  const [hiddenPostIds, setHiddenPostIds] = useState([])
  const visiblePosts = posts.filter((post) => !hiddenPostIds.includes(post.id))

  const hidePost = (postId) => setHiddenPostIds((current) => [...current, postId])

  return (
    <>
      <Composer userInitials={userInitials} />
      {visiblePosts.map((post) => (
        <PostCard
          key={post.id}
          post={post}
          onDismiss={hidePost}
          offer={getApplication(post.request?.id, applications)}
          onOpen={post.request ? () => navigate(ROUTES.opportunityDetail(post.request.id), { state: { origin: 'home' } }) : undefined}
          applications={applications}
          onWithdraw={() => withdrawOffer(post.request.id)}
          onApply={onApply}
          onSend={handleSend}
        />
      ))}
    </>
  )
}
