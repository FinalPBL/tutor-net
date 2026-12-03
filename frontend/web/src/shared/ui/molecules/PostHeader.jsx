import { Link } from 'react-router-dom'
import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { Avatar } from '@/shared/ui/atoms/Avatar'
import { SaveButton } from '@/shared/ui/atoms/SaveButton'
import { CloseIcon, MoreIcon } from '@/shared/ui/icons'

function FollowButton({ followed, onToggle, pending = false, label }) {
  return (
    <button
      type="button"
      onClick={onToggle}
      disabled={pending}
      aria-busy={pending || undefined}
      aria-label={label}
      aria-pressed={followed}
      className={`${POST_HEADER_TOKENS.followHitArea} motion-safe:transition-colors motion-safe:duration-200 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary hover:bg-primary/5 text-sm font-medium text-primary hover:text-primary-dark`}
    >
      {followed ? 'Following' : '+ Follow'}
    </button>
  )
}

const absoluteTime = ms => new Date(ms).toLocaleString(undefined, { dateStyle: 'medium', timeStyle: 'short' })

// `authorHref` links the name and photo to the author's profile; `avatar` is { src, onError,
// onLoad } of a signed photo link; `publishedAt` (ms) adds a <time> with the exact date on hover.
export function PostHeader({ author, variant = 'feed', onDismiss, saved, onToggleSaved, followed = false, onToggleFollow, showSave = true, showFollow = true, authorHref, avatar = null, publishedAt = null, followPending = false, menu = null }) {
  const compact = variant === 'list'
  const photo = <Avatar initials={author.initials} name={author.name} userId={author.id} size={POST_HEADER_TOKENS.avatarSize} src={avatar?.src} onError={avatar?.onError} onLoad={avatar?.onLoad} />
  const linkClass = 'rounded-sm focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
  return (
    <div data-post-header className={`flex items-center ${POST_HEADER_TOKENS.minHeight} ${POST_HEADER_TOKENS.verticalPadding} ${POST_HEADER_TOKENS.horizontalPadding} ${POST_HEADER_TOKENS.gap}`}>
      {authorHref ? <Link to={authorHref} aria-label={`${author.name} profile`} className={`shrink-0 rounded-full ${linkClass}`}>{photo}</Link> : photo}
      <div className={POST_HEADER_TOKENS.text}>
        <p className={POST_HEADER_TOKENS.name}>
          {authorHref ? <Link to={authorHref} className={`hover:underline ${linkClass}`}>{author.name}</Link> : author.name}
          {!compact && author.action && <span className={POST_HEADER_TOKENS.suffix}> {author.action}</span>}
        </p>
        <p data-post-subtitle className={POST_HEADER_TOKENS.subtitle} title={publishedAt ? absoluteTime(publishedAt) : author.subtitle}>
          {publishedAt ? <time dateTime={new Date(publishedAt).toISOString()}>{author.subtitle}</time> : author.subtitle}
        </p>
      </div>
      <div data-post-header-actions className={POST_HEADER_TOKENS.rightSlot}>
      {compact ? (showSave && <SaveButton saved={saved} onToggle={onToggleSaved} />) : <>
        {showFollow && <FollowButton followed={followed} onToggle={onToggleFollow} pending={followPending} label={`Follow ${author.name}`} />}
        {menu ?? (<button type="button" aria-label="More options" className={`${POST_HEADER_TOKENS.iconHitArea} text-stone-500 hover:bg-stone-100 hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}><MoreIcon className="h-5 w-5" /></button>)}
        {onDismiss && <button type="button" aria-label="Hide post" onClick={onDismiss} className={`${POST_HEADER_TOKENS.iconHitArea} text-stone-500 hover:bg-stone-100 hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}><CloseIcon className="h-5 w-5" /></button>}
      </>}
      </div>
    </div>
  )
}
