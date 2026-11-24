import { Navigate } from 'react-router-dom'
import { isLoggedIn } from '@/entities/session'
import { ROUTES } from '@/shared/config'
import { HomePage } from './HomePage'

export function HomeEntry() {
  if (isLoggedIn()) return <HomePage />
  return <Navigate to={ROUTES.login} replace />
}
