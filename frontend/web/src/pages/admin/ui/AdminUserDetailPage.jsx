import { useState } from 'react'
import { Link, useParams } from 'react-router-dom'
import { adminApi, getAdminErrorMessage, useAdminMutation, useAdminQuery } from '@/entities/admin'
import { useSessionUserId } from '@/entities/profile'
import { ROUTES } from '@/shared/config'
import { Card, PillButton } from '@/shared/ui'
import { AdminPage, ConfirmAction, DataTable, FieldNote, QueryState, StatusPill, statusTone } from '@/widgets/admin-layout'
import { formatDateTime, shortId } from '@/pages/admin/model/format'

// Which state actions Identity allows from each status (AccountUseCase: a DISABLED account can
// only be enabled; lock/unlock switch ACTIVE ↔ LOCKED).
const STATE_ACTIONS = {
  ACTIVE: [{ action: 'lock', label: 'Lock account' }, { action: 'disable', label: 'Disable account' }],
  LOCKED: [{ action: 'unlock', label: 'Unlock account' }, { action: 'disable', label: 'Disable account' }],
  DISABLED: [{ action: 'enable', label: 'Enable account' }],
}
const ACTION_COPY = {
  lock: 'The account is locked and every session ends. The user cannot sign in until it is unlocked.',
  unlock: 'The account becomes active again; the user can sign in.',
  disable: 'The account is disabled and every session ends. Only an administrator can enable it again.',
  enable: 'The account becomes active again; the user can sign in.',
}

