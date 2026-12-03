// Firebase Web config for chat: custom-token sign-in (POST /api/v1/chat-token) and read-only
// Firestore listeners. Only what those two need is required: VITE_FIREBASE_API_KEY and
// VITE_FIREBASE_PROJECT_ID (the project the Messaging Service writes to, FIREBASE_PROJECT_ID on the
// Backend). Values come from the environment only (.env.*.local, never committed); without them chat
// is "not configured" and the SDK is never loaded.
// Optional: VITE_FIREBASE_AUTH_DOMAIN, VITE_FIREBASE_APP_ID (not used by custom-token sign-in or
// Firestore), and for local emulators VITE_FIRESTORE_EMULATOR_HOST (host:port, the same value as the
// Backend's FIRESTORE_EMULATOR_HOST) and VITE_FIREBASE_AUTH_EMULATOR_URL.
const value = raw => (typeof raw === 'string' && raw.trim() ? raw.trim() : null)

export function readFirebaseConfig(env = import.meta.env) {
  const apiKey = value(env.VITE_FIREBASE_API_KEY)
  const projectId = value(env.VITE_FIREBASE_PROJECT_ID)
  if (!apiKey || !projectId) return null
  const optional = { authDomain: value(env.VITE_FIREBASE_AUTH_DOMAIN), appId: value(env.VITE_FIREBASE_APP_ID) }
  return {
    options: { apiKey, projectId, ...Object.fromEntries(Object.entries(optional).filter(([, v]) => v)) },
    emulators: { firestore: value(env.VITE_FIRESTORE_EMULATOR_HOST), auth: value(env.VITE_FIREBASE_AUTH_EMULATOR_URL) },
  }
}
export const firebaseConfig = readFirebaseConfig()
export const isChatConfigured = () => firebaseConfig !== null
