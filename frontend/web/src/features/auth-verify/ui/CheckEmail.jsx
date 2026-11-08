import { useRef, useState } from 'react'
import { useMutation } from '@tanstack/react-query'
import { Link } from 'react-router-dom'
import { mockResend, VERIFICATION_SCENARIOS } from '@/features/auth-verify/model/mockVerification'
import { EmailIcon } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'

export function CheckEmail({ initialEmail = '' }) {
  const [outcome, setOutcome] = useState('success')
  const sending = useRef(false)
  const request = useMutation({ mutationFn: mockResend, retry: false })

  async function submit(event) {
    event.preventDefault()
    if (sending.current) return
    sending.current = true
    try { await request.mutateAsync({ outcome }) }
    catch { /* The mutation exposes the mock failure below. */ }
    finally { sending.current = false }
  }

  return (
    <section className="flex w-full max-w-[440px] flex-col" aria-labelledby="check-email-title">
      <EmailIcon className="mb-5 size-12 text-primary" />
      <h2 id="check-email-title" className="text-3xl font-medium">Check your email</h2>
      <p className="mb-3 mt-2 text-sm leading-relaxed text-neutral-600">
        We've sent a verification link to your email address.
      </p>
      {initialEmail && <p className="mb-3 break-all font-medium text-primary">{initialEmail}</p>}
      <p className="mb-5 text-sm leading-relaxed text-neutral-600">Check your Inbox and Spam/Junk folders. Open the link to verify your email.</p>
      <form onSubmit={submit} className="flex flex-col gap-4" aria-busy={request.isPending}>
        <div aria-live="polite" role={request.error ? 'alert' : 'status'}>
          {request.isPending && <p className="text-sm text-neutral-600">Sending verification email...</p>}
          {request.isSuccess && <p className="text-sm text-primary">Verification email resent. Check your Inbox and Spam/Junk folders.</p>}
          {request.error && <p className="text-sm text-red-600">We couldn't resend your verification email. Please try again.</p>}
        </div>
        <button type="submit" disabled={request.isPending}
          className={getPillButtonClassName({ variant: 'solid', className: 'h-12' })}>
          {request.isPending ? 'Sending...' : 'Resend Verification Email'}
        </button>
      </form>
      <Link to={ROUTES.login} className="mt-6 self-center text-sm font-medium text-primary hover:underline focus-visible:outline-2 focus-visible:outline-primary">Back to Login</Link>
      {import.meta.env.DEV && (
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
