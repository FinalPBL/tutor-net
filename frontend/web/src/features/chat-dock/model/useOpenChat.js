import { useLocation, useNavigate } from 'react-router-dom'
import { chatPath } from '@/entities/chat'
import { useSessionUserId } from '@/entities/profile'
import { CHAT_DOCK_MIN_WIDTH, openChatWindow } from './chatDock'
import { chatDockAllowed } from './chatDockRoutes'

// Opens a conversation where the person is: a floating window on wide screens, otherwise (mobile,
// or already on the Messaging page) the Messaging page with that conversation.
export function useOpenChat() {
  const navigate = useNavigate()
  const { pathname } = useLocation()
  const userId = useSessionUserId()
  return conversationId => {
    if (userId && window.innerWidth >= CHAT_DOCK_MIN_WIDTH && chatDockAllowed(pathname)) openChatWindow(userId, conversationId)
    else navigate(chatPath(conversationId))
  }
}
