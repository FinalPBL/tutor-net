import { useSyncExternalStore } from 'react'
import { keepChatDraftsOf } from '@/features/chat-thread/model/chatDrafts'

// FIX-30 floating chat windows. The open windows live in this module (not in a page), so they and
// their drafts survive page changes; they belong to one account and are dropped for another.
// Windows only ever open on the person's own action; a new message never opens one.
export const CHAT_WINDOW_WIDTH = 352
export const CHAT_WINDOW_GAP = 12
export const CHAT_BUBBLE_COLUMN = 72 // the minimized avatars on the right edge
export const CHAT_DOCK_MIN_WIDTH = 768 // below this (mobile) Messaging stays a full page
export const CHAT_DOCK_MAX_OPEN = 2
const MAX_WINDOWS = 6 // open + minimized; the oldest goes first

let dock = { userId: null, windows: [] } // windows: [{ id, minimized }], most recent first
const listeners = new Set()
function update(userId, windows) {
  if (userId !== dock.userId) keepChatDraftsOf(userId)
  dock = { userId, windows: windows.slice(0, MAX_WINDOWS) }
  listeners.forEach(listener => listener())
}
const windowsOf = userId => (dock.userId === userId ? dock.windows : [])

export const subscribeChatDock = listener => { listeners.add(listener); return () => listeners.delete(listener) }
export const getChatDock = () => dock

// Opens (or brings back) a conversation's window as the most recent one.
export function openChatWindow(userId, conversationId) {
  if (!userId || !conversationId) return
  update(userId, [{ id: conversationId, minimized: false }, ...windowsOf(userId).filter(item => item.id !== conversationId)])
}
export function minimizeChatWindow(userId, conversationId) {
  update(userId, windowsOf(userId).map(item => (item.id === conversationId ? { ...item, minimized: true } : item)))
}
export function closeChatWindow(userId, conversationId) {
  update(userId, windowsOf(userId).filter(item => item.id !== conversationId))
}
export const resetChatDock = () => update(null, [])

// How many windows fit side by side next to the avatar column: 0 on mobile, 2 when wide enough.
export function maxOpenWindows(viewportWidth) {
  if (viewportWidth < CHAT_DOCK_MIN_WIDTH) return 0
  const two = 2 * CHAT_WINDOW_WIDTH + CHAT_WINDOW_GAP + CHAT_BUBBLE_COLUMN + 2 * CHAT_WINDOW_GAP
  return viewportWidth >= two ? CHAT_DOCK_MAX_OPEN : 1
}
// The most recent open windows that fit are shown; the others (minimized or not fitting) are avatars.
export function layoutDock(windows, maxOpen) {
  const open = windows.filter(item => !item.minimized).slice(0, maxOpen)
  const shown = new Set(open.map(item => item.id))
  return { open, bubbles: windows.filter(item => !shown.has(item.id)) }
}

const subscribeWidth = notify => { window.addEventListener('resize', notify); return () => window.removeEventListener('resize', notify) }
const viewportWidth = () => (typeof window === 'undefined' ? 0 : window.innerWidth)
export const useViewportWidth = () => useSyncExternalStore(subscribeWidth, viewportWidth, viewportWidth)
export const useChatDock = () => useSyncExternalStore(subscribeChatDock, getChatDock, getChatDock)
