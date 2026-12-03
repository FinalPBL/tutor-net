import { api } from '@/shared/api'

// Messaging Service REST (feat/messaging-service, ConversationController). Every write goes through
// these endpoints; the client only reads Firestore (rules: messages are server-written only).
const CONVERSATIONS = '/api/v1/conversations'

// POST /conversations {peerUserId}: opens (201) or returns (200) the pair's conversation.
// 403 when Marketplace says the two are not matched; 503 when Marketplace or Firebase is down.
export async function openConversation(peerUserId, { signal } = {}) {
  return (await api.post(CONVERSATIONS, { peerUserId }, { signal })).data
}
// GET /conversations: the caller's conversations, [{ id, peerUserId, createdAt }].
export async function listConversations({ signal } = {}) {
  return (await api.get(CONVERSATIONS, { signal })).data
}
// POST /chat-token: { token } for Firebase signInWithCustomToken (uid = Identity user id, 1 hour).
export async function getChatToken({ signal } = {}) {
  return (await api.post('/api/v1/chat-token', undefined, { signal })).data
}
// POST /conversations/{id}/messages {messageId, text}: 201 new, 200 when that messageId was already
// sent (safe to retry with the same id). Answers { id, conversationId, senderUserId, sentAt }.
export async function sendMessage(conversationId, { messageId, text }, { signal } = {}) {
  return (await api.post(`${CONVERSATIONS}/${encodeURIComponent(conversationId)}/messages`, { messageId, text }, { signal })).data
}
