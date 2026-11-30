import { useParams } from 'react-router-dom'
import { OpportunityDetailPage } from '@/pages/opportunity-detail/ui/OpportunityDetailPage'
import { MarketplaceOpportunityDetailPage } from '@/pages/opportunity-detail/ui/MarketplaceOpportunityDetailPage'
import { isMarketplaceId } from '@/pages/opportunity-detail/model/marketplaceId'

// Marketplace opportunities (UUID ids) use the real API; mock feed items keep the legacy page.
export function OpportunityDetailEntry() {
  const { opportunityId } = useParams()
  return isMarketplaceId(opportunityId) ? <MarketplaceOpportunityDetailPage /> : <OpportunityDetailPage />
}
