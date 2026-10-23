import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { FEED_ITEM_TYPES } from '@/shared/constants'
import { Card, PostHeader, PostActionBar } from '@/shared/ui'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { PostAttachments } from '@/widgets/home-feed/ui/PostAttachments'
import { TextBody } from '@/widgets/home-feed/ui/TextBody'

export function PostCard({ post, onDismiss, offer, applications, onApply, onWithdraw, onSend, onOpen }) {
  const isTutorRequest = post.type === FEED_ITEM_TYPES.TUTORING_OPPORTUNITY

  if (isTutorRequest) return (
    <OpportunityCard variant="feed" post={post} engagement={post.engagement} offer={offer} applications={applications}
      onDismiss={() => onDismiss(post.id)} onOpen={onOpen} onApply={() => onApply(post.request)}
      onWithdraw={onWithdraw} onSend={onSend} />
  )

  return (
    <Card as="article" padding={POST_HEADER_TOKENS.cardPadding}>
      <PostHeader
        author={post.author}
        onDismiss={() => onDismiss(post.id)}
      />
      <div className={`${POST_HEADER_TOKENS.bodySpacing} rounded-lg border border-stone-200`}>
        <TextBody content={post.content} />
        {post.attachments?.length > 0 && <div className="px-5 pb-4"><PostAttachments attachments={post.attachments} /></div>}
        <PostActionBar initialLikes={post.engagement?.likes} commentCount={post.engagement?.comments} onSend={onSend} />
      </div>
    </Card>
  )
}