import { useInboxActorId, useNetwork } from '@/entities/user'
import { FollowButton } from '@/features/follow-user'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { FEED_ITEM_TYPES } from '@/shared/constants'
import { usePostSaved } from '@/entities/post'
import { Card, PostHeader, PostActionBar, HOME_STYLES } from '@/shared/ui'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { PostAttachments } from '@/widgets/home-feed/ui/PostAttachments'
import { TextBody } from '@/widgets/home-feed/ui/TextBody'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

export function PostCard({ post, onDismiss, offer, applications, onApply, onWithdraw, onSend, onOpen, canApply = true }) {
  const isTutorRequest = post.type === FEED_ITEM_TYPES.TUTORING_OPPORTUNITY
  const actorId = useInboxActorId()
  const network = useNetwork()
  const followed = network.followedIds.includes(post.author.id)
  const authorId = post.author?.id ?? ''
  const remoteFollow = !isTutorRequest && UUID.test(actorId ?? '') && UUID.test(authorId) && actorId !== authorId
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
        followControl={remoteFollow ? <FollowButton person={post.author} /> : null}
        showFollow={remoteFollow}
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
