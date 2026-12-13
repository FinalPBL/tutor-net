let currentUser = null
const apps = new Map()
export const getApps = () => [...apps.values()]
export const getApp = name => apps.get(name)
export const initializeApp = (options, name) => { const app = { name, options }; apps.set(name, app); return app }
export const connectAuthEmulator = () => {}
export const getAuth = () => ({ get currentUser() { return currentUser } })
export const signInWithCustomToken = async (_auth, token) => {
  if (!token.startsWith('firebase-')) throw new Error('Unexpected Firebase fixture token')
  currentUser = { uid: token.slice('firebase-'.length) }
  return { user: currentUser }
}
export const signOut = async () => { currentUser = null }
export const collection = (...args) => args
export const connectFirestoreEmulator = () => {}
export const doc = (...args) => args
export const getFirestore = () => ({})
export const onSnapshot = () => () => {}
export const orderBy = (...args) => args
export const query = (...args) => args
export const serverTimestamp = () => new Date()
export const setDoc = async () => {}
