import { useParams } from 'react-router-dom'
import { NotFoundPage } from '@/pages/router-errors'
import { MarketplaceOpportunityDetailPage } from '@/pages/opportunity-detail/ui/MarketplaceOpportunityDetailPage'
import { isMarketplaceId } from '@/pages/opportunity-detail/model/marketplaceId'

// Requests are Marketplace opportunities with UUID ids. Any other id belonged to the removed sample
// feed, so it is not a request: Not Found instead of a sample page.
export function OpportunityDetailEntry() {
  const { opportunityId } = useParams()
  return isMarketplaceId(opportunityId) ? <MarketplaceOpportunityDetailPage /> : <NotFoundPage />
}
