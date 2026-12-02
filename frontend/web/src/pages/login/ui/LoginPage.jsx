import logo from '@/shared/assets/logo.png'
import { useLocation, useNavigate, useSearchParams } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { SESSION_ENDED_PARAM } from '@/shared/api'
import { LoginForm } from '@/features/auth-login'
import { isAdminSession } from '@/entities/session'

export function LoginPage() {
  const navigate = useNavigate()
  const location = useLocation()
  // Set by the reset page after a successful reset; the user signs in again (no auto-login).
  const passwordReset = location.state?.passwordReset === true
  // Set by the API client when the session could not be renewed (expired, or ended by Identity:
  // sign-out elsewhere, password change, role change, admin action).
  const [params] = useSearchParams()
  const sessionEnded = !passwordReset && params.get(SESSION_ENDED_PARAM) === 'ended'

  return (
    <div className="grid min-h-screen gap-4 p-3 lg:grid-cols-[minmax(360px,1fr)_2fr] lg:p-5">
      <aside className="relative hidden flex-col justify-between overflow-hidden rounded-2xl
                        bg-primary p-10 text-white lg:flex">
        <div className="absolute -bottom-24 -right-24 size-80 rounded-full bg-primary-dark" />

        <div className="relative flex items-center gap-3 text-lg font-medium">
  <img src={logo} alt="TutorNET" className="size-9 rounded-lg bg-white p-1" />
  TutorNET
</div>

        <div className="relative">
          <h1 className="mb-4 text-4xl font-semibold leading-tight">Welcome back</h1>
          <p className="max-w-sm text-base leading-relaxed opacity-90">
            Pick up right where you left off — new tutor requests and applications are waiting.
          </p>
        </div>

        <figure className="relative max-w-sm text-sm leading-relaxed">
          <blockquote className="mb-3">
            "I found a Grade 9 Math tutor within a day of posting. The whole process felt safe and transparent."
          </blockquote>
          <figcaption className="opacity-80">— Mai Tran, Parent · Da Nang</figcaption>
        </figure>
      </aside>

      <main className="flex flex-col items-center justify-center gap-8 rounded-2xl border border-neutral-200
                       bg-white px-5 py-10 lg:p-10">
        <div className="flex items-center gap-2.5 text-lg font-medium text-primary lg:hidden">
  <img src={logo} alt="TutorNET" className="size-9" />
  TutorNET
</div>
        {passwordReset && (
          <p role="status" className="w-full max-w-[400px] rounded-lg bg-primary/10 px-4 py-3 text-sm text-primary">
            Your password has been updated. Sign in with your new password.
          </p>
        )}
        {sessionEnded && (
          <div role="alert" className="w-full max-w-[400px] rounded-lg border border-amber-200 bg-amber-50 px-4 py-3 text-sm leading-relaxed text-amber-900">
            <p className="font-semibold">Your session has ended</p>
            <p className="mt-1">You were signed out because your session expired or was ended — for example after signing out on another device, changing your password, or a change to your account roles. Sign in again to continue.</p>
          </div>
        )}
        <LoginForm onSuccess={() => navigate(isAdminSession() ? ROUTES.admin.root : ROUTES.home)} />
      </main>
    </div>
  )
}