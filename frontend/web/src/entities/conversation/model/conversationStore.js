import { useSyncExternalStore } from 'react'

export const isMessagingDemoEnabled = () => false

let state = []
const listeners = new Set()
const subscribe = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getConversations = () => state
export const useConversations = () => useSyncExternalStore(subscribe, getConversations, getConversations)
function update(next) { state = next; listeners.forEach(listener => listener()) }

export function replaceConversations(conversations) { update(conversations) }

export function replaceConversationMessages(id, messages, uid) {
  const conversation = state.find(item => item.id === id)
  if (!conversation) return
  const unread = conversation.lastReadAt
    ? messages.filter(message => message.senderId !== uid && Date.parse(message.sentAt) > Date.parse(conversation.lastReadAt)).length
    : messages.filter(message => message.senderId !== uid).length
  update(state.map(item => item.id === id ? { ...item, messages, unread } : item))
}

export function updateConversationReadMarker(id, lastReadAt, uid) {
  const conversation = state.find(item => item.id === id)
  if (!conversation) return
  const unread = conversation.messages.filter(message => message.senderId !== uid
    && (!lastReadAt || Date.parse(message.sentAt) > Date.parse(lastReadAt))).length
  update(state.map(item => item.id === id ? { ...item, lastReadAt, unread } : item))
}

export function markConversationRead(id) {
  if (state.some(item => item.id === id && item.unread)) update(state.map(item => item.id === id ? { ...item, unread: 0 } : item))
}

export function sendMessage() {
  return false
}

export function startConversation() {
  return null
}

export function selectConversations(conversations, people, folder, query = '') {
  const term = query.trim().toLowerCase()
  const hasServerFolder = conversations.some(item => item.folder === 'focused' || item.folder === 'other')
  return conversations.filter(item => (!hasServerFolder || item.folder === folder)
    && (!term || item.participantId?.toLowerCase().includes(term)
      || people.find(person => person.id === item.participantId)?.name.toLowerCase().includes(term)))
}

export function resetConversations() { update([]) }

export const getUnreadMessageCount = conversations => conversations.reduce((sum, item) => sum + item.unread, 0)
export const getUnreadConversationCount = conversations => conversations.filter(item => item.unread > 0).length

export function openOpportunityConversation() {
  return null
}
