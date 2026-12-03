// Chat (Messaging Service REST + Firestore realtime; the only client write is the viewer's read state).
export * as chatApi from './api/chatApi'
export { chatPath, CHAT_TEXT_MAX, normalizeConversation, normalizeMessage, validateChatText, newMessageId, mergePending, toMillis, unreadLabel } from './model/chatContract'
export { CHAT_ROOT, chatKeys, isChatUnavailable, isChatNotAllowed, useConversations, useOpenConversation, usePendingMessages, useSendMessage, prepareMessage, dropDelivered, fetchChatToken } from './model/chatQueries'
export { bindChatSession, useChatConnection, useConversationMessages, useConversationsLive, startUnreadMessages, unreadSessionUser, useUnreadMessages, useMarkConversationRead } from './model/chatRealtime'
export { disconnectChat } from './model/chatFirebase'
