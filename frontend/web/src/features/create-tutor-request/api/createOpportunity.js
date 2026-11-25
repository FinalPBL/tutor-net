import { mockDelay } from '@/shared/utils/mockDelay'
import { MOCK_REQUEST_DELAY_MS } from '@/features/create-tutor-request/model/constants'

export async function createOpportunity(opportunity) {
  await mockDelay(MOCK_REQUEST_DELAY_MS)
  return opportunity
}
