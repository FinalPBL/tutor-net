import { useState } from 'react'
import { pluralize } from '@/shared/utils'
import { usePostLiked } from '@/entities/post'
import { CommentIcon, SendIcon, ThumbUpIcon } from '@/shared/ui/icons'
import { SaveButton } from '@/shared/ui/atoms/SaveButton'

import { HOME_STYLES } from '@/shared/ui/homeStyles'
import { POST_ACTION_LABELS } from '@/shared/constants'
const ACTIONS = [
  { label: 'Like', Icon: ThumbUpIcon },
  { label: 'Comment', Icon: CommentIcon },
]

function PostAction({ Icon, label, isActive = false, onClick, disabled }) {
  const tone = isActive ? 'text-primary' : 'text-stone-600 hover:text-primary'

  return (
    <button
      type="button"
      aria-label={label}
      aria-pressed={isActive}
      onClick={onClick}
      disabled={disabled}
      className={`${HOME_STYLES.engagementAction} focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary transition-colors ${tone}`}
    >
      <Icon className={`h-5 w-5 ${isActive ? 'fill-current' : ''}`} />
      <span>{label}</span>
    </button>
  )
}

export function PostActionBar({ postId, initialLikes = 0, commentCount = 0, onSend, saved, onToggleSaved, showEngagement = true, likeControl, onComment, commentsOpen = false }) {
  const [isLiked, toggleLiked] = usePostLiked(postId)
  const [feedback, setFeedback] = useState('')
  const likeCount = initialLikes + (!likeControl && isLiked ? 1 : 0)
  const activeStates = { Like: likeControl?.liked ?? isLiked, Comment: commentsOpen }
  const handlers = { Like: likeControl?.toggle ?? toggleLiked, Comment: onComment }
  async function handleSend() {
    try {
      const result = await onSend?.()
      setFeedback(result?.status === 'shared' ? 'Shared' : result?.status === 'copied' ? 'Link copied' : '')
    } catch {
      setFeedback('Could not share or copy link. Please try again.')
    }
  }

  return (
    <>
      {showEngagement && <div className="flex items-center justify-between px-4 py-2 text-xs text-stone-500">
        <span>{pluralize(likeCount, 'like')}</span>
        <span>{pluralize(commentCount, 'comment')}</span>
      </div>}
      <div className="flex flex-wrap justify-between border-t border-stone-200 px-2">
        {showEngagement && ACTIONS.map(({ Icon, label }) => (
          <PostAction
            key={label}
            Icon={Icon}
            label={label}
            isActive={activeStates[label]}
            onClick={handlers[label]}
            disabled={label === "Like" && likeControl?.pending}
          />
        ))}
        <SaveButton variant="engagement" saved={saved} onToggle={onToggleSaved} />
        <PostAction Icon={SendIcon} label={POST_ACTION_LABELS.SEND} onClick={handleSend} />
      </div>
      <p role="status" aria-live="polite" className="min-h-5 px-3 pt-1 text-xs text-stone-500">{feedback}</p>
    </>
  )
}
