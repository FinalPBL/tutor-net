// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import './profilePage.css'
import { Link } from 'react-router-dom'
import { ArrowLeftIcon, Badge, Card, HOME_STYLES, OverflowMenu, PageContainer } from '@/shared/ui'

// Shared presentation of every profile page (FIX-16): My Profile (learner and tutor), the public
// tutor and learner profiles and Become a Tutor. Same App Shell background, column widths, card
// style and spacing as the rest of TutorNET; data and actions stay with each page.

const FOCUS = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

// All Profile variants use one centered content column.
export function ProfilePageShell({ header, back = null, aside = null, children }) {
  return (
    <div className="min-h-screen bg-stone-100">
      {header}
      <PageContainer columns="single" className="profile-page-container">
        <main className="min-w-0 space-y-4">
          {back}
          {children}
          {aside}
        </main>
      </PageContainer>
    </div>
  )
}

// One back link per page.
export function ProfileBackLink({ to, onClick, children }) {
  const className = `inline-flex w-fit items-center gap-1.5 rounded-sm text-sm font-semibold text-primary underline-offset-4 hover:underline ${FOCUS}`
  const content = <><ArrowLeftIcon className="h-4 w-4" />{children}</>
  return to ? <Link to={to} className={className}>{content}</Link> : <button type="button" onClick={onClick} className={className}>{content}</button>
}

// Shared FIX-20 identity header; route-specific metadata, role badges and actions stay with each page.
export function ProfileHero({ avatar, name, meta = null, badges = null, actions = null, titleAs: Title = 'h1', children = null }) {
  return (
    // FIX-20: one header for My Profile and the public Learner / Tutor profiles — the sidebar's cover
    // gradient, and a compact row (photo, name and details side by side; actions on the right).
    <Card as="section" padding="flush">
      <div aria-hidden="true" className={`h-20 rounded-t-xl ${HOME_STYLES.profileCover}`} />
      <div className="px-5 pb-5 sm:px-6">
        <div className="flex flex-wrap items-end gap-x-4 gap-y-3">
          <div className="-mt-10 shrink-0 rounded-full border-4 border-white bg-white">{avatar}</div>
          <div className="min-w-0 flex-1 basis-48">
            <Title className="break-words text-xl font-semibold tracking-tight text-stone-900 sm:text-2xl">{name}</Title>
            {meta && <div className="mt-0.5 break-words text-sm text-stone-600">{meta}</div>}
          </div>
          {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
        </div>
        {badges && <div className="mt-3 flex flex-wrap gap-2">{badges}</div>}
        {children}
      </div>
    </Card>
  )
}

// Role badges shared by My Profile and the public profiles: the same words everywhere ("Learner",
// "Tutor"), plus page-specific badges (verification, grade) after them.
const ROLE_LABELS = Object.freeze({ LEARNER: 'Learner', TUTOR: 'Tutor', ADMIN: 'Admin' })
export function ProfileRoleBadges({ roles = [], children = null }) {
  return <>{roles.map(role => <Badge key={role}>{ROLE_LABELS[String(role).toUpperCase()] ?? role}</Badge>)}{children}</>
}

export { ProfileSection } from '@/shared/ui/molecules/ProfileSections'

// Label/value pairs; `wide` items take the whole row (About me, bio).
export function ProfileFacts({ fields, empty = 'Not added yet' }) {
  return (
    <dl className="grid gap-x-6 gap-y-4 text-sm sm:grid-cols-2">
      {fields.map(({ label, value, wide }) => (
        <div key={label} className={`min-w-0 ${wide ? 'sm:col-span-2' : ''}`}>
          <dt className="text-xs font-medium text-stone-500">{label}</dt>
          <dd className={`mt-1 whitespace-pre-wrap break-words leading-relaxed ${value === 0 || value ? 'text-stone-800' : 'text-stone-400'}`}>{value === 0 ? 0 : value || empty}</dd>
        </div>
      ))}
    </dl>
  )
}

// A profile the Profile Service did not return (404). The API does not say why, so the text stays
// neutral.
export function ProfileUnavailable({ title = 'Profile not available', text = 'This profile can’t be shown right now. It may not be public, or it may not exist.', action = null }) {
  return (
    <Card as="section" padding="compact" className="sm:p-5">
      <h1 className="text-xl font-semibold text-stone-900">{title}</h1>
      <p className="mt-1 text-sm text-stone-600">{text}</p>
      {action && <div className="mt-3">{action}</div>}
    </Card>
  )
}

export function ProfileAccountMenu({ onSelect }) {
  return <OverflowMenu label="Account options" items={[
    { label: 'Account Settings', onSelect: () => onSelect('Account Settings') },
    { label: 'Change Password', onSelect: () => onSelect('Change Password') },
  ]} />
}
