import { useRef, useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useQuery } from '@tanstack/react-query'
import { changeUsername, checkUsernameAvailability, disableMyAccount, listSignInMethods, logout, requestEmailChange, resendEmailChange } from '@/entities/session'
import { useSessionUserId } from '@/entities/profile'
import { getAccountSettingsErrorMessage, getSessionsErrorMessage } from '@/features/account-security/model/accountSecurityErrors'
import { SessionsPanel } from '@/features/account-security/ui/SessionsPanel'
import { ROUTES } from '@/shared/config'
import { ConfirmDialog, ProfileButton, TextField } from '@/shared/ui'

// Identity rule (domain `Username`): starts with a letter, then letters, digits or "_", 3–32 long.
const USERNAME = /^[a-z][a-z0-9_]{2,31}$/
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/
const PROVIDER_LABELS = { LOCAL: 'Email or username and password', PASSWORD: 'Email or username and password', GOOGLE: 'Google' }

function Block({ title, children }) {
  return <section aria-label={title} className="space-y-3 border-t border-stone-200 pt-4 first:border-t-0 first:pt-0"><h3 className="text-sm font-semibold text-stone-900">{title}</h3>{children}</section>
}
const Message = ({ notice, error }) => <div aria-live="polite">{error && <p role="alert" className="text-sm text-red-700">{error}</p>}{notice && <p role="status" className="text-sm text-primary">{notice}</p>}</div>

// Account settings of the signed-in account (Identity self-service endpoints only).
export function AccountSettings() {
  return <div className="space-y-4">
    <SignInMethods />
    <UsernameForm />
    <EmailChangeForm />
    <SessionsPanel />
    <DisableAccount />
  </div>
}

function SignInMethods() {
  const userId = useSessionUserId()
  const methods = useQuery({ queryKey: ['identity', userId, 'sign-in-methods'], enabled: Boolean(userId), queryFn: ({ signal }) => listSignInMethods({ signal }), retry: false })
  return <Block title="Sign-in methods">
    {methods.isPending ? <p role="status" className="text-sm text-stone-500">Loading…</p>
      : methods.isError ? <div role="alert" className="flex flex-wrap items-center gap-2 text-sm text-red-700">{getSessionsErrorMessage(methods.error)}<ProfileButton onClick={() => methods.refetch()}>Try again</ProfileButton></div>
        : <ul className="space-y-1 text-sm text-stone-700">{methods.data.map(item => <li key={item.accountId}>{PROVIDER_LABELS[item.provider] ?? item.provider}</li>)}</ul>}
  </Block>
}

async function endSession(navigate) {
  await logout()
  navigate(ROUTES.login, { replace: true })
}

function UsernameForm() {
  const navigate = useNavigate()
  const [username, setUsername] = useState('')
  const [password, setPassword] = useState('')
  const [availability, setAvailability] = useState(null)
  const [error, setError] = useState('')
  const [pending, setPending] = useState(false)
  const [done, setDone] = useState(false)
  const value = username.trim().toLowerCase()
  const shapeError = value && !USERNAME.test(value) ? 'Use 3–32 characters: start with a letter, then letters, numbers or _.' : ''
  async function check() {
    setError(''); setAvailability(null)
    if (!value || shapeError) return setError(shapeError || 'Enter a username.')
    try { setAvailability(await checkUsernameAvailability(value)) } catch (failure) { setError(getAccountSettingsErrorMessage(failure, 'Availability was not checked')) }
  }
  async function submit(event) {
    event.preventDefault()
    if (pending) return
    if (!value || shapeError) return setError(shapeError || 'Enter a username.')
    if (!password) return setError('Enter your current password.')
    setPending(true); setError('')
    try { await changeUsername({ username: value, currentPassword: password }); setPassword(''); setDone(true) } catch (failure) { setError(getAccountSettingsErrorMessage(failure, 'Your username was not changed')) } finally { setPending(false) }
  }
  if (done) return <Block title="Username"><p role="status" className="rounded-lg bg-green-50 p-3 text-sm text-green-800">Your username is now <strong>{value}</strong>. Every session was signed out — sign in again.</p><div className="flex justify-end"><ProfileButton variant="solid" onClick={() => endSession(navigate)}>Sign in again</ProfileButton></div></Block>
  return <Block title="Username">
    <p className="text-xs text-stone-500">You can sign in with your username or email. Changing it signs you out everywhere.</p>
    <form noValidate onSubmit={submit} aria-busy={pending} className="space-y-3">
      <fieldset disabled={pending} className="space-y-3">
        <TextField id="account-username" label="New username" autoComplete="username" value={username} error={shapeError || undefined} onChange={event => { setUsername(event.target.value); setAvailability(null); setError('') }}
          hint={availability ? (availability.available ? `${availability.username} is available.` : `${availability.username} is already taken.`) : undefined} />
        <TextField id="account-username-password" label="Current password" type="password" autoComplete="current-password" value={password} onChange={event => { setPassword(event.target.value); setError('') }} />
      </fieldset>
      <Message error={error} />
      <div className="flex flex-wrap justify-end gap-2"><ProfileButton disabled={pending} onClick={check}>Check availability</ProfileButton><ProfileButton type="submit" variant="solid" disabled={pending || availability?.available === false}>{pending ? 'Saving…' : 'Change username'}</ProfileButton></div>
    </form>
  </Block>
}

