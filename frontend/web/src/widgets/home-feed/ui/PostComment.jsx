import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useAvatarImage } from '@/entities/profile'
import { usePublicProfileSummary } from '@/entities/profile/model/publicProfileQueries'
import { useCommentActions } from '@/features/feed/model/usePostEngagement'
import { profilePath } from '@/shared/config/routes'
import { Avatar } from '@/shared/ui'
import { formatMessageDate, formatMessageTime } from '@/shared/utils/messageDate'

export function PostComment({ comment, onDeleted }) {
  const [confirming, setConfirming] = useState(false)
  const { userId, reaction, deletion } = useCommentActions(comment.postId, comment.id)
  const canDelete = userId === comment.authorUserId
  const liked = Boolean(comment.likedByActor)
  const author = usePublicProfileSummary(comment.authorUserId)
  const visibleProfile = author.isSuccess ? author.data : null
  const avatar = useAvatarImage(visibleProfile)
  const name = visibleProfile?.fullName || 'TutorNET member'
  const link = visibleProfile ? profilePath(comment.authorUserId) : null
  const photo = <Avatar name={name} size="sm" {...avatar} />

  return (
    <li className="flex items-start gap-2.5 rounded-lg bg-stone-50 p-3 text-sm">
      {link ? <Link to={link} aria-label={name + ' profile'} className="shrink-0 rounded-full">{photo}</Link> : photo}
      <div className="min-w-0 flex-1">
        <div className="flex flex-wrap items-baseline gap-x-2 gap-y-0.5">
          {link ? <Link to={link} className="break-words font-semibold text-stone-900 hover:underline">{name}</Link>
            : <span className="font-semibold text-stone-700">{name}</span>}
          <time dateTime={comment.createdAt} className="text-xs text-stone-600">
            {formatMessageDate(comment.createdAt)} · {formatMessageTime(comment.createdAt)}
          </time>
        </div>
        <p className="mt-1 whitespace-pre-wrap break-words text-stone-800">{comment.content}</p>
        <div className="mt-2 flex flex-wrap items-center gap-3 text-xs">
          <button type="button" aria-label="Like comment" aria-pressed={liked}
            disabled={reaction.isPending || deletion.isPending}
            onClick={() => reaction.mutate(!liked)}
            className={liked ? 'font-semibold text-primary' : 'font-medium text-stone-700 hover:text-primary'}>
            {liked ? 'Liked' : 'Like'}
          </button>
          <span className="text-stone-600">{comment.likeCount ?? 0} likes</span>
          {canDelete && !confirming && <button type="button" aria-label="Delete comment"
            disabled={reaction.isPending} onClick={() => setConfirming(true)}
            className="font-medium text-stone-700 hover:text-red-700">Delete</button>}
          {canDelete && confirming && <>
            <button type="button" disabled={deletion.isPending || reaction.isPending}
              onClick={() => deletion.mutate(undefined, { onSuccess: onDeleted })}
              className="font-semibold text-red-700">Delete comment</button>
            <button type="button" disabled={deletion.isPending} onClick={() => { setConfirming(false); deletion.reset() }}>
              Cancel
            </button>
          </>}
        </div>
        {reaction.isError && <p role="alert" className="mt-1 text-xs text-red-700">Could not update your like.</p>}
        {deletion.isError && <p role="alert" className="mt-1 text-xs text-red-700">Could not delete this comment.</p>}
      </div>
    </li>
  )
}
