// Navigation continuity within this tab only; never persist message drafts to disk.
const initial = () => ({ activeId: null, folder: 'focused', search: '', drafts: {} })
let snapshot = initial()
export const getMessagingView = () => snapshot
export function rememberMessagingView(view) { snapshot = view }
export function resetMessagingView() { snapshot = initial() }
