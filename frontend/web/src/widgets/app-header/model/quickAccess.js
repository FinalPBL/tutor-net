import { matchesFoldedText } from '@/shared/utils'

// UI-11 Quick Access: Messaging and Notifications open a popover on desktop, the full page below it.
export const QUICK_ACCESS_MIN_WIDTH = '(min-width: 768px)'
export const QUICK_ACCESS_PREVIEW = 8
export const usesQuickAccess = () => typeof window !== 'undefined' && Boolean(window.matchMedia?.(QUICK_ACCESS_MIN_WIDTH).matches)

// Only one header popover is open at a time; pressing the same button again closes it.
export const toggleQuickAccess = (current, id) => (current === id ? null : id)

export const NOTIFICATION_TABS = Object.freeze([{ id: 'all', label: 'All' }, { id: 'unread', label: 'Unread' }])
export const filterNotifications = (items, tab) => (tab === 'unread' ? items.filter(item => !item.isRead) : items)

// Conversation search matches the peer's name, with or without Vietnamese diacritics.
export const matchesConversation = (name, query) => matchesFoldedText(name ?? '', query)
