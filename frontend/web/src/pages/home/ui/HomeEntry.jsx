import { Navigate } from 'react-router-dom'
import { isLoggedIn } from '@/entities/session'
import { useMockOnboarding, ONBOARDING_STATUS as STATUS } from '@/entities/onboarding'
import { ROUTES } from '@/shared/config'
import { HomePage } from './HomePage'

export function HomeEntry() {
  const preview = useMockOnboarding()
  if (isLoggedIn()) return <HomePage />
  if (preview?.status === STATUS.EMAIL_VERIFIED) return <HomePage previewRole={preview.role} />
  if (preview?.status === STATUS.REGISTERED_UNVERIFIED) return <Navigate to={ROUTES.verify} replace />
  return <Navigate to={ROUTES.login} replace />
}
