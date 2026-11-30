import { Link, Navigate } from 'react-router-dom'
import { isLoggedIn, useIsAdmin } from '@/entities/session'
import { ROUTES } from '@/shared/config'
import { Card, PillButton } from '@/shared/ui'

// Admin screens open only for a session whose Identity token carries ADMIN. This is a UI gate:
// each admin endpoint is still authorized by its own service, so a hidden screen is never the
// only protection. Guests go to sign-in; learners and tutors get an explicit refusal.
export function AdminGuard({ children }) {
  const admin = useIsAdmin()
  if (!isLoggedIn()) return <Navigate to={ROUTES.login} replace />
  if (!admin) return <main className="flex min-h-screen items-center justify-center bg-stone-100 p-6"><Card className="w-full max-w-md text-center">
    <h1 className="text-2xl font-bold text-stone-900">Admin access required</h1>
    <p className="mt-2 text-sm text-stone-500">Your account does not have the administrator role.</p>
    <Link to={ROUTES.home}><PillButton variant="solid" className="mt-5">Back to Home</PillButton></Link>
  </Card></main>
  return children
}
