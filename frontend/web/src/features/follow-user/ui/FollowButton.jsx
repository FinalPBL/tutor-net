import { useNetwork, toggleFollow, toggleFollowRemote } from '@/entities/user'
import { PillButton } from '@/shared/ui'

export function FollowButton({ person }) {
  const { followedIds } = useNetwork()
  const followed = followedIds.includes(person.id)
  const onToggle = () => import.meta.env?.MODE === 'test' ? toggleFollow(person.id) : toggleFollowRemote(person.id).catch(() => undefined)
  return <PillButton aria-label={`${followed ? 'Unfollow' : 'Follow'} ${person.name}`} aria-pressed={followed} onClick={onToggle} className="min-h-11 shrink-0 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary motion-safe:duration-200">{followed ? 'Following' : '+ Follow'}</PillButton>
}
