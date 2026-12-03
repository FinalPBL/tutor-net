import { useState } from 'react'
import { useLocation } from 'react-router-dom'

// Workspace links open the existing guarded Profile forms, without adding routes.
export function useProfileWorkspaceState() {
  const { state } = useLocation()
  const [editing, setEditing] = useState(() => state?.profileAction === 'edit')
  const [security, setSecurity] = useState(() => state?.profileAction === 'settings' ? 'Account Settings' : '')
  return { editing, setEditing, security, setSecurity }
}
