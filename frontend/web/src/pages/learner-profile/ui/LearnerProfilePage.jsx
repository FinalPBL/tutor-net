import { Navigate } from 'react-router-dom'
import { ROUTES } from '@/shared/config'

// Former registration step whose form saved nothing. The Learner Profile is now edited
// against the Profile Service on the (signed-in) learner completion page.
export function LearnerProfilePage() {
  return <Navigate to={ROUTES.learnerCompletion} replace />
}
