import { useNetwork, toggleFollow } from '@/entities/user'
import { PillButton } from '@/shared/ui'

export function FollowButton({ person }) {
  const { followedIds } = useNetwork()
  const followed = followedIds.includes(person.id)
  return <PillButton aria-label={`${followed ? 'Unfollow' : 'Follow'} ${person.name}`} aria-pressed={followed} onClick={() => toggleFollow(person.id)} className="min-h-11 shrink-0 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary motion-safe:duration-200">{followed ? 'Following' : '+ Follow'}</PillButton>
}
