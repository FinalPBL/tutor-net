// FIX-30: unsent text per account and conversation, kept in memory for the browser tab so a draft
// survives page changes and moves with the conversation between a chat window and the Messaging page.
// Keyed by the account, so another account in the same tab never sees it.
const drafts = new Map()
const keyOf = (userId, conversationId) => `${userId}:${conversationId}`

export const getChatDraft = (userId, conversationId) => (userId && conversationId ? drafts.get(keyOf(userId, conversationId)) ?? '' : '')
export function setChatDraft(userId, conversationId, text) {
  if (!userId || !conversationId) return
  if (text) drafts.set(keyOf(userId, conversationId), text)
  else drafts.delete(keyOf(userId, conversationId))
}
// Only the signed-in account's drafts are kept (logout or another account drops the others).
export function keepChatDraftsOf(userId) {
  for (const key of drafts.keys()) if (!userId || !key.startsWith(`${userId}:`)) drafts.delete(key)
}
