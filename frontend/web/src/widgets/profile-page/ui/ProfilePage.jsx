// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React, { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { ArrowLeftIcon, Card } from '@/shared/ui'

// Shared presentation of every profile page (FIX-16): My Profile (learner and tutor), the public
// tutor and learner profiles and Become a Tutor. Same App Shell background, column widths, card
// style and spacing as the rest of TutorNET; data and actions stay with each page.

const FOCUS = 'focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary'

// Navbar + one content column, or content + a side column that stays in view on wide screens.
export function ProfilePageShell({ header, back = null, aside = null, children }) {
  const hasAside = Boolean(aside)
  const asideRef = useRef(null)
  const [fits, setFits] = useState(false)
  useEffect(() => {
    const node = asideRef.current
    if (!node) return
    const measure = () => setFits(node.getBoundingClientRect().height <= window.innerHeight - 112)
    measure()
    const observer = new ResizeObserver(measure)
    observer.observe(node)
    window.addEventListener('resize', measure)
    return () => { observer.disconnect(); window.removeEventListener('resize', measure) }
  }, [hasAside])
  return (
    <div className="min-h-screen bg-stone-100">
      {header}
      <div className={`mx-auto grid w-full gap-4 px-4 py-6 sm:px-6 ${aside ? 'max-w-6xl lg:grid-cols-[minmax(0,1fr)_320px] lg:items-start' : 'max-w-4xl'}`}>
        <main className="min-w-0 space-y-4">
          {back}
          {children}
        </main>
        {aside && (
          <aside ref={asideRef} aria-label="Profile side panel" className={`min-w-0 space-y-4 ${fits ? 'lg:sticky lg:top-[5.5rem]' : ''}`}>
            {aside}
          </aside>
        )}
      </div>
    </div>
  )
}

// One back link per page.
export function ProfileBackLink({ to, onClick, children }) {
  const className = `inline-flex w-fit items-center gap-1.5 rounded-sm text-sm font-semibold text-primary underline-offset-4 hover:underline ${FOCUS}`
  const content = <><ArrowLeftIcon className="h-4 w-4" />{children}</>
  return to ? <Link to={to} className={className}>{content}</Link> : <button type="button" onClick={onClick} className={className}>{content}</button>
}

// Identity card at the top: a solid primary band (no gradient), the avatar over it, name, one line
// of details, badges and the page's own actions.
export function ProfileHero({ avatar, name, meta = null, badges = null, actions = null, titleAs: Title = 'h1', children = null }) {
  return (
    <Card as="section" padding="flush" className="overflow-hidden">
      <div aria-hidden="true" className="h-16 bg-primary" />
      <div className="px-5 pb-5 sm:px-6">
        <div className="flex flex-wrap items-end justify-between gap-3">
          <div className="-mt-10 shrink-0 rounded-full border-4 border-white bg-white">{avatar}</div>
          {actions && <div className="flex flex-wrap items-center gap-2">{actions}</div>}
        </div>
        <Title className="mt-3 break-words text-2xl font-semibold tracking-tight text-stone-900">{name}</Title>
        {meta && <div className="mt-1 break-words text-sm text-stone-600">{meta}</div>}
        {badges && <div className="mt-3 flex flex-wrap gap-2">{badges}</div>}
        {children}
      </div>
    </Card>
  )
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
