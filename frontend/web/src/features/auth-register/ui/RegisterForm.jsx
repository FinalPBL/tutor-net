import { ROLES } from '@/shared/constants'
import { useState } from 'react'
import { Link } from 'react-router-dom'
import { TextField } from '@/shared/ui'
import { GoogleIcon } from '@/shared/ui/icons/GoogleIcon'
import { ROUTES } from '@/shared/config'

export function RegisterForm({ onSuccess }) {
  const [role, setRole] = useState(ROLES.LEARNER)
  const [fullName, setFullName] = useState('')
  const [identifier, setIdentifier] = useState('')
  const [password, setPassword] = useState('')
  const [confirmPassword, setConfirmPassword] = useState('')
  const [acceptedTerms, setAcceptedTerms] = useState(false)
  const [submitError, setSubmitError] = useState('')

  const confirmPasswordError =
    confirmPassword && password !== confirmPassword
      ? 'Passwords do not match'
      : ''

  function handleSubmit(e) {
    e.preventDefault()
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

    onSuccess?.(role)
    
  }

  return (
    <form
      onSubmit={handleSubmit}
      className="flex w-full max-w-[440px] flex-col"
    >
      <p className="mb-2 text-xs text-neutral-500">
        Step 1/5 — Create account
      </p>

      <h2 className="text-3xl font-medium">
        Create your TutorNET account
      </h2>

      <p className="mb-6 mt-2 text-sm text-neutral-500">
        Free, and it only takes a minute
      </p>

      <div
        className="mb-4 grid grid-cols-2 rounded-full border
                   border-neutral-300 bg-neutral-50 p-1"
      >
        <button
          type="button"
          onClick={() => setRole(ROLES.LEARNER)}
          className={`h-9 cursor-pointer rounded-full text-sm transition ${
            role === ROLES.LEARNER
              ? 'bg-primary font-medium text-white'
              : 'text-neutral-600 hover:bg-neutral-100'
          }`}
        >
          I'm a learner
        </button>

        <button
          type="button"
          onClick={() => setRole(ROLES.TUTOR)}
          className={`h-9 cursor-pointer rounded-full text-sm transition ${
            role === ROLES.TUTOR
              ? 'bg-primary font-medium text-white'
              : 'text-neutral-600 hover:bg-neutral-100'
          }`}
        >
          I'm a tutor
        </button>
      </div>

      {role === ROLES.TUTOR && (
        <div
          className="mb-5 rounded-lg border border-primary/20
                     bg-primary/5 px-3.5 py-3 text-xs
                     leading-relaxed text-primary"
        >
          After creating your account, you'll complete your teaching
          profile — certificates, experience, and rates — in the next
          step.
        </div>
      )}

      <TextField
        id="fullName"
        label="Full name"
        placeholder="Jane Doe"
        value={fullName}
        onChange={(e) => setFullName(e.target.value)}
        required
        className="mb-4"
      />

      <TextField
        id="identifier"
        label="Email or phone number"
        placeholder="you@example.com"
        hint="We'll send a verification code here"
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

      {submitError && (
        <p className="mb-4 text-sm text-red-600">
          {submitError}
        </p>
      )}

      <button
        type="submit"
        className="h-12 cursor-pointer rounded-full bg-primary
                   text-sm font-medium text-white transition
                   hover:bg-primary-dark"
      >
        Create account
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