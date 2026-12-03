import { Link } from 'react-router-dom'
import { formatMessageDate, formatMessageTime } from '@/shared/utils/messageDate'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { Avatar } from '@/shared/ui/atoms/Avatar'
import { SaveButton } from '@/shared/ui/atoms/SaveButton'
import { CloseIcon, MoreIcon } from '@/shared/ui/icons'

function FollowButton({ followed, onToggle, pending }) {
  return (
    <button
      type="button"
      onClick={onToggle}
      aria-pressed={followed}
      disabled={pending}
      className={`${POST_HEADER_TOKENS.followHitArea} motion-safe:transition-colors motion-safe:duration-200 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary hover:bg-primary/5 text-sm font-medium text-primary hover:text-primary-dark`}
    >
      {followed ? 'Following' : '+ Follow'}
    </button>
  )
}

export function PostHeader({ author, authorPath, publishedAt, variant = 'feed', onDismiss, saved, onToggleSaved, followed = false, onToggleFollow, showSave = true, avatar, showFollow = true, followPending = false }) {
  const compact = variant === 'list'
  const postedAt = publishedAt == null ? null : new Date(publishedAt)
  const hasPostedAt = postedAt && Number.isFinite(postedAt.getTime())
  const photo = <Avatar initials={author.initials} name={author.name} size={POST_HEADER_TOKENS.avatarSize} {...avatar} />
  return (
    <div data-post-header className={`flex items-center ${POST_HEADER_TOKENS.minHeight} ${POST_HEADER_TOKENS.verticalPadding} ${POST_HEADER_TOKENS.horizontalPadding} ${POST_HEADER_TOKENS.gap}`}>
      {authorPath ? <Link to={authorPath} aria-label={author.name + " profile"}>{photo}</Link> : photo}
      <div className={POST_HEADER_TOKENS.text}>
        <p className={POST_HEADER_TOKENS.name}>
          {authorPath ? <Link to={authorPath} className="hover:underline">{author.name}</Link> : author.name}
          {!compact && author.action && <span className={POST_HEADER_TOKENS.suffix}> {author.action}</span>}
        </p>
        <p data-post-subtitle className={POST_HEADER_TOKENS.subtitle} title={author.subtitle}>
          {author.subtitle}
          {hasPostedAt && <>
            {author.subtitle && ' · '}
            <time dateTime={postedAt.toISOString()}>{formatMessageDate(postedAt)} · {formatMessageTime(postedAt)}</time>
          </>}
        </p>
      </div>
      <div data-post-header-actions className={POST_HEADER_TOKENS.rightSlot}>
      {compact ? (showSave && <SaveButton saved={saved} onToggle={onToggleSaved} />) : <>
        {showFollow && <FollowButton followed={followed} onToggle={onToggleFollow} pending={followPending} />}
        <button type="button" aria-label="More options" className={`${POST_HEADER_TOKENS.iconHitArea} text-stone-500 hover:bg-stone-100 hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}><MoreIcon className="h-5 w-5" /></button>
        {onDismiss && <button type="button" aria-label="Hide post" onClick={onDismiss} className={`${POST_HEADER_TOKENS.iconHitArea} text-stone-500 hover:bg-stone-100 hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}><CloseIcon className="h-5 w-5" /></button>}
      </>}
      </div>
    </div>
  )
}
