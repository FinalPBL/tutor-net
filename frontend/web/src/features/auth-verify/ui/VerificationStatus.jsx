import { useEffect, useRef } from 'react'
import { Link } from 'react-router-dom'
import { CheckIcon, EmailIcon } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'

const COPY = {
  verifying: { title: 'Verifying your email', description: 'Please wait while we verify your email address.' },
  success: { title: 'Email verified successfully', description: 'Your email is verified. Sign in to continue to TutorNET.' },
  'email-changed': { title: 'Email address changed', description: 'Your new email address is confirmed. Every session was signed out — sign in with your new email.' },
  expired: { title: 'Verification Link Expired', description: 'This verification link has expired. Request a new email and use the latest link.' },
  invalid: { title: 'Invalid Verification Link', description: 'This verification link is invalid, incomplete, expired or has already been used. Request a new verification email to continue. If this link confirms an email change, sign in first and open the link again in the same browser.' },
  failed: { title: 'Verification Failed', description: "We couldn't verify your email. Please try again or request a new verification email." },
}

export function VerificationStatus({ status, email = '', onRetry }) {
  const heading = useRef(null)
  const copy = COPY[status] ?? COPY.invalid
  const loading = status === 'verifying'
  useEffect(() => { heading.current?.focus() }, [status])

  return (
    <section className="flex w-full max-w-[440px] flex-col items-start" aria-labelledby="verification-title" aria-busy={loading}>
      {loading ? <span aria-hidden="true" className="mb-5 size-12 rounded-full border-4 border-neutral-200 border-t-primary motion-safe:animate-spin" />
        : (status === 'success' || status === 'email-changed') ? <CheckIcon className="mb-5 size-12 text-primary" />
          : <EmailIcon className="mb-5 size-12 text-primary" />}
      <div aria-live="polite" aria-atomic="true">
        <h2 id="verification-title" ref={heading} tabIndex={-1} className="text-3xl font-medium outline-none">{copy.title}</h2>
        <p className="mb-5 mt-3 text-sm leading-relaxed text-neutral-600">{copy.description}</p>
      </div>
      {loading && <button type="button" disabled className={getPillButtonClassName({ variant: 'solid', className: 'h-12 w-full' })}>Verifying...</button>}
      {(status === 'success' || status === 'email-changed') && <Link to={ROUTES.login} className={getPillButtonClassName({ variant: 'solid', className: 'flex h-12 w-full items-center justify-center' })}>Continue to Sign in</Link>}
      {!loading && status !== 'success' && status !== 'email-changed' && <>
        {status === 'failed' && <button type="button" onClick={onRetry}
          className={getPillButtonClassName({ variant: 'solid', className: 'mb-3 h-12 w-full' })}>Try again</button>}
        <Link to={ROUTES.verify} state={{ email }} className={getPillButtonClassName({ variant: status === 'failed' ? 'outline' : 'solid', className: 'flex min-h-12 w-full items-center justify-center text-center' })}>Request a new verification email</Link>
        <Link to={ROUTES.login} className="mt-6 self-center text-sm text-primary hover:underline focus-visible:outline-2 focus-visible:outline-primary">Back to Login</Link>
      </>}
    </section>
  )
}
