// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Card } from '@/shared/ui/atoms/Card'
import { PencilIcon, PlusCircleIcon, TrashIcon, LockIcon, SettingsIcon, ChevronRightIcon, CheckIcon } from '@/shared/ui/icons'

const FOCUS = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'
export function ProfileButton({ variant = 'outline', iconOnly = false, className = '', children, ...props }) {
  return <button type="button" className={`inline-flex items-center justify-center gap-2 rounded-lg border ${iconOnly ? 'h-10 w-10 shrink-0 p-2' : 'min-h-10 px-3 py-2'} text-sm font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-50 ${FOCUS} ${variant === 'solid' ? 'border-primary bg-primary text-white hover:bg-primary-dark' : 'border-stone-300 bg-white text-stone-700 hover:bg-stone-50'} ${className}`} {...props}>{children}</button>
}

export function ProfileSection({ title, action = null, id, label, children }) {
  return (
    <Card as="section" padding="compact" className="sm:p-5" aria-labelledby={id} aria-label={id ? undefined : (label ?? title)}>
      <div className="flex flex-wrap items-center justify-between gap-2">
        <h2 id={id} className="text-lg font-semibold text-stone-900">{title}</h2>
        {action}
      </div>
      <div className="mt-3">{children}</div>
    </Card>
  )
}


export function ProfileItem({ children, actions, className = '', ...props }) {
  return <li className={`flex flex-wrap items-start justify-between gap-3 py-3 text-sm break-words first:pt-0 last:pb-0 [&>div:first-child]:min-w-0 [&>div:first-child]:flex-1 [&>div:first-child]:basis-48 ${className}`} {...props}>
    {actions ? <div className="min-w-0 flex-1 basis-48 break-words">{children}</div> : children}
    {actions && <div className="flex shrink-0 flex-wrap items-center gap-2">{actions}</div>}
  </li>
}

export function ProfileAddButton({ children, ...props }) {
  return <ProfileButton {...props}><PlusCircleIcon className="h-4 w-4" />{children}</ProfileButton>
}

// Two direct icon actions keep keyboard access simple and deletion behind the existing confirmation.
export function ProfileIconButton({ children, title, ...props }) {
  return <ProfileButton title={title ?? props['aria-label']} {...props} iconOnly>
    {children === 'Edit' ? <PencilIcon className="h-4 w-4" /> : <TrashIcon className="h-4 w-4" />}
  </ProfileButton>
}

export function ProfileVerificationBadge({ status, children }) {
  const color = { VERIFIED: 'bg-green-50 text-green-800', PENDING: 'bg-amber-50 text-amber-800', REJECTED: 'bg-red-50 text-red-800' }[status] ?? 'bg-stone-100 text-stone-700'
  return <span className={`inline-flex items-center gap-1 rounded-full px-2.5 py-1 text-xs font-medium ${color}`}>{status === 'VERIFIED' && <CheckIcon className="h-3 w-3" />}{children}</span>
}

export function ProfileSecurityLinks({ onSelect }) {
  return <nav aria-label="Account & Security" className="divide-y divide-stone-200">
    {['Change Password', 'Account settings'].map(label => <button key={label} type="button" onClick={() => onSelect(label)} className={`flex min-h-11 w-full items-center gap-3 rounded-lg py-3 text-left text-sm font-medium text-stone-700 hover:bg-stone-50 ${FOCUS}`}>
      {label === 'Change Password' ? <LockIcon className="h-4 w-4" /> : <SettingsIcon className="h-4 w-4" />}
      <span className="flex-1">{label}</span><ChevronRightIcon className="h-4 w-4" />
    </button>)}
  </nav>
}
