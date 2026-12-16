import { api } from '@/shared/api'

const PATH = '/api/v1/ai/assistant/tutor-recommendations'

export async function requestAssistantRecommendations(request, requestFn = api.post, { expectedSessionEpoch } = {}) {
  if (!request || (request.mode !== 'QUESTION' && request.mode !== 'CRITERIA')) throw new Error('Assistant request mode is required.')
  const config = Number.isSafeInteger(expectedSessionEpoch) ? { __expectedSessionEpoch: expectedSessionEpoch } : undefined
  const { data } = config ? await requestFn(PATH, request, config) : await requestFn(PATH, request)
  return data
}
