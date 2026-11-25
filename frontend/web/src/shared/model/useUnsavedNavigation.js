import { useEffect } from 'react'
import { useBlocker } from 'react-router-dom'

export function useUnsavedNavigation(dirty, allowNavigation) {
  const blocker = useBlocker(() => dirty && !allowNavigation?.current)
  useEffect(() => {
    if (!dirty) return
    const warn = event => { event.preventDefault(); event.returnValue = '' }
    window.addEventListener('beforeunload', warn)
    return () => window.removeEventListener('beforeunload', warn)
  }, [dirty])
  return blocker
}
