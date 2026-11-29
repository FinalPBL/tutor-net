import logo from '@/shared/assets/logo.png'
import { ForgotPasswordForm } from '@/features/auth-password-reset'

export function ForgotPasswordPage() {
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
            Lost your password? It happens.
          </h1>
          <p className="max-w-sm text-base leading-relaxed opacity-90">
            We will email you a secure link. It works once and expires after 15 minutes.
          </p>
        </div>

        <div className="relative max-w-sm text-sm leading-relaxed opacity-90">
          Didn't get the email? Check your Spam/Junk folder, then try again in a minute.
        </div>
      </aside>

      <main className="flex flex-col items-center justify-center gap-8 rounded-2xl border border-neutral-200 bg-white px-5 py-10 lg:p-10">
        <div className="flex items-center gap-2.5 text-lg font-medium text-primary lg:hidden">
          <img src={logo} alt="TutorNET" className="size-9 rounded-lg bg-white p-1" />
          TutorNET
        </div>

        <ForgotPasswordForm />
      </main>
    </div>
  )
}
