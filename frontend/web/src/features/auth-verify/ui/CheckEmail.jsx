import { useEffect, useRef, useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { mockResend, VERIFICATION_SCENARIOS } from '@/features/auth-verify/model/mockVerification'
import { requestVerification } from '@/entities/session'
import { EmailIcon, TextField } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES, isAuthMockEnabled } from '@/shared/config'
import { getResendErrorMessage, getRetryAfterSeconds, isRateLimited } from '@/shared/api'

const RESEND_COOLDOWN_SECONDS = 60
const EMAIL_PATTERN = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

export function CheckEmail({ initialEmail = '' }) {
  const mocksEnabled = isAuthMockEnabled()
  const [outcome, setOutcome] = useState('success')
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
    // Real mode always calls Identity. The mock is used only when auth mocks are explicitly
    // enabled in development, and a real API failure never falls back to mock success.
    mutationFn: target => (mocksEnabled ? mockResend({ outcome }) : requestVerification(target)),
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
        {initialEmail ? "We've sent a verification link to your email address." : 'Enter your email address to receive a new verification link.'}
      </p>
      {initialEmail && <p className="mb-3 break-all font-medium text-primary">{initialEmail}</p>}
      <p className="mb-5 text-sm leading-relaxed text-neutral-600">Check your Inbox and Spam/Junk folders. Open the link to verify your email.</p>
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
      {mocksEnabled && (
        <details className="mt-8 rounded-xl border border-neutral-200 p-4 text-sm">
          <summary className="cursor-pointer rounded font-medium text-neutral-600 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary">Developer Demo Panel</summary>
          <div className="mt-4 flex flex-col gap-4">
            <p className="text-xs leading-relaxed text-neutral-500">UI preview only: no email is sent and no Backend request is made.</p>
            <label className="flex items-center gap-2 text-xs text-neutral-600">
              <input type="checkbox" checked={outcome === 'failed'} disabled={request.isPending}
                className="size-4 accent-primary"
                onChange={event => { setOutcome(event.target.checked ? 'failed' : 'success'); request.reset() }} />
              Simulate resend failure
            </label>
            <nav aria-label="Simulated verification links" className="flex flex-col gap-3">
              {VERIFICATION_SCENARIOS.map(scenario => (
                <Link key={scenario} to={`${ROUTES.verificationResult}?scenario=${scenario}`} state={{ email: initialEmail.trim() }}
                  className="text-primary underline underline-offset-4 focus-visible:outline-2 focus-visible:outline-primary">
                  {{ success: 'Open simulated verification link', expired: 'Simulate expired link', invalid: 'Simulate invalid link', failed: 'Simulate verification failure' }[scenario]}
                </Link>
              ))}
            </nav>
          </div>
        </details>
      )}
    </section>
  )
}
