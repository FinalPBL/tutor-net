import { useSyncExternalStore } from 'react'

export const isMessagingDemoEnabled = () => false

const isTestEnvironment = () => import.meta.env?.MODE === 'test'
const testConversations = () => [
  { id: 'conversation-mai', participantId: 'mai-tran', folder: 'focused', unread: 2, opportunityId: 'opportunity-feed-1', relationship: { status: 'MATCHED' }, messages: [
    { id: 'mai-1', senderId: 'mai-tran', text: 'Hello! Could we discuss a trial lesson for the Grade 8 math request?', sentAt: '2026-10-29T09:00:00+07:00' },
    { id: 'mai-2', senderId: 'u-1', text: 'Of course. We can use the trial to understand the topics that need more practice.', sentAt: '2026-10-29T09:05:00+07:00' },
    { id: 'mai-3', senderId: 'mai-tran', text: 'Thank you. I have suggested a time below for us to review.', sentAt: '2026-10-30T08:30:00+07:00' },
  ] },
  { id: 'conversation-lan', participantId: 'lan-pham', folder: 'focused', unread: 1, opportunityId: 'opportunity-feed-3', messages: [
    { id: 'lan-1', senderId: 'lan-pham', text: 'Hello! Is there anything else you would like to know about the English tutoring request?', sentAt: '2026-10-29T15:00:00+07:00' },
  ] },
  { id: 'conversation-vinh', participantId: 'vinh-tan', folder: 'other', unread: 1, messages: [
    { id: 'vinh-1', senderId: 'vinh-tan', text: 'Hi! Happy to exchange ideas about teaching mathematics.', sentAt: '2026-10-28T10:00:00+07:00' },
  ] },
]
let state = isTestEnvironment() ? testConversations() : []
let sequence = 0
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
  if (!isTestEnvironment()) return false
  const [id, text, senderId, sentAt = new Date().toISOString()] = arguments
  const value = text.trim()
  if (!value || !senderId || !state.some(item => item.id === id)) return false
  const message = { id: `local-message-${++sequence}`, senderId, text: value, sentAt }
  const conversation = state.find(item => item.id === id)
  update([{ ...conversation, messages: [...conversation.messages, message] }, ...state.filter(item => item.id !== id)])
  return message
}

export function startConversation() {
  if (!isTestEnvironment()) return null
  const [participantId, validPeople] = arguments
  if (!validPeople.some(person => person.id === participantId)) return null
  const existing = state.find(item => item.participantId === participantId)
  if (existing) return existing.id
  const id = `conversation-${participantId}`
  update([{ id, participantId, folder: 'focused', unread: 0, messages: [] }, ...state])
  return id
}

export function selectConversations(conversations, people, folder, query = '') {
  const term = query.trim().toLowerCase()
  const hasServerFolder = conversations.some(item => item.folder === 'focused' || item.folder === 'other')
  return conversations.filter(item => (!hasServerFolder || item.folder === folder)
    && (!term || item.participantId?.toLowerCase().includes(term)
      || people.find(person => person.id === item.participantId)?.name.toLowerCase().includes(term)))
}

export function resetConversations() { sequence = 0; update(isTestEnvironment() ? testConversations() : []) }

export const getUnreadMessageCount = conversations => conversations.reduce((sum, item) => sum + item.unread, 0)
export const getUnreadConversationCount = conversations => conversations.filter(item => item.unread > 0).length

export function openOpportunityConversation() {
  if (!isTestEnvironment()) return null
  const [post, validPeople] = arguments
  const participantId = post?.author?.id
  const opportunityId = post?.request?.id
  if (!opportunityId || !validPeople.some(person => person.id === participantId)) return null
  const existing = state.find(item => item.participantId === participantId && item.opportunityId === opportunityId)
  if (existing) return existing.id
  const unlinked = state.find(item => item.participantId === participantId && !item.opportunityId)
  const context = { opportunityId, ...(post.request.status === 'MATCHED' ? { relationship: { status: 'MATCHED' } } : {}) }
  if (unlinked) {
    update(state.map(item => item === unlinked ? { ...item, ...context } : item))
    return unlinked.id
  }
  const id = `conversation-${participantId}-${opportunityId}`
  update([{ id, participantId, folder: 'focused', unread: 0, messages: [], ...context }, ...state])
  return id
}

