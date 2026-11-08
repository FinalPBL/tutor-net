import { Chip } from '@/shared/ui/atoms'

import { useState } from 'react'

export function MultiSelectField({ id, label, options, values, onToggle, required = false, maxVisible }) {
  const [isExpanded, setIsExpanded] = useState(false)
  const visibleOptions = maxVisible && !isExpanded ? options.slice(0, maxVisible) : options

  return (
    <fieldset id={id} className="mb-5">
      <legend className="mb-2 text-sm font-medium">{label}{required && <span className="ml-1 text-red-600">*</span>}</legend>
      <div className="flex flex-wrap gap-2">
        {visibleOptions.map(option => (
          <Chip key={option.id} value={option.id} selected={values.includes(option.id)} onClick={() => onToggle(option.id)}>{option.name}</Chip>
        ))}
      </div>
      {maxVisible && options.length > maxVisible && (
        <button type="button" onClick={() => setIsExpanded(value => !value)} className="mt-2 text-xs font-semibold text-primary hover:underline">
          {isExpanded ? 'Show less' : 'Show more'}
        </button>
      )}
    </fieldset>
  )
}
