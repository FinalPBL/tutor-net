import { useMutation, useQuery } from '@tanstack/react-query'
import { getSessionUserId, useSessionUserId } from '@/entities/profile'
import * as chatApi from '@/entities/chat/api/chatApi'
import { newMessageId, normalizeConversation, validateChatText } from '@/entities/chat/model/chatContract'

// Chat REST state. Messages themselves are read from Firestore (realtime); here are only the
// conversation list and the messages the viewer is sending (shown until Firestore has them).
export const CHAT_ROOT = 'chat'
export const chatKeys = Object.freeze({
  all: [CHAT_ROOT],
  conversations: userId => [CHAT_ROOT, userId, 'conversations'],
  pending: (userId, conversationId) => [CHAT_ROOT, userId, 'pending', conversationId],
  unread: userId => [CHAT_ROOT, userId, 'unread'],
})

// Not reachable / not configured (Firebase off answers 503) / not routed: say so, invent nothing.
export const isChatUnavailable = error => !error?.response || [404, 502, 503, 504].includes(error.response.status)
// 403 on open: Marketplace says the two users are not matched.
export const isChatNotAllowed = error => error?.response?.status === 403
const noClientRetry = (count, error) => count < 2 && !isChatUnavailable(error) && !(error?.response?.status >= 400 && error?.response?.status < 500)

export function useConversations({ enabled = true } = {}) {
  const userId = useSessionUserId()
  return useQuery({
    queryKey: chatKeys.conversations(userId),
    enabled: Boolean(userId) && enabled,
    queryFn: async ({ signal }) => {
      const data = await chatApi.listConversations({ signal })
      if (!Array.isArray(data)) throw new Error('Unexpected response for /api/v1/conversations')
      return data.map(normalizeConversation).filter(Boolean)
    },
    retry: noClientRetry,
  })
}

// Opens (or returns) the conversation with a matched peer and adds it to the list.
export function useOpenConversation() {
  return useMutation({
    mutationKey: [CHAT_ROOT, 'open'],
    retry: false,
    mutationFn: peerUserId => chatApi.openConversation(peerUserId).then(normalizeConversation),
    onSuccess: (conversation, _peer, _context, { client }) => {
      const userId = getSessionUserId()
      if (!userId || !conversation) return
      client.setQueryData(chatKeys.conversations(userId), (list = []) => (list.some(item => item.id === conversation.id) ? list : [conversation, ...list]))
    },
  })
}

export function usePendingMessages(conversationId) {
  const userId = useSessionUserId()
  return useQuery({ queryKey: chatKeys.pending(userId, conversationId), queryFn: () => [], initialData: [], staleTime: Infinity, enabled: false }).data ?? []
}

// Send through REST only. The message shows at once as pending; a failure keeps it with `failed`
// so it can be retried with the SAME messageId (the API answers 200 and never duplicates it).
// It leaves the pending list when Firestore returns that id (see dropDelivered).
export function useSendMessage(conversationId) {
  return useMutation({
    mutationKey: [CHAT_ROOT, 'send', conversationId],
    retry: false,
    mutationFn: ({ messageId, text }) => {
      const problem = validateChatText(text)
      if (problem) return Promise.reject(Object.assign(new Error(problem), { validation: true }))
      return chatApi.sendMessage(conversationId, { messageId, text })
    },
    onMutate: ({ messageId, text }, { client }) => {
      const userId = getSessionUserId()
      if (!userId || validateChatText(text)) return {}
      client.setQueryData(chatKeys.pending(userId, conversationId), (list = []) => [
        ...list.filter(item => item.id !== messageId),
        { id: messageId, senderId: userId, text, sentAt: Date.now(), pending: true, failed: false },
      ])
      return { userId }
    },
    onError: (_e, { messageId }, context, { client }) => {
      if (context?.userId) client.setQueryData(chatKeys.pending(context.userId, conversationId), (list = []) => list.map(item => (item.id === messageId ? { ...item, failed: true } : item)))
    },
  })
}
// A send gets a fresh id; a retry reuses the failed message's id.
export const prepareMessage = (text, retryOf = null) => ({ messageId: retryOf ?? newMessageId(), text })

// Pending messages that Firestore now returns are delivered.
export function dropDelivered(client, userId, conversationId, deliveredIds) {
  client.setQueryData(chatKeys.pending(userId, conversationId), (list = []) => (list.some(item => deliveredIds.has(item.id)) ? list.filter(item => !deliveredIds.has(item.id)) : list))
}

// The chat token for Firebase sign-in (custom token, uid = Identity user id, valid one hour).
export const fetchChatToken = () => chatApi.getChatToken().then(data => {
  if (!data?.token) throw new Error('Unexpected response for /api/v1/chat-token')
  return data.token
})
