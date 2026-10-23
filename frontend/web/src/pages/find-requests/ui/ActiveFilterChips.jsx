// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Chip } from '@/shared/ui'
import { getGroupedFilters } from '@/features/opportunity-filter'

export function ActiveFilterChips({ filters, onChange, onFocus }) {
  const groups = getGroupedFilters(filters)
  if (!groups.length) return null
  return (
    <div className="flex min-h-9 flex-wrap items-start gap-1.5" aria-label="Active filters">
      {groups.map(group => (
        <Chip key={group.key} size="sm" selected
          onClick={() => onFocus(group.section)} onRemove={() => onChange({ ...filters, ...group.clear() })}
          removeLabel={`Remove filter: ${group.label}`} title={group.title ?? group.label}
          className="normal-case" value={group.label}>{group.label}</Chip>
      ))}
    </div>
  )
}
