import { useMutation } from '@tanstack/react-query'
import { mockRegister } from '@/features/auth-register/model/mockRegister'
import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { TextField } from '@/shared/ui'
import { GoogleIcon } from '@/shared/ui/icons/GoogleIcon'
import { ROUTES } from '@/shared/config'

export function RegisterForm({ onSuccess }) {
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [acceptedTerms, setAcceptedTerms] = useState(false)
  const [submitError, setSubmitError] = useState('')
  const submitting = useRef(false)

  const registration = useMutation({
    mutationFn: mockRegister,
    retry: false,
    onSuccess: (_, { email }) => onSuccess?.({ email }),
  })

  const confirmPasswordError =
    confirmPassword && password !== confirmPassword
      ? 'Passwords do not match'
      : ''

  async function handleSubmit(e) {
    e.preventDefault()
    if (submitting.current) return
    setSubmitError('')

    if (password.length < 8) {
      setSubmitError('Password must contain at least 8 characters')
      return
    }

    if (password !== confirmPassword) {
      setSubmitError('Passwords do not match')
      return
    }

    if (!acceptedTerms) {
      setSubmitError(
        'Please accept the Terms of Service and Privacy Policy'
      )
      return
    }

    submitting.current = true
    try { await registration.mutateAsync({ email: identifier.trim() }) }
    catch { /* The mutation exposes the preview error below. */ }
    finally { submitting.current = false }
    
  }

  return (
    <form
      onSubmit={handleSubmit}
      aria-busy={registration.isPending}
      className="flex w-full max-w-[440px] flex-col"
    >
      <p className="mb-2 text-xs text-neutral-500">
        {registration.isPending ? 'Creating account...' : 'Create account'}
      </p>

      <h2 className="text-3xl font-medium">
        Create your TutorNET account
      </h2>

      <p className="mb-2 mt-2 text-sm text-neutral-500">
        Free, and it only takes a minute
      </p>
      <p className="mb-6 text-xs text-neutral-500">UI preview: no account is created and no email is sent.</p>

      <fieldset disabled={registration.isPending} className="contents">
        <TextField
          id="identifier"
          label="Email"
          type="email"
          autoComplete="email"
          placeholder="you@example.com"
          hint="Use your email address to verify your account"
          value={identifier}
          onChange={(e) => setIdentifier(e.target.value)}
          required
          className="mb-4"
        />

        <TextField
          id="password"
          label="Password"
          type="password"
          placeholder="At least 8 characters"
          value={password}
          onChange={(e) => setPassword(e.target.value)}
          required
          className="mb-4"
        />

        <TextField
          id="confirmPassword"
          label="Confirm password"
          type="password"
          placeholder="Re-enter your password"
          value={confirmPassword}
          onChange={(e) => setConfirmPassword(e.target.value)}
          error={confirmPasswordError}
          required
          className="mb-4"
        />

        <label
          className="mb-5 flex cursor-pointer items-start gap-2
                     text-xs text-neutral-600"
        >
          <input
            type="checkbox"
            checked={acceptedTerms}
            onChange={(e) => setAcceptedTerms(e.target.checked)}
            className="mt-0.5 size-4 accent-primary"
          />

          <span>
            I agree to TutorNET's{' '}
            <Link
              to={ROUTES.terms}
              className="font-medium text-primary hover:underline"
            >
              Terms of Service
            </Link>{' '}
            and{' '}
            <Link
              to={ROUTES.privacy}
              className="font-medium text-primary hover:underline"
            >
              Privacy Policy
            </Link>
          </span>
        </label>

      </fieldset>

      {(submitError || registration.error) && (
        <p role="alert" className="mb-4 text-sm text-red-600">
          {submitError || 'Unable to create your preview account. Please try again.'}
        </p>
      )}

      <button
        type="submit"
        disabled={registration.isPending}
        className="h-12 cursor-pointer rounded-full bg-primary
                   text-sm font-medium text-white transition
                   hover:bg-primary-dark disabled:opacity-60"
      >
        {registration.isPending ? 'Creating account...' : 'Create account'}
      </button>

      <div
        className="my-6 flex items-center gap-4 text-sm text-neutral-500
                   before:h-px before:flex-1 before:bg-neutral-200
                   after:h-px after:flex-1 after:bg-neutral-200"
      >
        or
      </div>

      <div className="mb-6">
        <button
          type="button"
          className="flex h-11 w-full cursor-pointer items-center justify-center gap-2.5
                     rounded-full border border-neutral-200 bg-white text-sm
                     hover:bg-neutral-50"
        >
          <GoogleIcon />
          Continue with Google
        </button>
      </div>

      <p className="mt-6 text-center text-sm text-neutral-500">
        Already have an account?{' '}
        <Link
          to={ROUTES.login}
          className="font-medium text-primary hover:underline"
        >
          Log in
        </Link>
      </p>
    </form>
  )
}