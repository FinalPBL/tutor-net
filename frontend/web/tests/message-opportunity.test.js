import { describe, expect, it, vi } from 'vitest'
import { getOpportunity } from '@/entities/opportunity/api/marketplaceApi'
import { startOpportunityConversation } from '@/pages/find-requests/model/messageOpportunity'

const opportunityId = '11111111-1111-4111-8111-111111111111'
const learnerUserId = '22222222-2222-4222-8222-222222222222'

describe('opportunity-to-message journey', () => {
  it('gets the authoritative learner UUID from the authenticated Marketplace detail route', async () => {
    const request = vi.fn(async path => ({ data: { id: opportunityId, learnerUserId } }))
    await expect(getOpportunity(opportunityId, request)).resolves.toMatchObject({ id: opportunityId, learnerUserId })
    expect(request).toHaveBeenCalledWith(`/api/v1/opportunities/${opportunityId}`)
  })

  it('opens one conversation with the published learner UUID and navigates to Messaging', async () => {
    const getDetail = vi.fn(async () => ({ id: opportunityId, learnerUserId }))
    const open = vi.fn(async peer => ({ id: '33333333-3333-4333-8333-333333333333', peerUserId: peer }))
    const navigate = vi.fn()
    await startOpportunityConversation({ opportunityId, getOpportunity: getDetail, openConversation: open, navigate })
    expect(open).toHaveBeenCalledTimes(1)
    expect(open).toHaveBeenCalledWith(learnerUserId)
    expect(navigate).toHaveBeenCalledWith('/messaging', { state: { conversationId: '33333333-3333-4333-8333-333333333333' } })
  })
})
