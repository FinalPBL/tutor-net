import { api } from '@/shared/api'

const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const messagesByCode = {
  MALFORMED_JSON: 'The messaging request was invalid.',
  INVALID_REQUEST_VALUE: 'The messaging request was invalid.',
  UNAUTHORIZED: 'Sign in again to use messaging.',
  FORBIDDEN: 'You are not a member of this conversation.',
  RESOURCE_NOT_FOUND: 'This conversation is unavailable.',
  CONFLICT: 'This message conflicts with an earlier send. Refresh the conversation before retrying.',
  VALIDATION_ERROR: 'Messages must contain non-whitespace text and be 4000 characters or fewer.',
  VALIDATION_FAILED: 'Messages must contain non-whitespace text and be 4000 characters or fewer.',
  DEPENDENCY_UNAVAILABLE: 'Messaging is temporarily unavailable. Try again later.',
  FIREBASE_CONFIG_UNAVAILABLE: 'Messaging is unavailable because this environment is missing its TutorNET Firebase configuration.',
  FIREBASE_CONFIG_MISMATCH: 'Messaging is unavailable because this Firebase project does not match TutorNET.',
}

export function messagingErrorMessage(error) {
  const code = error?.response?.data?.code ?? error?.code
  if (messagesByCode[code]) return messagesByCode[code]
  switch (error?.response?.status) {
    case 400: return messagesByCode.MALFORMED_JSON
    case 401: return messagesByCode.UNAUTHORIZED
    case 403: return messagesByCode.FORBIDDEN
    case 404: return messagesByCode.RESOURCE_NOT_FOUND
    case 409: return messagesByCode.CONFLICT
    case 422: return messagesByCode.VALIDATION_FAILED
    case 503: return messagesByCode.DEPENDENCY_UNAVAILABLE
    default: return 'Messaging is temporarily unavailable. Try again later.'
  }
}

export const CONVERSATION_PAGE_SIZE = 20
export const CONVERSATION_MAX_PAGE = 1000
export async function listConversations({ signal, pageSize = CONVERSATION_PAGE_SIZE, maxPage = CONVERSATION_MAX_PAGE } = {}) {
  const conversations = []
  const seen = new Set()
  for (let page = 0; page <= maxPage; page += 1) {
    const { data } = await api.get('/api/v1/conversations', { params: { page, size: pageSize }, signal })
    if (!Array.isArray(data)) throw new Error('Messaging returned an invalid conversation list.')
    let added = 0
    for (const conversation of data) {
      if (conversation?.id == null) throw new Error('Messaging returned an invalid conversation.')
      if (seen.has(conversation.id)) continue
      seen.add(conversation.id)
      conversations.push(conversation)
      added += 1
    }
    if (data.length < pageSize || (page > 0 && added === 0)) return conversations
  }
  throw new Error(`Conversation list exceeds the supported page limit (${maxPage}).`)
}

export async function getChatToken() {
  const { data } = await api.post('/api/v1/chat-token')
  if (typeof data?.token !== 'string' || !data.token) throw new Error('Messaging returned an invalid chat token.')
  return data.token
}

export async function openConversation(peerUserId) {
  if (!UUID.test(peerUserId ?? '')) throw Object.assign(new Error('Invalid conversation member.'), { code: 'INVALID_REQUEST_VALUE' })
  const { data } = await api.post('/api/v1/conversations', { peerUserId })
  return data
}

export async function sendConversationMessage({ conversationId, messageId, text }) {
  if (!UUID.test(conversationId ?? '') || !UUID.test(messageId ?? '')) {
    throw Object.assign(new Error('Conversation and message IDs must be UUIDs.'), { code: 'INVALID_REQUEST_VALUE' })
  }
  if (typeof text !== 'string' || !text.trim() || text.length > 4000) {
    throw Object.assign(new Error(messagesByCode.VALIDATION_FAILED), { code: 'VALIDATION_FAILED' })
  }
  const { data } = await api.post(`/api/v1/conversations/${conversationId}/messages`, { messageId, text })
  if (data?.messageId !== messageId || data?.conversationId !== conversationId
    || typeof data?.senderUserId !== 'string' || typeof data?.sentAt !== 'string') {
    throw new Error('Messaging returned an invalid message response.')
  }
  return {
    messageId: data.messageId,
    conversationId: data.conversationId,
    senderUserId: data.senderUserId,
    sentAt: data.sentAt,
  }
}