export function AdminUserDetailPage() {
  const { userId } = useParams()
  const self = useSessionUserId() === userId
  const user = useAdminQuery(['user', userId], signal => adminApi.getUser(userId, { signal }))
  const roles = useAdminQuery(['roles'], signal => adminApi.listRoles({ signal }))
  const sessions = useAdminQuery(['user', userId, 'sessions'], signal => adminApi.listUserSessions(userId, { signal }))
  const state = useAdminMutation(({ action, reason }) => adminApi.setUserState(userId, action, reason), [['user', userId], ['users']])
  const role = useAdminMutation(({ code, assigned, reason }) => adminApi.setUserRole(userId, code, assigned, reason), [['user', userId], ['users']])
  const revoke = useAdminMutation(({ sessionId, reason }) => (sessionId ? adminApi.revokeUserSession(userId, sessionId, reason) : adminApi.revokeUserSessions(userId, reason)), [['user', userId, 'sessions']])
  const [confirm, setConfirm] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const busy = state.isPending || role.isPending || revoke.isPending

  async function run(reason) {
    setError('')
    try {
      if (confirm.kind === 'state') await state.mutateAsync({ action: confirm.action, reason })
      if (confirm.kind === 'role') await role.mutateAsync({ code: confirm.code, assigned: confirm.assigned, reason })
      if (confirm.kind === 'session') await revoke.mutateAsync({ sessionId: confirm.sessionId, reason })
      setNotice(confirm.done); setConfirm(null)
    } catch (failure) { setError(getAdminErrorMessage(failure)) }
  }
  // Acting on your own account is allowed by Identity (it refuses only the last administrator);
  // the dialog says so instead of the UI adding a rule of its own.
  const open = next => { setError(''); setNotice(''); setConfirm(self ? { ...next, description: `${next.description ?? ''} This is your own account: you may be signed out.`.trim() } : next) }
  const data = user.data
  return <AdminPage title="Account" description={data?.email ?? ''} actions={<Link to={ROUTES.admin.users}><PillButton>All users</PillButton></Link>}>
    <QueryState query={user} errorMessage={failure => getAdminErrorMessage(failure, 'Nothing was loaded')}>
      {data && <>
        <Card>
          <dl className="grid gap-4 text-sm sm:grid-cols-2 lg:grid-cols-4">
            <div><dt className="text-xs text-stone-500">Status</dt><dd className="mt-1"><StatusPill value={data.status} tone={statusTone(data.status)} /></dd></div>
            <div><dt className="text-xs text-stone-500">Email verified</dt><dd className="mt-1">{data.emailVerified ? 'Yes' : 'No'}</dd></div>
            <div><dt className="text-xs text-stone-500">Roles</dt><dd className="mt-1">{(data.roles ?? []).join(', ') || '—'}</dd></div>
            <div><dt className="text-xs text-stone-500">User ID</dt><dd className="mt-1 break-all font-mono text-xs">{data.userId}</dd></div>
          </dl>
          {self && <p className="mt-4 text-xs text-stone-500">This is your own account. Changes here can sign you out.</p>}
          <div className="mt-4 flex flex-wrap gap-2">{(STATE_ACTIONS[data.status] ?? []).map(item => <PillButton key={item.action} disabled={busy} onClick={() => open({ kind: 'state', action: item.action, title: `${item.label}: ${data.email}?`, description: ACTION_COPY[item.action], label: item.label, done: `${item.label} — done.` })}>{item.label}</PillButton>)}</div>
          {data.roles?.includes('TUTOR') && <Link to={ROUTES.admin.tutor(data.userId)} className="mt-3 inline-block text-sm font-semibold text-primary underline">Open tutor verification</Link>}
        </Card>
        <FieldNote notice={notice} />
        <Card>
          <h2 className="text-base font-semibold text-stone-900">Roles</h2>
          <p className="mt-1 text-xs text-stone-500">Granting or removing a role ends the user's sessions so the new roles apply at the next sign-in.</p>
          <QueryState query={roles} errorMessage={failure => getAdminErrorMessage(failure, 'Roles were not loaded')}>
            <ul className="mt-3 divide-y divide-stone-100">{(roles.data ?? []).map(item => {
              const has = data.roles?.includes(item.code)
              return <li key={item.code} data-role={item.code} className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm">
                <span><span className="font-medium text-stone-900">{item.name ?? item.code}</span> <span className="text-xs text-stone-500">{item.code}</span> {has && <StatusPill value="Granted" tone="good" />}</span>
                <PillButton disabled={busy} aria-label={`${has ? 'Remove' : 'Grant'} role ${item.code}`} onClick={() => open({ kind: 'role', code: item.code, assigned: !has, title: `${has ? 'Remove' : 'Grant'} the ${item.code} role ${has ? 'from' : 'to'} ${data.email}?`, description: 'The user is signed out everywhere and gets the new roles at the next sign-in.', label: has ? 'Remove role' : 'Grant role', done: `Role ${item.code} ${has ? 'removed' : 'granted'}.` })}>{has ? 'Remove' : 'Grant'}</PillButton>
              </li>
            })}</ul>
          </QueryState>
        </Card>
        <Card>
          <div className="flex flex-wrap items-center justify-between gap-2"><h2 className="text-base font-semibold text-stone-900">Sessions</h2>{sessions.data?.length > 0 && <PillButton disabled={busy} onClick={() => open({ kind: 'session', title: `Sign ${data.email} out of every session?`, label: 'Sign out everywhere', done: 'Every session was signed out.' })}>Sign out everywhere</PillButton>}</div>
        </Card>
        <QueryState query={sessions} errorMessage={failure => getAdminErrorMessage(failure, 'Sessions were not loaded')} empty={sessions.isSuccess && !sessions.data.length ? 'No active sessions.' : ''}>
          <DataTable label="Sessions" rowKey={row => row.sessionId} rows={sessions.data ?? []} columns={[
            { key: 'id', label: 'Session', render: row => <span className="font-mono text-xs">{shortId(row.sessionId)}</span> },
            { key: 'created', label: 'Signed in', render: row => formatDateTime(row.createdAt) },
            { key: 'used', label: 'Last active', render: row => formatDateTime(row.lastUsedAt) },
            { key: 'expires', label: 'Expires', render: row => formatDateTime(row.expiresAt) },
            { key: 'action', label: '', render: row => <PillButton disabled={busy} onClick={() => open({ kind: 'session', sessionId: row.sessionId, title: `Sign out session ${shortId(row.sessionId)}?`, label: 'Sign out session', done: 'Session signed out.' })}>Sign out</PillButton> },
          ]} />
        </QueryState>
      </>}
    </QueryState>
    <ConfirmAction open={Boolean(confirm)} reason title={confirm?.title} description={confirm?.description} confirmLabel={confirm?.label} busy={busy} error={error} onCancel={() => setConfirm(null)} onConfirm={run} />
  </AdminPage>
}
