import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { HOME_STYLES } from '@/shared/ui/homeStyles'
import { useToggle } from '@/shared/utils'
import { POST_ACTION_LABELS } from '@/shared/constants'
import { BookmarkIcon } from '@/shared/ui/icons'

const SAVE_VARIANTS = Object.freeze({
  icon: `${POST_HEADER_TOKENS.iconHitArea} hover:bg-stone-100`,
  engagement: HOME_STYLES.engagementAction,
})

export function SaveButton({ variant = 'icon', saved: savedProp, onToggle, className = '' }) {
  const [localSaved, toggleLocalSaved] = useToggle()
  const saved = savedProp ?? localSaved
  const toggleSaved = onToggle ?? toggleLocalSaved
  const label = saved ? 'Unsave' : POST_ACTION_LABELS.SAVE
  return (
    <button type="button" aria-label={label} aria-pressed={saved} title={label}
      onClick={event => { event.stopPropagation(); toggleSaved() }}
      className={`${SAVE_VARIANTS[variant]} ${className} transition-colors ${saved ? 'text-primary' : 'text-stone-600 hover:text-primary'} focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}>
      <BookmarkIcon className={`${HOME_STYLES.saveIcon} ${variant === 'engagement' ? 'h-4 w-4 sm:h-5 sm:w-5' : 'h-5 w-5'} ${saved ? 'fill-current save-pulse' : ''}`} />
      {variant === 'engagement' && <span>{saved ? 'Saved' : POST_ACTION_LABELS.SAVE}</span>}
    </button>
  )
}
