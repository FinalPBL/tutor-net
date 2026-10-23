import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { useToggle } from '@/shared/utils'
import { Avatar } from '@/shared/ui/atoms/Avatar'
import { SaveButton } from '@/shared/ui/atoms/SaveButton'
import { CloseIcon, MoreIcon } from '@/shared/ui/icons'

function FollowButton() {
  const [isFollowing, toggleFollowing] = useToggle()

  return (
    <button
      type="button"
      onClick={toggleFollowing}
      aria-pressed={isFollowing}
      className={`${POST_HEADER_TOKENS.followHitArea} text-sm font-medium text-primary transition-colors hover:text-primary-dark`}
    >
      {isFollowing ? 'Following' : '+ Follow'}
    </button>
  )
}

export function PostHeader({ author, variant = 'feed', onDismiss }) {
  const compact = variant === 'list'
  return (
    <div data-post-header className={`flex items-center ${POST_HEADER_TOKENS.minHeight} ${POST_HEADER_TOKENS.verticalPadding} ${POST_HEADER_TOKENS.horizontalPadding} ${POST_HEADER_TOKENS.gap}`}>
      <Avatar initials={author.initials} size={POST_HEADER_TOKENS.avatarSize} />
      <div className={POST_HEADER_TOKENS.text}>
        <p className={POST_HEADER_TOKENS.name}>
          {author.name}
          {!compact && author.action && <span className={POST_HEADER_TOKENS.suffix}> {author.action}</span>}
        </p>
        <p data-post-subtitle className={POST_HEADER_TOKENS.subtitle} title={author.subtitle}>{author.subtitle}</p>
      </div>
      <div data-post-header-actions className={POST_HEADER_TOKENS.rightSlot}>
      {compact ? <SaveButton /> : <>
        <FollowButton />
        <button type="button" aria-label="More options" className={`${POST_HEADER_TOKENS.iconHitArea} text-stone-500`}><MoreIcon className="h-5 w-5" /></button>
        {onDismiss && <button type="button" aria-label="Hide post" onClick={onDismiss} className={`${POST_HEADER_TOKENS.iconHitArea} text-stone-500`}><CloseIcon className="h-5 w-5" /></button>}
      </>}
      </div>
    </div>
  )
}