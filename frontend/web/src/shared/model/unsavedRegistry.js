// Coordinates every form with unsaved changes on the current page so that exactly one router
// blocker decides for all of them. React Router consults only one blocker at a time, so one
// blocker per form let a clean form's blocker override a dirty one and lose its changes.
//
// - Forms register in mount order (Map insertion order). The first registered form (the leader)
//   renders the single guard that owns `useBlocker`.
// - The guard blocks while ANY registered form is dirty and has not allowed navigation.
// - While blocked, the first dirty form shows its confirmation; the others stay unchanged.
export function createUnsavedRegistry() {
  const entries = new Map()
  const listeners = new Set()
  let blocked = null
  let version = 0
  const emit = () => {
    version += 1
    for (const listener of listeners) listener()
  }
  const blocking = entry => Boolean(entry.dirty) && !entry.allow?.current

  return {
    subscribe(listener) {
      listeners.add(listener)
      return () => listeners.delete(listener)
    },
    getVersion: () => version,
    set(id, { dirty, allow }) {
      const previous = entries.get(id)
      if (previous && previous.dirty === dirty && previous.allow === allow) return
      entries.set(id, { dirty, allow })
      emit()
    },
    remove(id) {
      if (entries.delete(id)) emit()
    },
    leaderId: () => entries.keys().next().value ?? null,
    isBlocking: () => [...entries.values()].some(blocking),
    firstBlockingId() {
      for (const [id, entry] of entries) if (blocking(entry)) return id
      return null
    },
    getBlocked: () => blocked,
    setBlocked(next) {
      if (next === blocked) return
      blocked = next
      emit()
    },
  }
}
