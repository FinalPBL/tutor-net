import { createElement, useEffect, useId, useSyncExternalStore } from 'react'
import { useBlocker } from 'react-router-dom'
import { createUnsavedRegistry } from '@/shared/model/unsavedRegistry'

// One registry for the app: every form with unsaved changes registers here (see unsavedRegistry).
const registry = createUnsavedRegistry()

// The only `useBlocker` of the page. It blocks while any registered form has unsaved changes
// and publishes the blocked navigation so the first dirty form can confirm or cancel it.
function UnsavedNavigationGuard() {
  const blocker = useBlocker(() => registry.isBlocking())
  const version = useSyncExternalStore(registry.subscribe, registry.getVersion, registry.getVersion)
  useEffect(() => {
    if (blocker.state !== 'blocked') { registry.setBlocked(null); return }
    // Every form became clean (saved, cancelled or unmounted) while blocked: nothing to confirm.
    if (!registry.isBlocking()) { blocker.reset(); return }
    registry.setBlocked(blocker)
  }, [blocker, version])
  useEffect(() => () => registry.setBlocked(null), [])
  return null
}

// Returns the blocker of this form: `state` is 'blocked' only for the first dirty form, which
// shows the confirmation. `guard` must be rendered by the form (it is null except for the leader).
export function useUnsavedNavigation(dirty, allowNavigation) {
  const id = useId()
  useSyncExternalStore(registry.subscribe, registry.getVersion, registry.getVersion)
  useEffect(() => { registry.set(id, { dirty: Boolean(dirty), allow: allowNavigation }) }, [id, dirty, allowNavigation])
  useEffect(() => () => registry.remove(id), [id])
  useEffect(() => {
    if (!dirty) return
    const warn = event => { event.preventDefault(); event.returnValue = '' }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [dirty])
  const blocked = registry.getBlocked()
  const mine = Boolean(blocked) && registry.firstBlockingId() === id
  return {
    state: mine ? 'blocked' : 'unblocked',
    proceed: mine ? () => blocked.proceed() : undefined,
    reset: mine ? () => blocked.reset() : undefined,
    guard: registry.leaderId() === id ? createElement(UnsavedNavigationGuard) : null,
  }
}
