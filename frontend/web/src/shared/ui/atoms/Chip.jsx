// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { CHIP_SIZES } from '@/shared/ui/filterControlTokens'
import { APPLICATION_TOKENS } from '@/shared/ui/applicationTokens'
import { CheckIcon, CloseIcon } from '@/shared/ui/icons'

export function Chip({ selected, children, onClick, value, size = 'md', className = '', onRemove, removeLabel, removeClassName = '', showSelectedIcon = true, tone = 'default', ...props }) {
  const sizeClassName = CHIP_SIZES[size]
  const Tag = onRemove ? 'span' : 'button'
  return (
    <Tag type={onRemove ? undefined : 'button'} value={onRemove ? undefined : value} aria-pressed={onRemove || props.role === 'tab' ? undefined : selected} onClick={onRemove ? undefined : onClick} className={`inline-flex max-w-full items-center gap-1 rounded-full border ${sizeClassName} font-medium transition focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary ${selected ? (tone === 'application' ? APPLICATION_TOKENS.selectedTab : 'border-primary bg-primary/10 text-primary') : APPLICATION_TOKENS.unselectedTab} ${className}`} {...props}>
      {selected && !onRemove && showSelectedIcon && <CheckIcon className="h-3.5 w-3.5 shrink-0" />}
      <span className="min-w-0 break-words">{onRemove ? <button type="button" onClick={onClick} className="text-left [overflow-wrap:anywhere]">{children}</button> : children}</span>
      {onRemove && <button type="button" aria-label={removeLabel ?? `Remove filter: ${value}`} onClick={event => { event.stopPropagation(); onRemove() }} title={removeLabel ?? `Remove filter: ${value}`} className={`inline-flex items-center justify-center shrink-0 rounded px-0.5 hover:text-primary disabled:opacity-50 disabled:pointer-events-none focus-visible:outline-2 focus-visible:outline-primary ${removeClassName}`}><CloseIcon size="small" /></button>}
    </Tag>
  )
}
