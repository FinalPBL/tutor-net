import { useEffect, useRef, useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { requestVerification } from '@/entities/session'
import { EmailIcon, TextField } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'
import { getResendErrorMessage, getRetryAfterSeconds, isRateLimited } from '@/shared/api'

const RESEND_COOLDOWN_SECONDS = 60
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export function CheckEmail({ initialEmail = '' }) {
  const [enteredEmail, setEnteredEmail] = useState('')
  const [inputError, setInputError] = useState('')
  const [cooldown, setCooldown] = useState(0)
  const sending = useRef(false)
  const email = (initialEmail || enteredEmail).trim()

  useEffect(() => {
    if (cooldown <= 0) return
    const timer = setInterval(() => {
      setCooldown(c => Math.max(0, c - 1))
    }, 1000)
    return () => clearInterval(timer)
  }, [cooldown])

  const request = useMutation({
    // Always the real Identity resend; a failure is shown as-is, never turned into success.
    mutationFn: target => requestVerification(target),
    retry: false,
    onSuccess: () => setCooldown(RESEND_COOLDOWN_SECONDS),
    onError: error => {
      if (isRateLimited(error)) setCooldown(getRetryAfterSeconds(error) || RESEND_COOLDOWN_SECONDS)
    },
  })

  async function submit(event) {
    event.preventDefault()
    if (sending.current || request.isPending || cooldown > 0) return
    if (!EMAIL_PATTERN.test(email)) {
      setInputError('Enter the email address you registered with.')
      return
    }
    setInputError('')
    sending.current = true
    try {
      await request.mutateAsync(email)
    } catch {
      /* The mutation exposes the failure below. */
    } finally {
      sending.current = false
    }
  }

  return (
    <section className="flex w-full max-w-[440px] flex-col" aria-labelledby="check-email-title">
      <EmailIcon className="mb-5 size-12 text-primary" />
      <h2 id="check-email-title" className="text-3xl font-medium">Check your email</h2>
      <p className="mb-3 mt-2 text-sm leading-relaxed text-neutral-600">
        {initialEmail ? "Check your email for the next step to finish registration." : 'Enter your email address to receive a new verification link.'}
      </p>
      {initialEmail && <p className="mb-3 break-all font-medium text-primary">{initialEmail}</p>}
      <p className="mb-5 text-sm leading-relaxed text-neutral-600">Check your Inbox and Spam/Junk folders. Follow the link in the latest email. If you registered this address before, use the password-reset link to choose your password.</p>
      <form onSubmit={submit} className="flex flex-col gap-4" aria-busy={request.isPending} noValidate>
        {!initialEmail && (
          <TextField id="verification-email" label="Email" type="email" autoComplete="email"
            placeholder="you@example.com" value={enteredEmail} error={inputError || undefined}
            onChange={event => { setEnteredEmail(event.target.value); setInputError('') }} required />
        )}
        <div aria-live="polite" role={request.error ? 'alert' : 'status'}>
          {request.isPending && <p className="text-sm text-neutral-600">Sending verification email...</p>}
          {request.isSuccess && <p className="text-sm text-primary">If this email belongs to an unverified account, a new verification email is on its way. Check your Inbox and Spam/Junk folders.</p>}
          {request.error && <p className="text-sm text-red-600">{getResendErrorMessage(request.error)}</p>}
        </div>
        <button type="submit" disabled={request.isPending || cooldown > 0}
          className={getPillButtonClassName({ variant: 'solid', className: 'h-12' })}>
          {request.isPending ? 'Sending...' : cooldown > 0 ? `Resend Verification Email (${cooldown}s)` : 'Resend Verification Email'}
        </button>
      </form>
      <Link to={ROUTES.login} className="mt-6 self-center text-sm font-medium text-primary hover:underline focus-visible:outline-primary">Back to Login</Link>
    </section>
  )
}
