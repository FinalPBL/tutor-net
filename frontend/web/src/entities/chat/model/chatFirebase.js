import { firebaseConfig } from '@/shared/config/firebaseConfig'
import * as chatApi from '@/entities/chat/api/chatApi'
import { normalizeMessage, toMillis } from '@/entities/chat/model/chatContract'

// One Firebase session for the signed-in TutorNET user, used for READING only: sign-in with the
// custom token from POST /api/v1/chat-token (uid = Identity user id), then Firestore listeners.
// The one client write is the viewer's own read state, conversations/{id}/reads/{me}
// { lastReadAt: server time } (rules FR-MS-06); messages are sent over REST. The SDK is loaded on first use only.
// Auth uses in-memory persistence: nothing is kept in the browser after logout or a reload, and a
// different TutorNET account can never inherit the previous Firebase user.
const APP_NAME = 'tutornet-chat'
let session = null // { userId, closed, promise, listeners: Set<() => void>, app?, auth? }

export const chatNotConfigured = () => Object.assign(new Error('Chat is not configured'), { notConfigured: true })

async function open(current) {
  const [{ initializeApp, deleteApp }, auth, firestore] = await Promise.all([import('firebase/app'), import('firebase/auth'), import('firebase/firestore')])
  const app = initializeApp(firebaseConfig.options, `${APP_NAME}-${current.userId}-${Date.now()}`)
  current.app = app
  current.deleteApp = () => deleteApp(app)
  const firebaseAuth = auth.initializeAuth(app, { persistence: auth.inMemoryPersistence })
  current.auth = firebaseAuth
  current.signOut = () => auth.signOut(firebaseAuth)
  const db = firestore.getFirestore(app)
  if (firebaseConfig.emulators.auth) auth.connectAuthEmulator(firebaseAuth, firebaseConfig.emulators.auth, { disableWarnings: true })
  if (firebaseConfig.emulators.firestore) {
    const [host, port] = firebaseConfig.emulators.firestore.split(':')
    firestore.connectFirestoreEmulator(db, host, Number(port))
  }
  const { token } = (await chatApi.getChatToken()) ?? {}
  if (!token) throw new Error('Unexpected response for /api/v1/chat-token')
  if (current.closed) throw new Error('Chat session closed')
  const credential = await auth.signInWithCustomToken(firebaseAuth, token)
  // The token must be for this TutorNET user; anything else is refused, never used.
  if (credential.user.uid !== current.userId) throw new Error('Chat token is for another user')
  if (current.closed) throw new Error('Chat session closed')
  return { db, firestore }
}

// Signs in (once per user) and resolves with the Firestore handle. A different user closes the
// previous session first.
export function connectChat(userId) {
  if (!firebaseConfig) return Promise.reject(chatNotConfigured())
  if (!userId) return Promise.reject(new Error('Not signed in'))
  if (session?.userId === userId && !session.closed) return session.promise
  disconnectChat()
  const current = { userId, closed: false, listeners: new Set() }
  current.promise = open(current).catch(error => {
    if (session === current) disconnectChat()
    throw error
  })
  session = current
  return current.promise
}

// Logout / account switch: stop every listener, sign out of Firebase, drop the app instance.
export function disconnectChat() {
  const current = session
  session = null
  if (!current) return
  current.closed = true
  current.listeners.forEach(stop => { try { stop() } catch { /* already stopped */ } })
  current.listeners.clear()
  Promise.resolve(current.signOut?.()).catch(() => {}).finally(() => current.deleteApp?.().catch(() => {}))
}

// A listener tied to the current session; returns its stop function (safe to call twice).
function listen(userId, attach, onError) {
  let stop = null
  let stopped = false
  const ready = connectChat(userId)
  const owner = session
  ready.then(({ db, firestore }) => {
    if (stopped || session !== owner || owner?.closed) return
    stop = attach(db, firestore)
    owner.listeners.add(stop)
  }, error => { if (!stopped) onError?.(error) })
  return () => {
    stopped = true
    if (stop) { stop(); owner?.listeners.delete(stop) }
  }
}

// conversations/{id}/messages, oldest → newest, the latest `limit`. sentAt is a server timestamp.
export function subscribeMessages(userId, conversationId, onMessages, onError, { limit = 100 } = {}) {
  return listen(userId, (db, fs) => fs.onSnapshot(
    fs.query(fs.collection(db, 'conversations', conversationId, 'messages'), fs.orderBy('sentAt'), fs.limitToLast(limit)),
    snapshot => onMessages(snapshot.docs.map(doc => normalizeMessage(doc.id, doc.data({ serverTimestamps: 'estimate' }))).filter(Boolean)),
    onError,
  ), onError)
}

// The viewer's conversations (rules: readable when the viewer is a member), to notice new ones.
export function subscribeConversations(userId, onConversations, onError) {
  return listen(userId, (db, fs) => fs.onSnapshot(
    fs.query(fs.collection(db, 'conversations'), fs.where('members', 'array-contains', userId)),
    snapshot => onConversations(snapshot.docs.map(doc => {
      const data = doc.data()
      return { id: doc.id, peerUserId: (data.members ?? []).find(member => member !== userId) ?? null, createdAt: toMillis(data.createdAt) }
    })),
    onError,
  ), onError)
}

// FR-MS-06 unread count of one conversation for the viewer: messages from the other member with
// sentAt > reads/{me}.lastReadAt (all of theirs when there is no read state yet), at most `cap`.
// Own messages never count; each message id counts once. onCount(count, fromServer): fromServer is
// false while the snapshot comes from the local cache (offline), so nothing is marked read on it.
export function subscribeUnread(userId, conversationId, onCount, onError, { cap = 100 } = {}) {
  return listen(userId, (db, fs) => {
    const messages = fs.collection(db, 'conversations', conversationId, 'messages')
    let stopMessages = () => {}
    const stopRead = fs.onSnapshot(fs.doc(db, 'conversations', conversationId, 'reads', userId), read => {
      const lastReadAt = read.exists() ? read.data({ serverTimestamps: 'estimate' }).lastReadAt : null
      stopMessages()
      const query = lastReadAt
        ? fs.query(messages, fs.where('sentAt', '>', lastReadAt), fs.orderBy('sentAt'), fs.limit(cap))
        : fs.query(messages, fs.orderBy('sentAt', 'desc'), fs.limit(cap))
      stopMessages = fs.onSnapshot(query, { includeMetadataChanges: true }, snapshot => onCount(new Set(snapshot.docs.filter(doc => doc.data().senderId !== userId).map(doc => doc.id)).size, !snapshot.metadata.fromCache && !read.metadata.fromCache), onError)
    }, onError)
    return () => { stopRead(); stopMessages() }
  }, onError)
}

// The viewer has seen the conversation up to now (server time; rules allow only their own read state).
export async function markConversationRead(userId, conversationId) {
  const { db, firestore: fs } = await connectChat(userId)
  await fs.setDoc(fs.doc(db, 'conversations', conversationId, 'reads', userId), { lastReadAt: fs.serverTimestamp() })
}

export const chatSessionUser = () => session?.userId ?? null
