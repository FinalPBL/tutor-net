import { useState } from 'react'
import { SaveButton } from '@/shared/ui/atoms/SaveButton'
import { SendIcon } from '@/shared/ui/icons'
import { HOME_STYLES } from '@/shared/ui/homeStyles'
import { shareOpportunity } from '@/features/opportunity-actions/model/shareOpportunity'
import { POST_ACTION_LABELS } from '@/shared/constants'

export function OpportunityActions({ opportunityId, title, saved, onToggleSaved }) {
  const [feedback, setFeedback] = useState('')

  async function handleShare() {
    try {
      const result = await shareOpportunity(opportunityId, title)
      setFeedback(result.status === 'shared' ? 'Shared' : result.status === 'copied' ? 'Link copied' : '')
    } catch {
      setFeedback('Could not share or copy link. Please try again.')
    }
  }

  return (
    <>
      <div className="flex justify-between border-t border-stone-200 px-2">
        <SaveButton variant="engagement" saved={saved} onToggle={onToggleSaved} className="flex-1 justify-center" />
        <button type="button" aria-label={POST_ACTION_LABELS.SEND} onClick={handleShare}
          className={`${HOME_STYLES.engagementAction} flex-1 justify-center text-stone-600 transition-colors hover:text-stone-900 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}>
          <SendIcon className="h-5 w-5" />
          <span>{POST_ACTION_LABELS.SEND}</span>
        </button>
      </div>
      {feedback && <p role="status" aria-live="polite" className="px-3 pt-1 text-xs text-stone-500">{feedback}</p>}
    </>
  )
}
