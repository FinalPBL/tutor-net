import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { confirmPasswordReset } from '@/entities/session'
import { TextField, EmailIcon } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'
import { getPasswordResetConfirmMessage, getPasswordResetConfirmStatus, getRetryAfterSeconds } from '@/shared/api'
import { checkNewPassword, getPasswordErrorMessage } from '@/features/auth-register/model/passwordPolicy'

const FALLBACK_RETRY_SECONDS = 60

// token: the value captured from the URL fragment at mount (null when missing or malformed).
// With no usable token the form is never shown and no request is sent.
export function ResetPasswordForm({ token, onSuccess }) {
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [submitError, setSubmitError] = useState('')
  const [phase, setPhase] = useState(token ? 'form' : 'missing')
  const [pending, setPending] = useState(false)
  const [failure, setFailure] = useState(null)
  const [cooldown, setCooldown] = useState(0)
  const inFlight = useRef(false)

  useEffect(() => {
    if (cooldown <= 0) return undefined
    const timer = setInterval(() => setCooldown(c => Math.max(0, c - 1)), 1000)
    return () => clearInterval(timer)
  }, [cooldown])

  const confirmError = confirmPassword && password !== confirmPassword ? 'Passwords do not match' : ''

  async function submit(event) {
    event.preventDefault()
    if (inFlight.current || cooldown > 0 || phase !== 'form') return
    setSubmitError('')
    setFailure(null)

    // Same policy as Identity (NFC, code points, UTF-8 bytes, controls, surrogates). The
    // password itself is sent unchanged.
    const passwordCode = checkNewPassword(password)
    if (passwordCode) {
      setSubmitError(getPasswordErrorMessage(passwordCode))
      return
    }
    if (password !== confirmPassword) {
      setSubmitError('Passwords do not match')
      return
    }

    inFlight.current = true
    setPending(true)
    try {
      await confirmPasswordReset({ token, password })
      // Not signed in automatically: the user logs in with the new password.
      onSuccess?.()
    } catch (error) {
      const status = getPasswordResetConfirmStatus(error)
      if (status === 'invalid') setPhase('invalid')
      setFailure({ status, message: getPasswordResetConfirmMessage(error, status) })
      if (status === 'rate-limited') setCooldown(getRetryAfterSeconds(error) || FALLBACK_RETRY_SECONDS)
    } finally {
      inFlight.current = false
      setPending(false)
    }
  }

  if (phase !== 'form') {
    const missing = phase === 'missing'
    return (
      <section className="flex w-full max-w-[440px] flex-col items-start" aria-labelledby="reset-link-title">
        <EmailIcon className="mb-5 size-12 text-primary" />
        <h2 id="reset-link-title" className="text-3xl font-medium">
          {missing ? 'Open the link from your email' : 'This reset link can no longer be used'}
        </h2>
        <p className="mb-6 mt-3 text-sm leading-relaxed text-neutral-600">
          {missing
            ? 'This page needs the full link from your password reset email. Copy the whole link, or request a new one.'
            : 'This reset link is invalid, has expired or has already been used. Request a new reset link to continue.'}
        </p>
        <Link to={ROUTES.forgotPassword}
          className={getPillButtonClassName({ variant: 'solid', className: 'flex h-12 w-full items-center justify-center' })}>
          Request a new reset link
        </Link>
        <Link to={ROUTES.login} className="mt-6 self-center text-sm font-medium text-primary hover:underline focus-visible:outline-primary">
          Back to Login
        </Link>
      </section>
    )
  }

  const buttonLabel = pending
    ? 'Saving...'
    : cooldown > 0 ? `Try again in ${cooldown}s` : 'Reset password'

  return (
    <form onSubmit={submit} noValidate aria-busy={pending} className="flex w-full max-w-[440px] flex-col">
      <p className="mb-2 text-xs text-neutral-500">Reset password</p>
      <h2 className="text-3xl font-medium">Choose a new password</h2>
      <p className="mb-8 mt-2 text-sm text-neutral-500">
        Your new password replaces the old one, and every device you were signed in on will be signed out.
      </p>

      <fieldset disabled={pending} className="contents">
        <TextField
          id="password"
          label="New password"
          type="password"
          autoComplete="new-password"
          placeholder="At least 15 characters"
          hint="At least 15 characters, up to 72 bytes. Spaces and accented letters are allowed."
          value={password}
          onChange={(e) => { setPassword(e.target.value); setSubmitError('') }}
          required
          className="mb-4"
        />

        <TextField
          id="confirmPassword"
          label="Confirm new password"
          type="password"
          autoComplete="new-password"
          placeholder="Re-enter your new password"
          value={confirmPassword}
          onChange={(e) => { setConfirmPassword(e.target.value); setSubmitError('') }}
          error={confirmError}
          required
          className="mb-6"
        />
      </fieldset>

      <div aria-live="polite" role={failure || submitError ? 'alert' : undefined} className="mb-4">
        {(submitError || failure) && (
          <p className="text-sm text-red-600">{submitError || failure.message}</p>
        )}
      </div>

      <button
        type="submit"
        disabled={pending || cooldown > 0}
        className={getPillButtonClassName({ variant: 'solid', className: 'h-12' })}
      >
        {buttonLabel}
      </button>

      <Link to={ROUTES.login} className="mt-6 self-center text-sm font-medium text-primary hover:underline focus-visible:outline-primary">
        Back to Login
      </Link>
    </form>
  )
}
