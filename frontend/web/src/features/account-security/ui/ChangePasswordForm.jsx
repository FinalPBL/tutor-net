import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { changePassword, logout } from '@/entities/session'
import { checkNewPassword, getPasswordErrorMessage } from '@/features/auth-register/model/passwordPolicy'
import { getChangePasswordErrorMessage } from '@/features/account-security/model/accountSecurityErrors'
import { ROUTES } from '@/shared/config'
import { ProfileButton, TextField } from '@/shared/ui'

// POST /api/v1/users/me/password. The new password follows the same policy as registration and
// reset. A successful change ends every session (Identity bumps the account's auth version), so the
// user signs in again with the new password.
export function ChangePasswordForm({ onCancel }) {
  const navigate = useNavigate()
  const [current, setCurrent] = useState('')
  const [next, setNext] = useState('')
  const [confirm, setConfirm] = useState('')
  const [error, setError] = useState('')
  const [pending, setPending] = useState(false)
  const [done, setDone] = useState(false)
  const locked = useRef(false)

  async function submit(event) {
    event.preventDefault()
    if (locked.current) return
    if (!current) return setError('Enter your current password.')
    const policy = checkNewPassword(next)
    if (policy) return setError(getPasswordErrorMessage(policy))
    if (next !== confirm) return setError('Passwords do not match')
    if (next === current) return setError('Choose a new password that is different from the current one.')
    locked.current = true
    setPending(true)
    setError('')
    try {
      await changePassword({ currentPassword: current, newPassword: next })
      setCurrent(''); setNext(''); setConfirm('')
      setDone(true)
    } catch (failure) {
      setError(getChangePasswordErrorMessage(failure))
    } finally {
      locked.current = false
      setPending(false)
    }
  }

  async function signInAgain() {
    await logout()
    navigate(ROUTES.login, { replace: true })
  }

  if (done) return (
    <div className="space-y-4">
      <p role="status" className="rounded-lg bg-green-50 p-3 text-sm text-green-800">Your password was changed. For your security, every session was signed out — sign in again with your new password.</p>
      <div className="flex justify-end"><ProfileButton variant="solid" onClick={signInAgain}>Sign in again</ProfileButton></div>
    </div>
  )
  return (
    <form onSubmit={submit} noValidate className="space-y-4" aria-busy={pending}>
      <fieldset disabled={pending} className="space-y-4">
        <TextField id="current-password" label="Current password" type="password" autoComplete="current-password" required value={current} onChange={event => { setCurrent(event.target.value); setError('') }} />
        <TextField id="new-password" label="New password" type="password" autoComplete="new-password" required hint="At least 15 characters." value={next} onChange={event => { setNext(event.target.value); setError('') }} />
        <TextField id="confirm-new-password" label="Confirm new password" type="password" autoComplete="new-password" required value={confirm} onChange={event => { setConfirm(event.target.value); setError('') }} />
      </fieldset>
      <div aria-live="polite">{error && <p role="alert" className="text-sm text-red-700">{error}</p>}</div>
      <div className="flex justify-end gap-2">
        <ProfileButton disabled={pending} onClick={onCancel}>Cancel</ProfileButton>
        <ProfileButton type="submit" variant="solid" disabled={pending}>{pending ? 'Changing…' : 'Change password'}</ProfileButton>
      </div>
    </form>
  )
}
