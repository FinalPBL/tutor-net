import { useNavigate } from 'react-router-dom'
import { OpportunityCardBody } from '@/entities/opportunity'
import { OpportunityPrimaryAction } from '@/features/send-offer'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { ROUTES } from '@/shared/config'
import { Card, PostActionBar, PostHeader } from '@/shared/ui'

export function OpportunityCard({ variant = 'feed', post, offer, applications, onOpen, onApply, onWithdraw, onDismiss, onSend, engagement, canApply = true }) {
  const navigate = useNavigate()
  const openDetail = onOpen ?? (() => navigate(ROUTES.opportunityDetail(post.request.id)))
  return (
    <Card as="article" padding={POST_HEADER_TOKENS.cardPadding}>
      <PostHeader variant={variant} author={post.author} onDismiss={onDismiss} />
      <div className={POST_HEADER_TOKENS.bodySpacing}>
        <OpportunityCardBody opportunity={post.request} offer={offer} applications={applications}
          onOpen={openDetail} canApply={canApply}
          renderAction={action => <OpportunityPrimaryAction action={action} onApply={onApply ?? openDetail}
            onWithdraw={onWithdraw} onMessage={() => navigate(ROUTES.messaging)} />} />
        {variant === 'feed' && <PostActionBar initialLikes={engagement?.likes} commentCount={engagement?.comments} onSend={onSend} />}
      </div>
    </Card>
  )
}
