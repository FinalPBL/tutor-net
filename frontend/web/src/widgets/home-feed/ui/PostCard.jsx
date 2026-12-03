import { useAvatarImage } from '@/entities/profile'
import { useSessionUserId } from '@/entities/profile/model/profileQueries'
import { useSocialFollow } from '@/features/feed/model/useSocialHomeFeed'
import { useNetwork, toggleFollow } from '@/entities/user'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { FEED_ITEM_TYPES } from '@/shared/constants'
import { usePostSaved } from '@/entities/post'
import { Card, PostHeader, PostActionBar, HOME_STYLES } from '@/shared/ui'
import { OpportunityCard } from '@/widgets/opportunity-card'
import { PostAttachments } from '@/widgets/home-feed/ui/PostAttachments'
import { RemotePostActions } from '@/widgets/home-feed/ui/RemotePostActions'
import { profilePath } from '@/shared/config/routes'
import { TextBody } from '@/widgets/home-feed/ui/TextBody'

export function PostCard({ post, onDismiss, offer, applications, onApply, onWithdraw, onSend, onOpen, canApply = true }) {
  const isTutorRequest = post.type === FEED_ITEM_TYPES.TUTORING_OPPORTUNITY
  const network = useNetwork()
  const ownId = useSessionUserId()
  const avatar = useAvatarImage(post.remote ? post.author : null)
  const follow = useSocialFollow(post.author.id)
  const followed = post.remote ? post.followedAuthor : network.followedIds.includes(post.author.id)
  const toggleAuthorFollow = () => post.remote ? follow.mutate(followed) : toggleFollow(post.author.id)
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
        publishedAt={post.createdAt}
        authorPath={post.remote ? profilePath(post.author.id) : undefined}
        avatar={avatar}
        showFollow={!post.remote || post.author.id !== ownId}
        followPending={follow.isPending}
        followed={followed}
        onToggleFollow={toggleAuthorFollow}
        onDismiss={() => onDismiss(post.id)}
      />
      {post.remote && follow.isError && <p role="alert">Could not update follow status.</p>}
      <div className={`${POST_HEADER_TOKENS.bodySpacing} rounded-lg border border-stone-200`}>
        <TextBody content={post.content} />
        {post.attachments?.length > 0 && <div className="px-5 pb-4"><PostAttachments attachments={post.attachments} /></div>}
        {post.remote
          ? <RemotePostActions key={ownId} post={post} saved={saved} onToggleSaved={toggleSaved} onSend={onSend} />
          : <PostActionBar postId={post.id} saved={saved} onToggleSaved={toggleSaved} initialLikes={post.engagement?.likes} commentCount={post.engagement?.comments} onSend={onSend} />}
      </div>
    </Card>
  )
}
