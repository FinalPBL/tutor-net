import { getApp, getApps, initializeApp } from 'firebase/app'
import { connectAuthEmulator, getAuth, signInWithCustomToken, signOut } from 'firebase/auth'
import {
  collection,
  connectFirestoreEmulator,
  doc,
  getFirestore,
  onSnapshot,
  orderBy,
  query,
  runTransaction,
  serverTimestamp,
  setDoc,
} from 'firebase/firestore'
import { tokenStore } from '@/shared/api'
import { getChatToken, listConversations } from '../api/messagingApi'

const APP_NAME = 'tutornet-messaging'
const FIREBASE_FIELDS = ['apiKey', 'authDomain', 'projectId', 'appId']
const UUID = /^[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}$/i
const LOOPBACK = '127.0.0.1'
const configuredEmulatorApps = new WeakSet()

function parseLoopbackHost(value, code) {
  const match = /^(127\.0\.0\.1):(\d{1,5})$/.exec(value?.trim() ?? '')
  if (!match) throw fail(code, `${code}: Firebase emulator hosts must use the approved loopback address.`)
  const port = Number(match[2])
  if (port < 1 || port > 65535) throw fail(code, `${code}: Firebase emulator port is invalid.`)
  return { host: LOOPBACK, port }
}

export function readFirebaseEmulatorConfig(env = import.meta.env) {
  if (env?.PROD === true || env?.VITE_FIREBASE_LOCAL_EMULATORS !== 'true') return null
  const auth = parseLoopbackHost(env?.VITE_FIREBASE_AUTH_EMULATOR_HOST, 'FIREBASE_EMULATOR_HOST_NOT_LOOPBACK')
  const firestore = parseLoopbackHost(env?.VITE_FIRESTORE_EMULATOR_HOST, 'FIREBASE_EMULATOR_HOST_NOT_LOOPBACK')
  return { authHost: auth.host, authPort: auth.port, firestoreHost: firestore.host, firestorePort: firestore.port }
}

export function readFirebaseConfig(env = import.meta.env) {
  const config = {
    apiKey: env?.VITE_FIREBASE_API_KEY?.trim(),
    authDomain: env?.VITE_FIREBASE_AUTH_DOMAIN?.trim(),
    projectId: env?.VITE_FIREBASE_PROJECT_ID?.trim(),
    appId: env?.VITE_FIREBASE_APP_ID?.trim(),
  }
  return FIREBASE_FIELDS.every(field => config[field]) ? config : null
}

export function bindMessagingSessionCleanup(dispose, session = tokenStore) {
  let active = true
  let unsubscribe = () => {}
  const cleanup = () => {
    if (!active) return
    active = false
    unsubscribe()
    dispose()
  }
  const epoch = session.epoch
  unsubscribe = session.subscribe(() => {
    if (session.epoch !== epoch) cleanup()
  })
  return cleanup
}

function fail(code, message) {
  return Object.assign(new Error(message), { code })
}

function toIso(value) {
  if (typeof value === 'string') return value
  if (value && typeof value.toDate === 'function') return value.toDate().toISOString()
  return null
}

