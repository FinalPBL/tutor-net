import { useEffect, useRef, useState } from 'react'
import { Link } from 'react-router-dom'
import { requestPasswordReset } from '@/entities/session'
import { TextField } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'
import { getPasswordResetRequestErrorMessage, getRetryAfterSeconds, isRateLimited } from '@/shared/api'

// Same cooldown as the Identity per-account resend window (60 s).
const RESEND_COOLDOWN_SECONDS = 60
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export function ForgotPasswordForm() {
  const [email, setEmail] = useState('')
  const [inputError, setInputError] = useState('')
  const [sent, setSent] = useState(false)
  const [pending, setPending] = useState(false)
  const [sendError, setSendError] = useState(null)
  const [cooldown, setCooldown] = useState(0)
  const inFlight = useRef(false)

  useEffect(() => {
    if (cooldown <= 0) return undefined
    const timer = setInterval(() => setCooldown(c => Math.max(0, c - 1)), 1000)
    return () => clearInterval(timer)
  }, [cooldown])

  async function submit(event) {
    event.preventDefault()
    if (inFlight.current || cooldown > 0) return
    const address = email.trim()
    if (!EMAIL_PATTERN.test(address)) {
      setInputError('Enter a valid email address.')
      return
    }
    setInputError('')
    setSendError(null)
    inFlight.current = true
    setPending(true)
    try {
      await requestPasswordReset(address)
      // 202 is the same for every email; the UI never branches on it.
      setSent(true)
      setCooldown(RESEND_COOLDOWN_SECONDS)
    } catch (error) {
      setSendError(error)
      if (isRateLimited(error)) setCooldown(getRetryAfterSeconds(error) || RESEND_COOLDOWN_SECONDS)
    } finally {
      inFlight.current = false
      setPending(false)
    }
  }

  const buttonLabel = pending
    ? 'Sending...'
    : cooldown > 0
      ? `Send reset link again (${cooldown}s)`
      : sent ? 'Send reset link again' : 'Send reset link'

  return (
    <section className="flex w-full max-w-[440px] flex-col" aria-labelledby="forgot-password-title">
      <p className="mb-2 text-xs text-neutral-500">Forgot password</p>
      <h2 id="forgot-password-title" className="text-3xl font-medium">Reset your password</h2>
      <p className="mb-8 mt-2 text-sm text-neutral-500">
        Enter the email address for your TutorNET account and we will send you a link to set a new password.
      </p>

      <form onSubmit={submit} noValidate aria-busy={pending} className="flex flex-col">
        <fieldset disabled={pending} className="contents">
          <TextField
            id="reset-email"
            label="Email"
            type="email"
            autoComplete="email"
            placeholder="you@example.com"
            value={email}
            error={inputError || undefined}
            onChange={(event) => { setEmail(event.target.value); setInputError('') }}
            required
            className="mb-6"
          />
        </fieldset>

        <div aria-live="polite" role={sendError ? 'alert' : 'status'} className="mb-4">
          {sent && !sendError && (
            <p className="text-sm leading-relaxed text-primary">
              If an account exists for this email, we've sent a password reset link. The link expires in 15 minutes.
              Check your Inbox and Spam/Junk folders. If you signed up with Google, sign in with Google instead.
            </p>
          )}
          {sendError && <p className="text-sm text-red-600">{getPasswordResetRequestErrorMessage(sendError)}</p>}
        </div>

        <button
          type="submit"
          disabled={pending || cooldown > 0}
          className={getPillButtonClassName({ variant: 'solid', className: 'h-12' })}
        >
          {buttonLabel}
        </button>
      </form>

      <Link to={ROUTES.login} className="mt-6 self-center text-sm font-medium text-primary hover:underline focus-visible:outline-primary">
        Back to Login
      </Link>
    </section>
  )
}
