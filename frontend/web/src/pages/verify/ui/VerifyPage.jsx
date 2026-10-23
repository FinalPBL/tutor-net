import { ROLES } from '@/shared/constants'
import logo from '@/shared/assets/logo.png'
import { useLocation, useNavigate } from 'react-router-dom'
import { VerifyOtpForm } from '@/features/auth-verify'
import { ROUTES } from '@/shared/config'

export function VerifyPage() {
  const navigate = useNavigate()
  const location = useLocation()

  const role = location.state?.role

  function handleVerifySuccess() {
    if (role === ROLES.TUTOR) {
      navigate(ROUTES.tutorProfile)
      return
    }

    if (role === ROLES.LEARNER) {
      navigate(ROUTES.learnerProfile)
      return
    }

    navigate(ROUTES.register)
  }

  return (
    <div className="grid min-h-screen gap-4 p-3 md:grid-cols-[minmax(360px,1fr)_2fr] md:p-5">
      <aside
        className="relative hidden flex-col justify-between overflow-hidden
                   rounded-2xl bg-primary p-10 text-white md:flex"
      >
        <div className="absolute -bottom-24 -right-24 size-80 rounded-full bg-primary-dark" />

        <div className="relative flex items-center gap-3 text-lg font-medium">
          <img
            src={logo}
            alt="TutorNET"
            className="size-9 rounded-lg bg-white p-1"
          />
          TutorNET
        </div>

        <div className="relative">
          <h1 className="mb-4 max-w-sm text-4xl font-semibold leading-tight">
            One quick step to keep your account secure.
          </h1>

          <p className="max-w-sm text-base leading-relaxed opacity-90">
            Verify your contact information so we know it's really you.
          </p>
        </div>

        <div className="relative max-w-sm text-sm leading-relaxed opacity-90">
          Your verification code expires shortly for your security.
        </div>
      </aside>

      <main
        className="flex flex-col items-center justify-center gap-8
                   rounded-2xl border border-neutral-200 bg-white
                   px-5 py-10 md:p-10"
      >
        <div className="flex items-center gap-2.5 text-lg font-medium text-primary md:hidden">
          <img
            src={logo}
            alt="TutorNET"
            className="size-9 rounded-lg bg-white p-1"
          />
          TutorNET
        </div>

        <VerifyOtpForm
  onSuccess={handleVerifySuccess}
/>
      </main>
    </div>
  )
}