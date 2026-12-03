import { useEffect, useRef } from 'react'
import { Link } from 'react-router-dom'
import { CheckIcon, EmailIcon } from '@/shared/ui'
import { getPillButtonClassName } from '@/shared/ui/buttonTokens'
import { ROUTES } from '@/shared/config'

const COPY = {
  verifying: { title: 'Verifying your email', description: 'Please wait while we verify your email address.' },
  success: { title: 'Email verified successfully', description: 'Your email is verified. Sign in to continue to TutorNET.' },
  expired: { title: 'Verification Link Expired', description: 'This verification link has expired. Request a new email and use the latest link.' },
  invalid: { title: 'Invalid Verification Link', description: 'This verification link is invalid, incomplete, expired or has already been used. Request a new verification email to continue.' },
  failed: { title: 'Verification Failed', description: "We couldn't verify your email. Please try again or request a new verification email." },
}

const EMAIL_CHANGE_COPY = {
  'login-required': { title: 'Sign in to confirm your email change', description: 'Sign in with your current email, then reopen this email link in the same browser.' },
  success: { title: 'Email changed successfully', description: 'Sign in again using your new email address.' },
  invalid: { title: 'Invalid email change link', description: 'This link is invalid, expired or already used. Request a new email change from your account.' },
  failed: { title: 'Email change failed', description: 'Sign in to the account that requested this change and reopen this email link, or try again.' },
}

export function VerificationStatus({ status, email = '', emailChange = false, onRetry }) {
  const heading = useRef(null)
  const copy = (emailChange && EMAIL_CHANGE_COPY[status]) || COPY[status] || COPY.invalid
  const loading = status === 'verifying'
  useEffect(() => { heading.current?.focus() }, [status])

  return (
    <section className="flex w-full max-w-[440px] flex-col items-start" aria-labelledby="verification-title" aria-busy={loading}>
      {loading ? <span aria-hidden="true" className="mb-5 size-12 rounded-full border-4 border-neutral-200 border-t-primary motion-safe:animate-spin" />
        : status === 'success' ? <CheckIcon className="mb-5 size-12 text-primary" />
          : <EmailIcon className="mb-5 size-12 text-primary" />}
      <div aria-live="polite" aria-atomic="true">
        <h2 id="verification-title" ref={heading} tabIndex={-1} className="text-3xl font-medium outline-none">{copy.title}</h2>
        <p className="mb-5 mt-3 text-sm leading-relaxed text-neutral-600">{copy.description}</p>
      </div>
      {loading && <button type="button" disabled className={getPillButtonClassName({ variant: 'solid', className: 'h-12 w-full' })}>Verifying...</button>}
      {status === 'success' && <Link to={ROUTES.login} className={getPillButtonClassName({ variant: 'solid', className: 'flex h-12 w-full items-center justify-center' })}>Continue to Sign in</Link>}
      {!loading && status !== 'success' && <>
        {status === 'failed' && <button type="button" onClick={onRetry}
          className={getPillButtonClassName({ variant: 'solid', className: 'mb-3 h-12 w-full' })}>Try again</button>}
        {!emailChange && <Link to={ROUTES.verify} state={{ email }} className={getPillButtonClassName({ variant: status === 'failed' ? 'outline' : 'solid', className: 'flex min-h-12 w-full items-center justify-center text-center' })}>Request a new verification email</Link>}
        <Link to={ROUTES.login} className="mt-6 self-center text-sm text-primary hover:underline focus-visible:outline-2 focus-visible:outline-primary">Back to Login</Link>
      </>}
    </section>
  )
}
