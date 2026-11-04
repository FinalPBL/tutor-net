import { useMockOnboarding } from '@/entities/onboarding'
import logo from '@/shared/assets/logo.png'
import { useLocation } from 'react-router-dom'
import { CheckEmail, VerificationResult } from '@/features/auth-verify'

export function VerifyPage({ result = false }) {
  const location = useLocation()
  const onboarding = useMockOnboarding()
  const candidate = onboarding?.email ?? location.state?.email
  const email = typeof candidate === 'string' && /^[^\s@]+@[^\s@]+\.[^\s@]+$/.test(candidate) ? candidate : ''

  return (
    <div className="grid min-h-screen gap-4 p-3 lg:grid-cols-[minmax(360px,1fr)_2fr] lg:p-5">
      <aside
        className="relative hidden flex-col justify-between overflow-hidden
                   rounded-2xl bg-primary p-10 text-white lg:flex"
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
            Verify your email address so we know it's really you.
          </p>
        </div>

        <div className="relative max-w-sm text-sm leading-relaxed opacity-90">
          Use the verification link from your email to continue.
        </div>
      </aside>

      <main
        className="flex flex-col items-center justify-center gap-8
                   rounded-2xl border border-neutral-200 bg-white
                   px-5 py-10 lg:p-10"
      >
        <div className="flex items-center gap-2.5 text-lg font-medium text-primary lg:hidden">
          <img
            src={logo}
            alt="TutorNET"
            className="size-9 rounded-lg bg-white p-1"
          />
          TutorNET
        </div>

        {result ? <VerificationResult key={location.search} /> : <CheckEmail key={email} initialEmail={email} />}
      </main>
    </div>
  )
}