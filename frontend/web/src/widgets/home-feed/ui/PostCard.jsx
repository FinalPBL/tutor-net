import { useNetwork, toggleFollowRemote } from '@/entities/user'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { FEED_ITEM_TYPES } from '@/shared/constants'
import { usePostSaved } from '@/entities/post'
import { Card, PostHeader, PostActionBar, HOME_STYLES } from '@/shared/ui'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { PostAttachments } from '@/widgets/home-feed/ui/PostAttachments'
import { TextBody } from '@/widgets/home-feed/ui/TextBody'

export function PostCard({ post, onDismiss, offer, applications, onApply, onWithdraw, onSend, onOpen, canApply = true }) {
  const isTutorRequest = post.type === FEED_ITEM_TYPES.TUTORING_OPPORTUNITY
  const network = useNetwork()
  const followed = network.followedIds.includes(post.author.id)
  const toggleAuthorFollow = () => toggleFollowRemote(post.author.id).catch(() => undefined)
  const [saved, toggleSaved] = usePostSaved(post.id)

  if (isTutorRequest) return (
    <OpportunityCard variant="feed" post={post} offer={offer} applications={applications}
      onDismiss={() => onDismiss(post.id)} onOpen={onOpen} onApply={onApply ? () => onApply(post.request) : undefined} canApply={canApply}
      onWithdraw={onWithdraw} />
  )

  return (
    <Card as="article" padding={POST_HEADER_TOKENS.cardPadding} className={HOME_STYLES.postCard}>
      <PostHeader
        author={post.author}
        followed={followed}
        onToggleFollow={toggleAuthorFollow}
        onDismiss={() => onDismiss(post.id)}
      />
      <div className={`${POST_HEADER_TOKENS.bodySpacing} rounded-lg border border-stone-200`}>
        <TextBody content={post.content} />
        {post.attachments?.length > 0 && <div className="px-5 pb-4"><PostAttachments attachments={post.attachments} /></div>}
        <PostActionBar postId={post.id} saved={saved} onToggleSaved={toggleSaved} initialLikes={post.engagement?.likes} commentCount={post.engagement?.comments} onSend={onSend} />
      </div>
    </Card>
  )
}
