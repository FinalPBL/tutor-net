import { useNavigate } from 'react-router-dom'
import { OpportunityCardBody } from '@/entities/opportunity'
import { OpportunityPrimaryAction } from '@/features/send-offer'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { ROUTES } from '@/shared/config'
import { Card, PostHeader } from '@/shared/ui'
import { useSavedOpportunity } from '@/entities/opportunity'
import { useNetwork, toggleFollow } from '@/entities/user'
import { OpportunityActions } from '@/features/opportunity-actions'
import { HOME_STYLES } from '@/shared/ui'

export function OpportunityCard({ variant = 'feed', post, offer, applications, onOpen, onApply, onWithdraw, onDismiss, canApply = true, extraActions }) {
  const navigate = useNavigate()
  const [saved, toggleSaved] = useSavedOpportunity(post.request.id)
  const network = useNetwork()
  const followed = network.followedIds.includes(post.author.id)
  const toggleAuthorFollow = () => toggleFollow(post.author.id)
  const openDetail = onOpen ?? (() => navigate(ROUTES.opportunityDetail(post.request.id)))
  return (
    <Card as="article" padding={POST_HEADER_TOKENS.cardPadding} className={HOME_STYLES.postCard}>
      <PostHeader variant={variant} author={post.author} publishedAt={variant === "feed" ? post.createdAt : undefined} followed={followed} onToggleFollow={toggleAuthorFollow} onDismiss={onDismiss} saved={saved} onToggleSaved={toggleSaved} showSave={variant !== 'list'} />
      <div className={POST_HEADER_TOKENS.bodySpacing}>
        <OpportunityCardBody opportunity={post.request} offer={offer} applications={applications}
          onOpen={openDetail} canApply={canApply}
          renderAction={action => <OpportunityPrimaryAction action={action} onApply={onApply ?? openDetail}
            onWithdraw={onWithdraw} onMessage={() => navigate(ROUTES.messaging)} />} />
        <div className={variant === 'list' ? POST_HEADER_TOKENS.compactActionHeight : ''}>
          <OpportunityActions opportunityId={post.request.id} title={post.request.title} saved={saved} onToggleSaved={toggleSaved} />
          {extraActions}
        </div>
      </div>
    </Card>
  )
}
