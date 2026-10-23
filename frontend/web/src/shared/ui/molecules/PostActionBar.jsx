import { pluralize, useToggle } from '@/shared/utils'
import { CommentIcon, SendIcon, ThumbUpIcon } from '@/shared/ui/icons'
import { SaveButton } from '@/shared/ui/atoms/SaveButton'

import { HOME_STYLES } from '@/shared/ui/homeStyles'
const ACTIONS = [
  { label: 'Like', Icon: ThumbUpIcon },
  { label: 'Comment', Icon: CommentIcon },
]

function PostAction({ Icon, label, isActive = false, onClick }) {
  const tone = isActive ? 'text-primary' : 'text-stone-600 hover:text-stone-900'

  return (
    <button
      type="button"
      aria-label={label}
      aria-pressed={isActive}
      onClick={onClick}
      className={`${HOME_STYLES.engagementAction} transition-colors ${tone}`}
    >
      <Icon className={`h-5 w-5 ${isActive ? 'fill-current' : ''}`} />
      <span>{label}</span>
    </button>
  )
}

export function PostActionBar({ initialLikes = 0, commentCount = 0, onSend }) {
  const [isLiked, toggleLiked] = useToggle()
  const likeCount = initialLikes + (isLiked ? 1 : 0)
  const activeStates = { Like: isLiked }
  const handlers = { Like: toggleLiked }

  return (
    <>
      <div className="flex items-center justify-between px-4 py-2 text-xs text-stone-500">
        <span>{pluralize(likeCount, 'like')}</span>
        <span>{pluralize(commentCount, 'comment')}</span>
      </div>
      <div className="flex justify-between border-t border-stone-200 px-2">
        {ACTIONS.map(({ Icon, label }) => (
          <PostAction
            key={label}
            Icon={Icon}
            label={label}
            isActive={activeStates[label]}
            onClick={handlers[label]}
          />
        ))}
        <SaveButton variant="engagement" />
        <PostAction Icon={SendIcon} label="Send" onClick={onSend} />
      </div>
    </>
  )
}