export async function connectMessaging({ onConversations, onMessages, onReadMarker, onError }, env = import.meta.env) {
  const config = readFirebaseConfig(env)
  if (!config) throw fail('FIREBASE_CONFIG_UNAVAILABLE', 'TutorNET Firebase configuration is missing.')
  if (!tokenStore.access) throw fail('UNAUTHORIZED', 'A signed-in TutorNET session is required.')

  const sessionEpoch = tokenStore.epoch
  let app
  const existing = getApps().find(candidate => candidate.name === APP_NAME)
  if (existing) {
    if (FIREBASE_FIELDS.some(field => existing.options[field] !== config[field])) {
      throw fail('FIREBASE_CONFIG_MISMATCH', 'The configured Firebase project does not match this session.')
    }
    app = getApp(APP_NAME)
  } else {
    app = initializeApp(config, APP_NAME)
  }
  const auth = getAuth(app)
  const db = getFirestore(app)
  const emulator = readFirebaseEmulatorConfig(env)
  if (emulator && !configuredEmulatorApps.has(app)) {
    connectAuthEmulator(auth, `http://${emulator.authHost}:${emulator.authPort}`, { disableWarnings: true })
    connectFirestoreEmulator(db, emulator.firestoreHost, emulator.firestorePort)
    configuredEmulatorApps.add(app)
  }
  let disposed = false
  let signedIn = false
  let uid = null
  const conversationsController = new AbortController()
  const latestIncomingMessageIds = new Map()
  const markedReadGenerations = new Map()
  const unsubscribeListeners = []
  const dispose = () => {
    if (disposed) return
    disposed = true
    conversationsController.abort()
    unsubscribeListeners.splice(0).forEach(unsubscribe => unsubscribe())
    if (signedIn || auth.currentUser) void signOut(auth).catch(() => {})
  }
  const cleanupSession = bindMessagingSessionCleanup(dispose)
  const isCurrentSession = () => !disposed && tokenStore.epoch === sessionEpoch && Boolean(tokenStore.access)

  try {
    const [conversations, customToken] = await Promise.all([listConversations({ signal: conversationsController.signal }), getChatToken()])
    if (!isCurrentSession()) {
      cleanupSession()
      return { conversations: [], uid: null, markRead: async () => {}, dispose: cleanupSession }
    }
    await signInWithCustomToken(auth, customToken)
    signedIn = true
    if (!isCurrentSession()) {
      cleanupSession()
      return { conversations: [], uid: null, markRead: async () => {}, dispose: cleanupSession }
    }
    uid = auth.currentUser?.uid
    if (!uid) throw fail('UNAUTHORIZED', 'Firebase did not establish the TutorNET user session.')

    const validConversations = conversations.filter(conversation =>
      UUID.test(conversation?.id ?? '') && UUID.test(conversation?.peerUserId ?? ''))
    if (validConversations.length !== conversations.length) {
      throw new Error('Messaging returned an invalid conversation list.')
    }
    onConversations(validConversations.map(conversation => ({
      id: conversation.id,
      peerUserId: conversation.peerUserId,
      participantId: conversation.peerUserId,
      createdAt: conversation.createdAt,
      unread: 0,
      messages: [],
    })))

    for (const conversation of validConversations) {
      const messageQuery = query(
        collection(db, 'conversations', conversation.id, 'messages'),
        orderBy('sequence', 'asc'),
      )
      unsubscribeListeners.push(onSnapshot(messageQuery, snapshot => {
        if (!isCurrentSession()) return
        const messages = snapshot.docs.flatMap(messageDoc => {
          const data = messageDoc.data()
          const sentAt = toIso(data.sentAt)
          if (typeof data.senderId !== 'string' || typeof data.text !== 'string' || !sentAt
            || !Number.isSafeInteger(data.sequence) || data.sequence < 1) return []
          return [{ id: messageDoc.id, senderId: data.senderId, text: data.text, sentAt, sequence: data.sequence }]
        })
        const latestIncoming = [...messages].reverse().find(message => message.senderId !== uid)
        if (latestIncoming) latestIncomingMessageIds.set(conversation.id, latestIncoming.id)
        onMessages(conversation.id, messages, uid)
      }, onError))

      const readRef = doc(db, 'conversations', conversation.id, 'reads', uid)
      unsubscribeListeners.push(onSnapshot(readRef, snapshot => {
        if (!isCurrentSession()) return
        onReadMarker(conversation.id, snapshot.exists() ? toIso(snapshot.data()?.lastReadAt) : null, uid)
      }, onError))
    }

    const markRead = async conversationId => {
      const currentUid = auth.currentUser?.uid
      if (!isCurrentSession() || !uid || currentUid !== uid || !UUID.test(conversationId ?? '')) return
      const generation = latestIncomingMessageIds.get(conversationId) ?? null
      if (markedReadGenerations.has(conversationId)
        && markedReadGenerations.get(conversationId) === generation) return

      markedReadGenerations.set(conversationId, generation)
      try {
        await setDoc(doc(db, 'conversations', conversationId, 'reads', currentUid), {
          lastReadAt: serverTimestamp(),
        })
      } catch (error) {
        if (markedReadGenerations.get(conversationId) === generation) {
          markedReadGenerations.delete(conversationId)
        }
        throw error
      }
    }
    const sendMessage = async ({ conversationId, messageId, text }) => {
      if (!isCurrentSession() || !uid || auth.currentUser?.uid !== uid) {
        throw fail('UNAUTHORIZED', 'The TutorNET session is no longer active.')
      }
      if (!UUID.test(conversationId ?? '') || !UUID.test(messageId ?? '')) {
        throw fail('INVALID_REQUEST_VALUE', 'Conversation and message IDs must be UUIDs.')
      }
      if (typeof text !== 'string' || !text.trim() || text.length > 4000) {
        throw fail('VALIDATION_FAILED', 'Messages must contain non-whitespace text and be 4000 characters or fewer.')
      }

      const messageRef = doc(db, 'conversations', conversationId, 'messages', messageId)
      const conversationRef = doc(db, 'conversations', conversationId)
      const result = await runTransaction(db, async transaction => {
        if (!isCurrentSession()) throw fail('UNAUTHORIZED', 'The TutorNET session is no longer active.')
        const existingSnapshot = await transaction.get(messageRef)
        if (existingSnapshot.exists()) {
          const existing = existingSnapshot.data()
          if (existing?.senderId === uid && existing?.text === text) {
            return { created: false, conversationId, messageId, senderUserId: uid, sentAt: toIso(existing.sentAt) }
          }
          throw fail('CONFLICT', 'This message ID is already used for different content.')
        }
        const conversationSnapshot = await transaction.get(conversationRef)
        const conversation = conversationSnapshot.data()
        if (!conversationSnapshot.exists() || !Array.isArray(conversation?.members) || !conversation.members.includes(uid)) {
          throw fail('FORBIDDEN', 'The signed-in user is not a member of this conversation.')
        }
        const sequence = conversation.conversationSequence
        if (!Number.isSafeInteger(sequence) || sequence < 0) {
          throw fail('DEPENDENCY_UNAVAILABLE', 'Conversation sequencing is unavailable.')
        }
        if (!isCurrentSession()) throw fail('UNAUTHORIZED', 'The TutorNET session is no longer active.')
        const nextSequence = sequence + 1
        transaction.update(conversationRef, { conversationSequence: nextSequence, lastMessageId: messageId })
        transaction.set(messageRef, { senderId: uid, text, sentAt: serverTimestamp(), sequence: nextSequence })
        return { created: true, conversationId, messageId, senderUserId: uid, sentAt: null }
      })
      if (!isCurrentSession()) throw fail('UNAUTHORIZED', 'The TutorNET session is no longer active.')
      return result
    }
    return { conversations: validConversations, uid, markRead, sendMessage, dispose: cleanupSession }
  } catch (error) {
    cleanupSession()
    throw error
  }
}
