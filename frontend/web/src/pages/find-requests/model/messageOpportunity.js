import { ROUTES } from '@/shared/config'

export async function startOpportunityConversation({ opportunityId, getOpportunity, openConversation, navigate }) {
  const opportunity = await getOpportunity(opportunityId)
  const conversation = await openConversation(opportunity.learnerUserId)
  if (!conversation?.id) throw Object.assign(new Error('Messaging returned an invalid conversation.'), { code: 'DEPENDENCY_UNAVAILABLE' })
  navigate(ROUTES.messaging, { state: { conversationId: conversation.id } })
  return conversation
}
