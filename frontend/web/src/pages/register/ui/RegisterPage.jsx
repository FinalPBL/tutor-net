// src/pages/register/ui/RegisterPage.jsx

import logo from '@/shared/assets/logo.png'
import { useNavigate } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { registerMockAccount } from '@/entities/onboarding'
import { RegisterForm } from '@/features/auth-register'

export function RegisterPage() {
  const navigate = useNavigate()

  return (
    <div className="grid min-h-screen gap-4 p-3 lg:grid-cols-[minmax(360px,1fr)_2fr] lg:p-5">
      <aside className="relative hidden flex-col justify-between overflow-hidden rounded-2xl bg-primary p-10 text-white lg:flex">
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
            Connect with the right tutor, right when you need them.
          </h1>

          <p className="max-w-sm text-base leading-relaxed opacity-90">
            Thousands of verified tutors are ready to support your learning journey.
          </p>
        </div>

        <ul className="relative max-w-sm list-disc space-y-2 pl-5 text-sm leading-relaxed">
          <li>Tutors verified for certificates and education</li>
          <li>Transparent pricing, by the hour or by session</li>
          <li>Find tutors teaching in your area</li>
        </ul>
      </aside>

      <main className="flex flex-col items-center justify-center gap-8 rounded-2xl border border-neutral-200 bg-white px-5 py-10 lg:p-10">
        <div className="flex items-center gap-2.5 text-lg font-medium text-primary lg:hidden">
          <img
            src={logo}
            alt="TutorNET"
            className="size-9 rounded-lg bg-white p-1"
          />
          TutorNET
        </div>

        <RegisterForm onSuccess={({ email }) => {
          registerMockAccount(email)
          navigate(ROUTES.verify, { state: { email } })
        }} />
      </main>
    </div>
  )
}