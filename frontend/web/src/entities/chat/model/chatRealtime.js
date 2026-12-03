import { useEffect, useRef, useState, useSyncExternalStore } from 'react'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { tokenStore } from '@/shared/api'
import { queryClient as appQueryClient } from '@/shared/api/queryClient'
import { isChatConfigured } from '@/shared/config/firebaseConfig'
import { getSessionUserId, useSessionUserId } from '@/entities/profile'
import { chatKeys, dropDelivered, isChatUnavailable } from '@/entities/chat/model/chatQueries'
import { connectChat, disconnectChat, markConversationRead, subscribeConversations, subscribeMessages, subscribeUnread } from '@/entities/chat/model/chatFirebase'

// Logout or another account (also from another tab): listeners stop, Firebase signs out, chat data
// is dropped, and the unread listeners restart for the new account (none after logout).
export function bindChatSession(queryClient) {
  let subject = getSessionUserId()
  startUnreadMessages(queryClient, subject)
  return tokenStore.subscribe(cause => {
    const next = getSessionUserId()
    if (cause === 'storage' && next === subject) return
    if (next === subject && next) return
    subject = next
    stopUnread()
    disconnectChat()
    queryClient.cancelQueries({ queryKey: chatKeys.all })
    queryClient.removeQueries({ queryKey: chatKeys.all })
    startUnreadMessages(queryClient, next)
  })
}

// Firebase sign-in state for the page: 'not-configured' | 'connecting' | 'ready' | 'unavailable' | 'error'.
export function useChatConnection() {
  const userId = useSessionUserId()
  const client = useQueryClient()
  const configured = isChatConfigured()
  const query = useQuery({
    queryKey: [...chatKeys.all, userId, 'connection'],
    enabled: configured && Boolean(userId),
    queryFn: () => connectChat(userId).then(() => { resumeUnread(client, userId); return true }),
    staleTime: Infinity,
    retry: (count, error) => count < 1 && !isChatUnavailable(error) && !(error?.response?.status >= 400 && error?.response?.status < 500),
  })
  const status = !configured ? 'not-configured' : query.isSuccess ? 'ready' : query.isError ? (isChatUnavailable(query.error) ? 'unavailable' : 'error') : 'connecting'
  return { status, retry: () => query.refetch() }
}

// Realtime messages of one conversation (read-only). Pending sends leave as Firestore returns them.
export function useConversationMessages(conversationId, { enabled = true, limit = 100 } = {}) {
  const userId = useSessionUserId()
  const client = useQueryClient()
  const [state, setState] = useState({ key: null, messages: [], error: null, loaded: false })
  const key = enabled && userId && conversationId ? `${userId}:${conversationId}:${limit}` : null
  useEffect(() => {
    if (!key) return undefined
    return subscribeMessages(userId, conversationId, messages => {
      setState({ key, messages, error: null, loaded: true })
      dropDelivered(client, userId, conversationId, new Set(messages.map(message => message.id)))
    }, error => setState(current => ({ ...current, key, error, loaded: true })), { limit })
  }, [key, userId, conversationId, limit, client])
  return state.key === key ? state : { key, messages: [], error: null, loaded: false }
}

// New conversations (opened by the other person) appear without a reload: the REST list is read
// again when Firestore shows an id it does not have.
export function useConversationsLive(knownIds, { enabled = true } = {}) {
  const userId = useSessionUserId()
  const client = useQueryClient()
  const known = knownIds.join(',')
  useEffect(() => {
    if (!enabled || !userId) return undefined
    const ids = new Set(known ? known.split(',') : [])
    return subscribeConversations(userId, rooms => {
      if (rooms.some(room => !ids.has(room.id))) client.invalidateQueries({ queryKey: chatKeys.conversations(userId) })
    }, () => {})
  }, [enabled, userId, known, client])
}

