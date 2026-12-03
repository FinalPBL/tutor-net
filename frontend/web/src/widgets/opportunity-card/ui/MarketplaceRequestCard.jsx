import { ProfileLink } from '@/entities/profile'
import { RequestHeading, RequestMetadata, RequestFooter } from '@/entities/opportunity'
import { Card, PillButton } from '@/shared/ui'

export function MarketplaceRequestCard({ request, view, offer, onOpen }) {
  return <Card as="article" padding="compact" className="min-w-0">
    <div data-opportunity-id={request.id} className="min-w-0">
      <RequestHeading view={view} title={request.title} status={request.status} onOpen={onOpen} offerStatus={offer?.status ?? null} />
      <RequestMetadata view={view} />
      <RequestFooter view={view}>
        <ProfileLink userId={request.learnerUserId} kind="learner" variant="text">View Learner Profile</ProfileLink>
        <PillButton variant={offer ? 'outline' : 'solid'} onClick={onOpen}>{offer ? 'View request' : 'View & send offer'}</PillButton>
      </RequestFooter>
    </div>
  </Card>
}
