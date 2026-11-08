import { truncateAtWord, useToggle } from '@/shared/utils'

const PREVIEW_LENGTH = 180

export function TextBody({ content }) {
  const [isExpanded, toggleExpanded] = useToggle()
  const isLong = content.length > PREVIEW_LENGTH
  const visibleText = isExpanded || !isLong ? content : `${truncateAtWord(content, PREVIEW_LENGTH)}… `

  return (
    <p className="px-5 py-4 text-sm leading-relaxed text-stone-800">
      {visibleText}
      {isLong && (
        <button type="button" onClick={toggleExpanded} className="text-sm font-semibold text-stone-500 hover:underline">
          {isExpanded ? ' less' : 'more'}
        </button>
      )}
    </p>
  )
}