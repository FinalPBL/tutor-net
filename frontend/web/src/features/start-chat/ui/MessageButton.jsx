import { useState } from 'react'
import { isChatNotAllowed, isChatUnavailable, useOpenConversation } from '@/entities/chat'
import { useOpenChat } from '@/features/chat-dock'
import { isChatConfigured } from '@/shared/config'
import { PillButton } from '@/shared/ui'

// Message a matched person: POST /api/v1/conversations (Marketplace decides who may chat), then
// open it in a chat window (FIX-30; the Messaging page on mobile). Not shown when chat is not configured on this site.
export function MessageButton({ peerUserId, label = 'Message', className }) {
  const open = useOpenConversation()
  const openChat = useOpenChat()
  const [problem, setProblem] = useState('')
  if (!isChatConfigured() || !peerUserId) return null
  async function start() {
    setProblem('')
    try {
      const conversation = await open.mutateAsync(peerUserId)
      openChat(conversation.id)
    } catch (error) {
      setProblem(isChatNotAllowed(error) ? 'You can message only people you are matched with.'
        : isChatUnavailable(error) ? 'Chat isn’t available right now. Try again later.' : 'Couldn’t open the conversation. Try again.')
    }
  }
  return <>
    <PillButton className={className} onClick={start} disabled={open.isPending}>{open.isPending ? 'Opening…' : label}</PillButton>
    {problem && <p role="alert" className="basis-full text-xs text-red-700">{problem}</p>}
  </>
}
