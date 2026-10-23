// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Chip } from '@/shared/ui'

export function ChipGroup({ label, options, values, onToggle, className = '', size = 'sm', formatLabel = option => option.name }) {
  return (
    <fieldset className={`min-w-0 ${className}`}>
      <legend className="sr-only">{label}</legend>
      <div className="flex min-w-0 flex-wrap gap-1.5">
        {options.map(option => (
          <Chip key={option.id} value={option.id} selected={values.includes(option.id)} onClick={() => onToggle(option.id)} size={size} className="max-w-full">
            {option.control ? option.name : formatLabel(option)}
          </Chip>
        ))}
      </div>
    </fieldset>
  )
}
