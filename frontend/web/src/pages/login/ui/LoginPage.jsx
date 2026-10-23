import logo from '@/shared/assets/logo.png'
import { useNavigate } from 'react-router-dom'
import { ROUTES } from '@/shared/config'
import { LoginForm } from '@/features/auth-login'

export function LoginPage() {
  const navigate = useNavigate()

  return (
    <div className="grid min-h-screen gap-4 p-3 md:grid-cols-[minmax(360px,1fr)_2fr] md:p-5">
      <aside className="relative hidden flex-col justify-between overflow-hidden rounded-2xl
                        bg-primary p-10 text-white md:flex">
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
                       bg-white px-5 py-10 md:p-10">
        <div className="flex items-center gap-2.5 text-lg font-medium text-primary md:hidden">
  <img src="/logo.svg" alt="TutorNET" className="size-9" />
  TutorNET
</div>
        <LoginForm onSuccess={() => navigate(ROUTES.home)} />
      </main>
    </div>
  )
}