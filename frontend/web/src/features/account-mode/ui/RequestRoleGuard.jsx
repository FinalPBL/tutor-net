import { Navigate } from 'react-router-dom'
import { useAccountMode } from '../model/accountMode'
import { ROLES } from '@/shared/constants'
import { ROUTES } from '@/shared/config'

export function RequestRoleGuard({ role, children }) {
  const account = useAccountMode()
  if (account.mode !== role) return <Navigate replace to={account.mode === ROLES.TUTOR ? ROUTES.findRequests : ROUTES.myRequests} />
  return children
}
