import { useMutation } from '@tanstack/react-query'
import { register } from '@/entities/session'
import { useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { TextField } from '@/shared/ui'
import { GoogleIcon } from '@/shared/ui/icons/GoogleIcon'
import { ROUTES } from '@/shared/config'
import { getRegisterErrorMessage } from '@/shared/api'
import { checkNewPassword, getPasswordErrorMessage } from '@/features/auth-register/model/passwordPolicy'

export function RegisterForm({ onSuccess }) {
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [acknowledgedDraftLegalNotice, setAcknowledgedDraftLegalNotice] = useState(false)
  const [submitError, setSubmitError] = useState('')
  const submitting = useRef(false)

  const registration = useMutation({
    mutationFn: register,
    retry: false,
    onSuccess: (_, variables) => onSuccess?.({ email: variables.email }),
  })

  const confirmPasswordError =
    confirmPassword && password !== confirmPassword
      ? 'Passwords do not match'
      : ''

  async function handleSubmit(e) {
    e.preventDefault()
    if (submitting.current) return
    setSubmitError('')

    // Mirrors Identity PasswordPolicy (NFC, code points, UTF-8 bytes, controls, surrogates).
    // The password itself is sent unchanged.
    const passwordError = checkNewPassword(password)
    if (passwordError) {
      setSubmitError(getPasswordErrorMessage(passwordError))
      return
    }

    if (password !== confirmPassword) {
      setSubmitError('Passwords do not match')
      return
    }

    if (!acknowledgedDraftLegalNotice) {
      setSubmitError(
        'Please acknowledge that the Terms of Service and Privacy Policy are draft pages.'
      )
      return
    }

    submitting.current = true
    try {
      await registration.mutateAsync({ email: identifier.trim(), password })
    } catch {
      /* The mutation exposes the error below. */
    } finally {
      submitting.current = false
    }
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

      <p className="mb-6 mt-2 text-sm text-neutral-500">
        Free, and it only takes a minute
      </p>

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
          placeholder="At least 15 characters"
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
            checked={acknowledgedDraftLegalNotice}
            onChange={(e) => setAcknowledgedDraftLegalNotice(e.target.checked)}
            className="mt-0.5 size-4 accent-primary"
          />

          <span>
            I understand these are draft pages, not final legal terms. Read the{' '}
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
            </Link>.
          </span>
        </label>

      </fieldset>

      {(submitError || registration.error) && (
        <p role="alert" className="mb-4 text-sm text-red-600">
          {submitError || getRegisterErrorMessage(registration.error)}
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
