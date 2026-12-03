// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'

export function StatusBadge({ Icon, className = '', children, ...props }) {
  return (
    <span {...props} className={`inline-flex shrink-0 items-center gap-1 whitespace-nowrap rounded-full border px-2.5 py-0.5 text-xs font-semibold ${className}`}>
      {Icon && <Icon className="h-3.5 w-3.5" aria-hidden="true" />}
      {children}
    </span>
  )
}
