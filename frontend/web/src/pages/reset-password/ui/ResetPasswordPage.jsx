import { useEffect, useState } from 'react'
import { useLocation, useNavigate } from 'react-router-dom'
import logo from '@/shared/assets/logo.png'
import { ROUTES } from '@/shared/config'
import { ResetPasswordForm, readResetToken, clearTokenFragment } from '@/features/auth-password-reset'

export function ResetPasswordPage() {
  const location = useLocation()
  const navigate = useNavigate()
  // Captured once per mount from the fragment. The lazy initializer runs before any effect,
  // so Strict Mode's double render still sees the token.
  const [token] = useState(() => readResetToken(location.hash))

  // Remove the token from the address bar once it is held in memory (never in storage).
  useEffect(() => {
    clearTokenFragment()
  }, [])

  return (
    <div className="grid min-h-screen gap-4 p-3 lg:grid-cols-[minmax(360px,1fr)_2fr] lg:p-5">
      <aside className="relative hidden flex-col justify-between overflow-hidden rounded-2xl bg-primary p-10 text-white lg:flex">
        <div className="absolute -bottom-24 -right-24 size-80 rounded-full bg-primary-dark" />

        <div className="relative flex items-center gap-3 text-lg font-medium">
          <img src={logo} alt="TutorNET" className="size-9 rounded-lg bg-white p-1" />
          TutorNET
        </div>

        <div className="relative">
          <h1 className="mb-4 max-w-sm text-4xl font-semibold leading-tight">
            Set a new password for your account.
          </h1>
          <p className="max-w-sm text-base leading-relaxed opacity-90">
            After you save it, sign in again with the new password.
          </p>
        </div>

        <div className="relative max-w-sm text-sm leading-relaxed opacity-90">
          Your old password stops working as soon as the reset is saved.
        </div>
      </aside>

      <main className="flex flex-col items-center justify-center gap-8 rounded-2xl border border-neutral-200 bg-white px-5 py-10 lg:p-10">
        <div className="flex items-center gap-2.5 text-lg font-medium text-primary lg:hidden">
          <img src={logo} alt="TutorNET" className="size-9 rounded-lg bg-white p-1" />
          TutorNET
        </div>

        <ResetPasswordForm
          token={token}
          onSuccess={() => navigate(ROUTES.login, { replace: true, state: { passwordReset: true } })}
        />
      </main>
    </div>
  )
}
