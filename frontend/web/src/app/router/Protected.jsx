import { Navigate } from 'react-router-dom'
import { isLoggedIn } from '@/entities/session'
import { ROUTES } from '@/shared/config'

export function Protected({ children }) {
  return isLoggedIn() ? children : <Navigate to={ROUTES.login} replace />
}
