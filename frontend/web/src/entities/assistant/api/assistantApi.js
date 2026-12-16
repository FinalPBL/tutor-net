import { api } from '@/shared/api'

const PATH = '/api/v1/ai/assistant/tutor-recommendations'

export async function requestAssistantRecommendations(request, requestFn = api.post) {
  if (!request || (request.mode !== 'QUESTION' && request.mode !== 'CRITERIA')) throw new Error('Assistant request mode is required.')
  const { data } = await requestFn(PATH, request)
  return data
}