function EmailChangeForm() {
  const [email, setEmail] = useState('')
  const [password, setPassword] = useState('')
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const [pending, setPending] = useState(false)
  const [sent, setSent] = useState('')
  async function submit(event) {
    event.preventDefault()
    if (pending) return
    if (!EMAIL.test(email.trim())) return setError('Enter a valid email address.')
    if (!password) return setError('Enter your current password.')
    setPending(true); setError(''); setNotice('')
    try { await requestEmailChange({ email, currentPassword: password }); setPassword(''); setSent(email.trim()) } catch (failure) { setError(getAccountSettingsErrorMessage(failure, 'Your email was not changed')) } finally { setPending(false) }
  }
  async function resend() {
    setPending(true); setError(''); setNotice('')
    try { await resendEmailChange(); setNotice('A new confirmation link was sent.') } catch (failure) { setError(getAccountSettingsErrorMessage(failure, 'Nothing was sent')) } finally { setPending(false) }
  }
  return <Block title="Email address">
    {sent ? <>
      <p role="status" className="rounded-lg bg-primary/5 p-3 text-sm text-stone-700">We sent a confirmation link to <strong className="break-all">{sent}</strong>. Open it in this browser while signed in. Your email changes only after you confirm, and then every session is signed out.</p>
      <Message notice={notice} error={error} />
      <div className="flex flex-wrap justify-end gap-2"><ProfileButton disabled={pending} onClick={() => setSent('')}>Use another address</ProfileButton><ProfileButton disabled={pending} onClick={resend}>{pending ? 'Sending…' : 'Resend link'}</ProfileButton></div>
    </> : <form noValidate onSubmit={submit} aria-busy={pending} className="space-y-3">
      <fieldset disabled={pending} className="space-y-3">
        <TextField id="account-new-email" label="New email" type="email" autoComplete="email" value={email} onChange={event => { setEmail(event.target.value); setError('') }} />
        <TextField id="account-email-password" label="Current password" type="password" autoComplete="current-password" value={password} onChange={event => { setPassword(event.target.value); setError('') }} />
      </fieldset>
      <Message error={error} />
      <div className="flex justify-end"><ProfileButton type="submit" variant="solid" disabled={pending}>{pending ? 'Sending…' : 'Send confirmation link'}</ProfileButton></div>
    </form>}
  </Block>
}

function DisableAccount() {
  const navigate = useNavigate()
  const [password, setPassword] = useState('')
  const [confirm, setConfirm] = useState(false)
  const [error, setError] = useState('')
  const [pending, setPending] = useState(false)
  const locked = useRef(false)
  async function disable() {
    setConfirm(false)
    if (locked.current) return
    locked.current = true; setPending(true); setError('')
    try { await disableMyAccount({ currentPassword: password }); await endSession(navigate) } catch (failure) { setError(getAccountSettingsErrorMessage(failure, 'Your account was not disabled')) } finally { locked.current = false; setPending(false) }
  }
  return <Block title="Disable account">
    <p className="text-xs text-stone-500">Disabling signs you out everywhere. Only an administrator can enable the account again.</p>
    <TextField id="account-disable-password" label="Current password" type="password" autoComplete="current-password" value={password} disabled={pending} onChange={event => { setPassword(event.target.value); setError('') }} />
    <Message error={error} />
    <div className="flex justify-end"><ProfileButton disabled={pending || !password} onClick={() => setConfirm(true)}>{pending ? 'Disabling…' : 'Disable my account'}</ProfileButton></div>
    <ConfirmDialog buttonComponent={ProfileButton} open={confirm} title="Disable your TutorNET account? You will be signed out and cannot sign in until an administrator enables it." confirmLabel="Disable account" cancelLabel="Cancel" onCancel={() => setConfirm(false)} onConfirm={disable} />
  </Block>
}
