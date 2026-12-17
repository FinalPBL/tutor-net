import { useEffect, useState } from 'react'
import { useInboxActorId, useNetwork, toggleFollowRemote } from '@/entities/user'
import { refreshFollowStatusRemote } from '@/entities/user/model/networkStore'
import { tokenStore } from '@/shared/api'
import { getSessionUserId } from '@/entities/profile/model/profileQueries'
import { PillButton } from '@/shared/ui'

const SOCIAL_GRAPH_USER_ID = /^[0-9a-f]{8}-[0-9a-f]{4}-[1-5][0-9a-f]{3}-[89ab][0-9a-f]{3}-[0-9a-f]{12}$/i

export function FollowButton({ person }) {
  const actorId = useInboxActorId()
  const network = useNetwork()
  const { followedIds } = network
  const followed = followedIds.includes(person.id)
  const unknown = network.unknownFollowIds?.includes(person.id) ?? false
  const [pending, setPending] = useState(false)
  const [error, setError] = useState('')
  const [feedback, setFeedback] = useState('')
  const epoch = tokenStore.epoch
  useEffect(() => {
    queueMicrotask(() => { setPending(false); setError(''); setFeedback('') })
  }, [actorId, epoch])
  const onToggle = async () => {
    if (pending || unknown) return
    setPending(true)
    setError('')
    setFeedback('')
    try {
      const result = await toggleFollowRemote(person.id, actorId, epoch)
      if (tokenStore.epoch === epoch && getSessionUserId() === actorId && result?.changed === true && result.connected) setFeedback('You are now connected.')
    } catch {
      if (tokenStore.epoch === epoch && getSessionUserId() === actorId) setError('Could not update this follow. Check your connection and try again.')
    } finally {
      if (tokenStore.epoch === epoch && getSessionUserId() === actorId) setPending(false)
    }
  }
  const retryStatus = async () => {
    if (pending) return
    setPending(true)
    setError('')
    try { await refreshFollowStatusRemote(person.id, actorId, epoch) }
    catch { if (tokenStore.epoch === epoch && getSessionUserId() === actorId) setError('Could not confirm this follow status. Retry the status check.') }
    finally { if (tokenStore.epoch === epoch && getSessionUserId() === actorId) setPending(false) }
  }
  if (!SOCIAL_GRAPH_USER_ID.test(actorId ?? '') || actorId !== getSessionUserId()
    || !SOCIAL_GRAPH_USER_ID.test(person.id ?? '') || actorId === person.id) return null
  return <div className="flex flex-col items-start gap-1">
    <PillButton disabled={pending || unknown} aria-label={`${unknown ? 'Follow status unknown for' : followed ? 'Unfollow' : 'Follow'} ${person.name}`} aria-pressed={unknown ? undefined : followed} onClick={onToggle} className="min-h-11 shrink-0 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary motion-safe:duration-200">{pending ? 'Saving…' : unknown ? 'Status unavailable' : followed ? 'Following' : '+ Follow'}</PillButton>
    {error && <p role="alert" className="max-w-48 text-xs text-red-700">{unknown ? 'Could not confirm this follow status.' : error}</p>}
    {unknown && <button type="button" disabled={pending} className="text-xs text-primary underline disabled:text-stone-400" onClick={retryStatus}>Retry status check</button>}
    {feedback && <p role="status" className="max-w-48 text-xs text-stone-600">{feedback}</p>}
  </div>
}