// FIX-26/FIX-28 unread messages (FR-MS-06 read state in Firestore, no polling). One set of listeners
// per signed-in session, owned here (not by a page): page changes never restart them; logout or
// another account stops them and starts the new user's. Counts live in this module and are mirrored
// whole into the query cache, which the header badge, the popover and the Messaging page read.
let unreadSession = null // { userId, stop, failed }
function stopUnread() {
  unreadSession?.stop()
  unreadSession = null
}
export function startUnreadMessages(queryClient, userId) {
  stopUnread()
  if (!userId || !isChatConfigured()) return
  const key = chatKeys.unread(userId)
  const counts = {}
  const synced = {} // conversationId -> the count is confirmed by the server (not from the offline cache)
  const rooms = new Map() // conversationId -> stop
  const publish = () => queryClient.setQueryData(key, { counts: { ...counts }, synced: { ...synced } })
  const watch = id => subscribeUnread(userId, id, (count, fromServer) => { counts[id] = count; synced[id] = fromServer; publish() }, () => { counts[id] = 0; synced[id] = false; publish() })
  const stopRooms = subscribeConversations(userId, list => {
    const ids = new Set(list.map(room => room.id))
    for (const [id, stop] of rooms) if (!ids.has(id)) { stop(); rooms.delete(id); delete counts[id]; delete synced[id] }
    for (const id of ids) if (!rooms.has(id)) rooms.set(id, watch(id))
    publish()
  }, () => { if (unreadSession?.userId === userId) unreadSession.failed = true })
  unreadSession = { userId, failed: false, stop: () => { stopRooms(); rooms.forEach(stop => stop()); rooms.clear() } }
}
// Chat sign-in failed earlier (e.g. chat-token unavailable) and has now succeeded: listen again.
function resumeUnread(queryClient, userId) {
  if (!unreadSession || (unreadSession.userId === userId && unreadSession.failed)) startUnreadMessages(queryClient, userId)
}
export const unreadSessionUser = () => unreadSession?.userId ?? null

export function useUnreadMessages() {
  const userId = useSessionUserId()
  // The header renders on every page, also without a provider: the app's QueryClient, explicitly.
  const { data } = useQuery({ queryKey: chatKeys.unread(userId), queryFn: () => ({}), enabled: false, staleTime: Infinity, gcTime: Infinity }, appQueryClient)
  const byConversation = data?.counts ?? {}
  return { byConversation, synced: data?.synced ?? {}, total: Object.values(byConversation).reduce((sum, count) => sum + count, 0) }
}

const subscribeViewing = notify => {
  document.addEventListener('visibilitychange', notify)
  window.addEventListener('focus', notify)
  window.addEventListener('blur', notify)
  return () => {
    document.removeEventListener('visibilitychange', notify)
    window.removeEventListener('focus', notify)
    window.removeEventListener('blur', notify)
  }
}
const isViewing = () => document.visibilityState === 'visible' && document.hasFocus()
const subscribeOnline = notify => {
  window.addEventListener('online', notify)
  window.addEventListener('offline', notify)
  return () => { window.removeEventListener('online', notify); window.removeEventListener('offline', notify) }
}
const isOnline = () => navigator.onLine !== false

// The open conversation is marked read only while the person is actually looking at it (tab visible
// and focused, messages loaded) and it has unread messages; a new message while looking is read too.
// Offline (or a count still from the local cache) nothing is written: a queued write would take the
// server time of the reconnect and mark messages that arrived meanwhile, unseen, as read.
export function useMarkConversationRead(conversationId, { enabled = true } = {}) {
  const userId = useSessionUserId()
  const viewing = useSyncExternalStore(subscribeViewing, isViewing, () => false)
  const online = useSyncExternalStore(subscribeOnline, isOnline, () => false)
  const { byConversation, synced } = useUnreadMessages()
  const unread = byConversation[conversationId] ?? 0
  const confirmed = Boolean(synced[conversationId])
  const busy = useRef(false)
  useEffect(() => {
    if (!enabled || !viewing || !online || !confirmed || !unread || !userId || !conversationId || busy.current) return
    busy.current = true
    markConversationRead(userId, conversationId).catch(() => {}).finally(() => { busy.current = false })
  }, [enabled, viewing, online, confirmed, unread, userId, conversationId])
}
