import { useState } from 'react'
import { useNavigate } from 'react-router-dom'
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { listSessions, logout, revokeAllSessions, revokeOtherSessions, revokeSession } from '@/entities/session'
import { useSessionUserId } from '@/entities/profile'
import { getSessionsErrorMessage } from '@/features/account-security/model/accountSecurityErrors'
import { ROUTES } from '@/shared/config'
import { ConfirmDialog, ProfileButton } from '@/shared/ui'

const formatDate = value => {
  const date = value ? new Date(value) : null
  return date && !Number.isNaN(date.getTime()) ? date.toLocaleString('en-GB', { day: 'numeric', month: 'short', year: 'numeric', hour: '2-digit', minute: '2-digit' }) : 'Unknown'
}

// Signed-in sessions of this account (GET /api/v1/users/me/sessions). Another session can be signed
// out (DELETE /sessions/{id}); "Sign out everywhere" (DELETE /sessions) ends this one too.
export function SessionsPanel() {
  const navigate = useNavigate()
  const client = useQueryClient()
  const userId = useSessionUserId()
  const key = ['identity', userId, 'sessions']
  const sessions = useQuery({ queryKey: key, enabled: Boolean(userId), queryFn: ({ signal }) => listSessions({ signal }), retry: false })
  const revoke = useMutation({ mutationFn: id => revokeSession(id), retry: false, onSettled: () => client.invalidateQueries({ queryKey: key }) })
  const revokeAll = useMutation({ mutationFn: () => revokeAllSessions(), retry: false })
  const revokeOthers = useMutation({ mutationFn: () => revokeOtherSessions(), retry: false, onSettled: () => client.invalidateQueries({ queryKey: key }) })
  const [notice, setNotice] = useState('')
  const [confirmAll, setConfirmAll] = useState(false)
  const [error, setError] = useState('')

  async function signOutOne(id) {
    setError('')
    try { await revoke.mutateAsync(id) } catch (failure) { setError(getSessionsErrorMessage(failure)) }
  }
  async function signOutOthers() {
    setError(''); setNotice('')
    try { await revokeOthers.mutateAsync(); setNotice('Other sessions were signed out.') } catch (failure) { setError(getSessionsErrorMessage(failure)) }
  }
  async function signOutEverywhere() {
    setConfirmAll(false); setError('')
    try {
      await revokeAll.mutateAsync()
      await logout()
      navigate(ROUTES.login, { replace: true })
    } catch (failure) { setError(getSessionsErrorMessage(failure)) }
  }

  const list = Array.isArray(sessions.data) ? [...sessions.data].sort((a, b) => Number(b.current) - Number(a.current) || String(b.lastUsedAt).localeCompare(String(a.lastUsedAt))) : []
  return (
    <section aria-label="Signed-in sessions" className="space-y-3">
      <h3 className="text-sm font-semibold text-stone-900">Signed-in sessions</h3>
      {sessions.isPending ? <p role="status" className="text-sm text-stone-500">Loading sessions…</p>
        : sessions.isError ? <div role="alert" className="flex flex-wrap items-center justify-between gap-2 text-sm text-red-700">{getSessionsErrorMessage(sessions.error)}<ProfileButton onClick={() => sessions.refetch()}>Try again</ProfileButton></div>
          : <ul className="space-y-2">{list.map(session => (
            <li key={session.sessionId} data-session-id={session.sessionId} className="flex flex-wrap items-center justify-between gap-2 rounded-lg border border-stone-200 p-3 text-sm">
              <div>
                <p className="font-medium text-stone-900">{session.current ? 'This device' : 'Other session'}</p>
                <p className="text-xs text-stone-500">Signed in {formatDate(session.createdAt)} · last active {formatDate(session.lastUsedAt)}</p>
              </div>
              {!session.current && <ProfileButton disabled={revoke.isPending} onClick={() => signOutOne(session.sessionId)}>Sign out</ProfileButton>}
            </li>
          ))}</ul>}
      <div aria-live="polite">{error && <p role="alert" className="text-sm text-red-700">{error}</p>}{notice && <p role="status" className="text-sm text-primary">{notice}</p>}</div>
      <div className="flex flex-wrap justify-end gap-2">{list.some(session => !session.current) && <ProfileButton disabled={revokeOthers.isPending || revokeAll.isPending} onClick={signOutOthers}>{revokeOthers.isPending ? 'Signing out…' : 'Sign out other sessions'}</ProfileButton>}<ProfileButton disabled={revokeAll.isPending || !sessions.isSuccess} onClick={() => setConfirmAll(true)}>{revokeAll.isPending ? 'Signing out…' : 'Sign out everywhere'}</ProfileButton></div>
      <ConfirmDialog buttonComponent={ProfileButton} open={confirmAll} title="Sign out of every session, including this one?" confirmLabel="Sign out everywhere" cancelLabel="Cancel" onCancel={() => setConfirmAll(false)} onConfirm={signOutEverywhere} />
    </section>
  )
}
