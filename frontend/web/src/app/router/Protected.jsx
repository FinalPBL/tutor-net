import { Navigate } from 'react-router-dom'
import { isAdminSession, isLoggedIn } from '@/entities/session'
import { ROUTES } from '@/shared/config'

// Learner/Tutor workspace. An ADMIN session (ADMIN in the token, even with LEARNER or TUTOR too)
// uses the admin workspace only, so every learner/tutor route sends it to /admin.
export function UserWorkspace({ children }) {
  return isLoggedIn() && isAdminSession() ? <Navigate to={ROUTES.admin.root} replace /> : children
}

export function Protected({ children }) {
  if (!isLoggedIn()) return <Navigate to={ROUTES.login} replace />
  return <UserWorkspace>{children}</UserWorkspace>
}
