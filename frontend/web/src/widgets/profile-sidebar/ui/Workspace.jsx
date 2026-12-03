// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Link } from 'react-router-dom'
import { Card, ChevronRightIcon, PencilIcon, SettingsIcon, PlusCircleIcon, ArticleIcon } from '@/shared/ui'
import { ROUTES } from '@/shared/config'

// Only existing self-service flows belong here; the Navbar owns page navigation.
export function Workspace({ learner = false, editable = false, embedded = false }) {
  const Container = embedded ? 'div' : Card
  const actions = [
    { label: learner ? 'Create Request' : 'View My Profile', to: learner ? ROUTES.createLearningRequest : ROUTES.me, Icon: learner ? PlusCircleIcon : ArticleIcon },
    ...(learner ? [{ label: 'My Profile', to: ROUTES.me, Icon: ArticleIcon }] : []),
    ...(editable ? [{ label: 'Edit Profile', to: ROUTES.me, state: { profileAction: 'edit' }, Icon: PencilIcon }] : []),
    { label: 'Account Settings', to: ROUTES.me, state: { profileAction: 'settings' }, Icon: SettingsIcon },
  ]
  return <Container {...(embedded ? {} : { padding: 'compact' })} aria-label="Personal workspace" className={embedded ? 'border-t border-stone-200 p-3 text-left' : ''}>
    <h2 className="mb-1 px-2 text-sm font-semibold text-stone-900">Workspace</h2>
    <nav aria-label="Personal workspace actions">
      {actions.map(({ label, to, state, Icon }) => <Link key={label} to={to} state={state} className="flex min-h-10 items-center gap-3 rounded-lg px-2 py-2 text-sm font-medium text-stone-700 transition-colors hover:bg-stone-50 hover:text-primary focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">
        <Icon className="h-4 w-4 shrink-0" aria-hidden="true" /><span className="min-w-0 flex-1 break-words">{label}</span><ChevronRightIcon className="h-4 w-4 shrink-0 text-stone-400" aria-hidden="true" />
      </Link>)}
    </nav>
  </Container>
}
