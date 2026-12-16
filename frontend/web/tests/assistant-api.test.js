import { afterEach, describe, expect, test, vi } from 'vitest'

vi.mock('@/shared/api', () => ({
  api: { post: vi.fn() },
}))

import { api } from '@/shared/api'
import { requestAssistantRecommendations } from '@/entities/assistant/api/assistantApi'

afterEach(() => vi.clearAllMocks())

describe('Assistant API contract client', () => {
  test('posts a strict QUESTION body without actor or bearer fields', async () => {
    const result = { outcome: 'NO_MATCHES', mode: 'QUESTION', items: [], unavailableReasons: [], clarificationCodes: [] }
    api.post.mockResolvedValue({ data: result })

    await expect(requestAssistantRecommendations({
      mode: 'QUESTION',
      selectedOpportunityId: '11111111-1111-4111-8111-111111111111',
      question: 'Find a patient maths tutor',
      limit: 5,
    })).resolves.toEqual(result)

    expect(api.post).toHaveBeenCalledWith('/api/v1/ai/assistant/tutor-recommendations', {
      mode: 'QUESTION',
      selectedOpportunityId: '11111111-1111-4111-8111-111111111111',
      question: 'Find a patient maths tutor',
      limit: 5,
    })
  })

  test('passes the initiating session epoch to the shared client boundary', async () => {
    api.post.mockResolvedValue({ data: { outcome: 'NO_MATCHES' } })

    await requestAssistantRecommendations({ mode: 'CRITERIA', criteria: { subjectId: 's', gradeId: 'g', deliveryMode: 'ONLINE' } }, api.post, { expectedSessionEpoch: 7 })

    expect(api.post).toHaveBeenCalledWith('/api/v1/ai/assistant/tutor-recommendations', {
      mode: 'CRITERIA', criteria: { subjectId: 's', gradeId: 'g', deliveryMode: 'ONLINE' },
    }, { __expectedSessionEpoch: 7 })
  })
})
