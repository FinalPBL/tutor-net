import { POST_HEADER_TOKENS } from '@/shared/ui/cardHeaderTokens'
import { HOME_STYLES } from '@/shared/ui/homeStyles'
import { useToggle } from '@/shared/utils'
import { BookmarkIcon } from '@/shared/ui/icons'

const SAVE_VARIANTS = Object.freeze({
  icon: `${POST_HEADER_TOKENS.iconHitArea} hover:bg-stone-100`,
  engagement: HOME_STYLES.engagementAction,
})

export function SaveButton({ variant = 'icon' }) {
  const [saved, toggleSaved] = useToggle()
  return (
    <button type="button" aria-label="Save" aria-pressed={saved} title="Save"
      onClick={event => { event.stopPropagation(); toggleSaved() }}
      className={`${SAVE_VARIANTS[variant]} transition-colors ${saved ? 'text-primary' : 'text-stone-600 hover:text-primary'}`}>
      <BookmarkIcon className={`h-5 w-5 ${saved ? 'fill-current' : ''}`} />
      {variant === 'engagement' && <span>Save</span>}
    </button>
  )
}
