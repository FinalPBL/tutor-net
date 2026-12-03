import { truncateAtWord, useToggle } from '@/shared/utils'

const PREVIEW_LENGTH = 180

export function TextBody({ content }) {
  const [isExpanded, toggleExpanded] = useToggle()
  const isLong = content.length > PREVIEW_LENGTH
  const visibleText = isExpanded || !isLong ? content : `${truncateAtWord(content, PREVIEW_LENGTH)}… `

  return (
    <p className="whitespace-pre-wrap [overflow-wrap:anywhere] py-3 text-sm leading-relaxed text-stone-800">
      {visibleText}
      {isLong && (
        <button type="button" onClick={toggleExpanded} aria-expanded={isExpanded} aria-label={isExpanded ? 'Show less post text' : 'Show full post text'} className="rounded-sm focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary text-sm font-semibold text-stone-500 hover:underline">
          {isExpanded ? ' less' : 'more'}
        </button>
      )}
    </p>
  )
}