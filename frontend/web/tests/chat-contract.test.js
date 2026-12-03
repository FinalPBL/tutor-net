// Chat integration layer (feat/messaging-service): REST only for writes, Firestore read-only.
import { describe, expect, test, vi } from 'vitest'
import { api } from '@/shared/api'
import { chatApi, CHAT_TEXT_MAX, mergePending, normalizeConversation, normalizeMessage, validateChatText } from '@/entities/chat'
import { prepareMessage } from '@/entities/chat/model/chatQueries'
import { readFirebaseConfig } from '@/shared/config/firebaseConfig'
import { resolveRoute } from '../scripts/local-edge.mjs'

const U = '00000000-0000-4000-8000-000000000001'

describe('REST calls follow ConversationController', () => {
  test('open, list, chat token and send hit the contract paths with the contract bodies', async () => {
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: {} })
    const get = vi.spyOn(api, 'get').mockResolvedValue({ data: [] })
    await chatApi.openConversation(U)
    await chatApi.listConversations()
    await chatApi.getChatToken()
    await chatApi.sendMessage(U, { messageId: 'm1', text: 'Hi' })
    expect(post.mock.calls.map(call => [call[0], call[1]])).toEqual([
      ['/api/v1/conversations', { peerUserId: U }], ['/api/v1/chat-token', undefined], [`/api/v1/conversations/${U}/messages`, { messageId: 'm1', text: 'Hi' }],
    ])
    expect(get.mock.calls[0][0]).toBe('/api/v1/conversations')
    post.mockRestore(); get.mockRestore()
  })
})

describe('chat data', () => {
  test('a Firestore message keeps its document id (the client messageId) and server time', () => {
    const sentAt = { toMillis: () => 1_700_000_000_000 }
    expect(normalizeMessage('m1', { senderId: U, text: 'Hi', sentAt })).toEqual({ id: 'm1', senderId: U, text: 'Hi', sentAt: 1_700_000_000_000, pending: false })
    expect(normalizeConversation({ id: 'c1', peerUserId: U, createdAt: '2026-12-03T10:00:00Z' })).toMatchObject({ id: 'c1', peerUserId: U })
  })
  test('text: not blank, at most 4000 characters', () => {
    expect(validateChatText('  ')).toBeTruthy()
    expect(validateChatText('x'.repeat(CHAT_TEXT_MAX))).toBeNull()
    expect(validateChatText('x'.repeat(CHAT_TEXT_MAX + 1))).toBeTruthy()
  })
  test('a retry reuses the message id; a pending message leaves once Firestore has it', () => {
    expect(prepareMessage('again', 'm1').messageId).toBe('m1')
    expect(prepareMessage('new').messageId).toMatch(/^[0-9a-f-]{36}$/)
    expect(mergePending([{ id: 'm1' }], [{ id: 'm1', pending: true }, { id: 'm2', pending: true }]).map(m => m.id)).toEqual(['m1', 'm2'])
  })
})

test('Firebase config: API key + project id are enough; nothing else is required', () => {
  expect(readFirebaseConfig({ VITE_FIREBASE_API_KEY: 'k', VITE_FIREBASE_PROJECT_ID: 'tutornet-dev' })).toEqual({ options: { apiKey: 'k', projectId: 'tutornet-dev' }, emulators: { firestore: null, auth: null } })
  expect(readFirebaseConfig({ VITE_FIREBASE_API_KEY: 'k', VITE_FIREBASE_PROJECT_ID: 'p', VITE_FIREBASE_APP_ID: 'a' }).options).toEqual({ apiKey: 'k', projectId: 'p', appId: 'a' })
  expect(readFirebaseConfig({ VITE_FIREBASE_API_KEY: 'k', VITE_FIREBASE_PROJECT_ID: ' ' })).toBeNull()
  expect(readFirebaseConfig({})).toBeNull()
})

test.each([
  ['GET', '/api/v1/conversations'], ['POST', '/api/v1/conversations'], ['POST', '/api/v1/chat-token'], ['POST', `/api/v1/conversations/${U}/messages`],
])('edge: %s %s → messaging', (method, path) => {
  expect(resolveRoute(method, path)).toEqual({ status: 200, service: 'messaging' })
})
test('edge: no message reads or other verbs through REST', () => {
  expect(resolveRoute('GET', `/api/v1/conversations/${U}/messages`).status).not.toBe(200)
  expect(resolveRoute('DELETE', '/api/v1/conversations').status).not.toBe(200)
})
