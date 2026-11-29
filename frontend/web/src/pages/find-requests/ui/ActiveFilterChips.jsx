// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Chip } from '@/shared/ui'
import { getGroupedFilters } from '@/features/opportunity-filter'

const MAX_VISIBLE_CHIPS = 6

export function ActiveFilterChips({ filters, onChange, onFocus }) {
  const groups = getGroupedFilters(filters)
  if (!groups.length) return null
  const visibleGroups = groups.slice(0, MAX_VISIBLE_CHIPS)
  const hiddenCount = groups.length - visibleGroups.length
  return (
    <div className="flex max-h-16 flex-wrap items-start gap-1.5 overflow-hidden" aria-label="Active filters">
      {visibleGroups.map(group => (
        <Chip key={group.key} size="sm" selected
          onClick={() => onFocus(group.section)} onRemove={() => onChange({ ...filters, ...group.clear() })}
          removeLabel={`Remove filter: ${group.label}`} title={group.title && group.title !== group.label ? group.title : undefined}
          className="normal-case" value={group.label}>{group.label}</Chip>
      ))}
      {hiddenCount > 0 && <span className="px-1 py-1 text-xs text-stone-500">+{hiddenCount} more</span>}
    </div>
  )
}
