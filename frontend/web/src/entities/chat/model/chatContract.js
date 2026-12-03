// Chat data shapes (feat/messaging-service). REST answers and Firestore documents become the same
// plain objects; nothing is invented when a field is missing.
import { ROUTES } from '@/shared/config/routes'

export const CHAT_TEXT_MAX = 4000 // ChatMessage.TEXT_MAX

// Messaging page with one conversation open.
export const chatPath = conversationId => `${ROUTES.messaging}?c=${encodeURIComponent(conversationId)}`

// Firestore Timestamp | ISO string | Date → epoch ms (null when absent).
export function toMillis(value) {
  if (!value) return null
  if (typeof value.toMillis === 'function') return value.toMillis()
  if (value instanceof Date) return value.getTime()
  const parsed = Date.parse(value)
  return Number.isNaN(parsed) ? null : parsed
}

// REST ConversationResponse { id, peerUserId, createdAt }.
export function normalizeConversation(dto) {
  if (!dto?.id) return null
  return { id: String(dto.id), peerUserId: dto.peerUserId ? String(dto.peerUserId) : null, createdAt: toMillis(dto.createdAt) }
}

// Firestore conversations/{id}/messages/{messageId}: { senderId, text, sentAt }. The document id is
// the client's messageId, so a sent message and its realtime copy share one id.
export function normalizeMessage(id, data) {
  if (!id || !data) return null
  return { id: String(id), senderId: data.senderId ? String(data.senderId) : null, text: typeof data.text === 'string' ? data.text : '', sentAt: toMillis(data.sentAt), pending: false }
}

// The text the API accepts: not blank, at most CHAT_TEXT_MAX characters (sent as typed).
export function validateChatText(text) {
  if (typeof text !== 'string' || !text.trim()) return 'Write a message first.'
  if (text.length > CHAT_TEXT_MAX) return `Messages can be at most ${CHAT_TEXT_MAX} characters.`
  return null
}

// A new client message id (UUID). Kept for retries so a resend never duplicates the message.
// Badge text: the count, 99+ above 99.
export const unreadLabel = count => (count > 99 ? '99+' : String(count))

export const newMessageId = () => crypto.randomUUID()

// Realtime messages (oldest → newest) plus the viewer's messages still being sent: a pending one
// disappears as soon as Firestore returns the same id.
export function mergePending(messages, pending) {
  const seen = new Set(messages.map(message => message.id))
  return [...messages, ...pending.filter(message => !seen.has(message.id))]
}
