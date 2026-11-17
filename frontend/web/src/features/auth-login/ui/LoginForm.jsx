import { useState } from 'react'
import { Link } from 'react-router-dom'
import { useMutation } from '@tanstack/react-query'
import { login } from '@/entities/session'
import { GoogleIcon, EyeIcon } from '@/shared/ui'
import { ROUTES } from '@/shared/config'
import { mockLogin } from '@/features/auth-login/model/mockLogin'

const loginFn = import.meta.env.DEV ? mockLogin : login

const inputBase =
  'h-11 w-full rounded-lg border bg-field px-3.5 text-base placeholder:text-neutral-400 ' +
  'focus:bg-white focus:outline-2 focus:-outline-offset-1'

export function LoginForm({ onSuccess }) {
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [remember, setRemember] = useState(false)
  const [showPassword, setShowPassword] = useState(false)

  const { mutate, isPending, error } = useMutation({
    mutationFn: loginFn,
    onSuccess,
  })

  const inputClass =
    inputBase +
    (error
      ? ' border-red-500 focus:outline-red-500'
      : ' border-neutral-300 focus:outline-primary')

  function handleSubmit(e) {
    e.preventDefault()
    mutate({ identifier, password })
  }

  return (
    <form onSubmit={handleSubmit} className="flex w-full max-w-[400px] flex-col">
      <h2 className="text-3xl font-medium">Log in to TutorNET</h2>
      <p className="mb-8 mt-2 text-sm text-neutral-500">Enter your details to continue</p>

      <label htmlFor="identifier" className="mb-2 text-sm font-medium">
        Email or phone number
      </label>
      <input id="identifier" className={inputClass + ' mb-4'} placeholder="you@example.com"
        value={identifier} onChange={(e) => setIdentifier(e.target.value)} required />

      <label htmlFor="password" className="mb-2 text-sm font-medium">Password</label>
      <div className="relative mb-4">
        <input id="password" type={showPassword ? 'text' : 'password'}
          className={inputClass + ' pr-11'}
          value={password} onChange={(e) => setPassword(e.target.value)} required />
        <button type="button"
          onClick={() => setShowPassword((v) => !v)}
          aria-label={showPassword ? 'Hide password' : 'Show password'}
          className="absolute right-0 top-0 grid h-11 w-11 cursor-pointer place-items-center
                     text-neutral-500 hover:text-neutral-800">
          <EyeIcon off={showPassword} />
        </button>
      </div>

      <div className="mb-6 flex items-center justify-between text-sm">
        <label className="flex cursor-pointer items-center gap-2">
          <input type="checkbox" checked={remember}
            onChange={(e) => setRemember(e.target.checked)}
            className="size-4 accent-primary" />
          Remember me
        </label>
        <Link to={ROUTES.forgotPassword} className="text-primary hover:underline">
          Forgot password?
        </Link>
      </div>

      {error && (
        <p className="mb-4 text-sm text-red-600">Incorrect email/phone or password</p>
      )}

      <button type="submit" disabled={isPending}
        className="h-12 cursor-pointer rounded-full bg-primary text-base font-medium text-white
                   hover:bg-primary-dark disabled:cursor-not-allowed disabled:opacity-60">
        {isPending ? 'Logging in...' : 'Log in'}
      </button>

      <div className="my-6 flex items-center gap-4 text-sm text-neutral-500
                      before:h-px before:flex-1 before:bg-neutral-200
                      after:h-px after:flex-1 after:bg-neutral-200">
        or
      </div>

      <button type="button"
        className="flex h-11 w-full cursor-pointer items-center justify-center gap-2.5
                   rounded-full border border-neutral-200 bg-white text-sm hover:bg-neutral-50">
        <GoogleIcon /> Continue with Google
      </button>

      <p className="mt-8 text-center text-sm text-neutral-500">
        Don't have an account?{' '}
        <Link to={ROUTES.register} className="font-medium text-primary hover:underline">Sign up</Link>
      </p>

      {import.meta.env.DEV && (
        <div className="mt-6 rounded-lg border border-dashed border-neutral-300 bg-neutral-50 px-4 py-3 text-xs text-neutral-500">
          <p className="mb-1 font-semibold text-neutral-700">Dev — Mock credentials</p>
          <p>Learner: <code className="font-mono">learner@tutornet.demo</code></p>
          <p>Tutor: <code className="font-mono">tutor@tutornet.demo</code></p>
          <p>Password: <code className="font-mono">Demo@123456</code></p>
        </div>
      )}
    </form>
  )
}