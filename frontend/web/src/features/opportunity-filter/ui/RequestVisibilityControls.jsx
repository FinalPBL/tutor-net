// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'

const VISIBILITY_CONTROLS = Object.freeze([
  { key: 'showMyApplications', label: 'Show my applications', defaultValue: true },
  { key: 'includeClosed', label: 'Include closed', defaultValue: false },
])

export function RequestVisibilityControls({ filters, onChange, hidden = [] }) {
  return (
    <fieldset className="space-y-3 border-t border-stone-200 py-3">
      <legend className="sr-only">Request visibility</legend>
      {VISIBILITY_CONTROLS.filter(control => !hidden.includes(control.key)).map(control => (
        <label key={control.key} className={`flex items-center justify-between gap-3 ${FILTER_CONTROL_TOKENS.subLabel} text-stone-700`}>
          {control.label}
          <input type="checkbox" role="switch" className="h-4 w-4 accent-primary"
            checked={filters[control.key] ?? control.defaultValue}
            onChange={event => onChange({ ...filters, [control.key]: event.target.checked })} />
        </label>
      ))}
    </fieldset>
  )
}
