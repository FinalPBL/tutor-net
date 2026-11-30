import { useState } from 'react'
import { adminApi, getAdminErrorMessage, useAdminMutation, useAdminQuery } from '@/entities/admin'
import { Card, PillButton } from '@/shared/ui'
import { AdminPage, ConfirmAction, FieldNote, QueryState, StatusPill } from '@/widgets/admin-layout'

// Roles and their delegated Identity permissions (GET /admin/roles, /admin/permissions,
// /admin/roles/{code}/permissions; PUT/DELETE …/permissions/{code} with a reason). ADMIN is a fixed
// recovery role: Identity refuses to change its permissions (409), so it is shown read-only.
// Roles themselves are granted to users on the user page.
export function AdminRolesPage() {
  const roles = useAdminQuery(['roles'], signal => adminApi.listRoles({ signal }))
  const permissions = useAdminQuery(['permissions'], signal => adminApi.listPermissions({ signal }))
  const [selected, setSelected] = useState('')
  const role = selected || roles.data?.find(item => item.code !== 'ADMIN')?.code || roles.data?.[0]?.code || ''
  const granted = useAdminQuery(['roles', role, 'permissions'], signal => adminApi.listRolePermissions(role, { signal }), { enabled: Boolean(role) })
  const change = useAdminMutation(({ code, assigned, reason }) => adminApi.setRolePermission(role, code, assigned, reason), [['roles', role, 'permissions']])
  const [confirm, setConfirm] = useState(null)
  const [error, setError] = useState('')
  const [notice, setNotice] = useState('')
  const fixed = role === 'ADMIN'
  const has = code => (granted.data ?? []).some(item => item.code === code)
  async function run(reason) {
    setError('')
    try { await change.mutateAsync({ ...confirm, reason }); setNotice(`Permission ${confirm.code} ${confirm.assigned ? 'granted to' : 'removed from'} ${role}.`); setConfirm(null) } catch (failure) { setError(getAdminErrorMessage(failure)) }
  }
  return <AdminPage title="Roles & permissions" description="Delegated Identity permissions per role. Grant roles to people on their user page.">
    <QueryState query={roles} errorMessage={failure => getAdminErrorMessage(failure, 'Nothing was loaded')}>
      <div className="flex flex-wrap gap-2" role="tablist" aria-label="Roles">{(roles.data ?? []).map(item => <button key={item.code} type="button" role="tab" aria-selected={item.code === role} onClick={() => { setSelected(item.code); setNotice('') }}
        className={`rounded-full border px-4 py-1.5 text-sm font-medium ${item.code === role ? 'border-primary bg-primary/10 text-primary' : 'border-stone-200 bg-white text-stone-600 hover:bg-stone-50'}`}>{item.name ?? item.code}</button>)}</div>
      <Card>
        <h2 className="text-base font-semibold text-stone-900">{role} permissions</h2>
        {fixed && <p className="mt-1 text-xs text-stone-500">ADMIN always has every permission; Identity does not allow changing it.</p>}
        <QueryState query={permissions} errorMessage={failure => getAdminErrorMessage(failure, 'Permissions were not loaded')} empty={permissions.isSuccess && !permissions.data.length ? 'No permissions are defined.' : ''}>
          <QueryState query={granted} errorMessage={failure => getAdminErrorMessage(failure, 'Role permissions were not loaded')}>
            <ul className="mt-3 divide-y divide-stone-100">{(permissions.data ?? []).map(item => <li key={item.code} data-permission={item.code} className="flex flex-wrap items-center justify-between gap-2 py-2 text-sm">
              <div><p className="font-medium text-stone-900">{item.code} {has(item.code) && <StatusPill value="Granted" tone="good" />}</p>{item.description && <p className="text-xs text-stone-500">{item.description}</p>}</div>
              {!fixed && <PillButton disabled={change.isPending} aria-label={`${has(item.code) ? 'Remove' : 'Grant'} ${item.code}`} onClick={() => { setError(''); setNotice(''); setConfirm({ code: item.code, assigned: !has(item.code) }) }}>{has(item.code) ? 'Remove' : 'Grant'}</PillButton>}
            </li>)}</ul>
          </QueryState>
        </QueryState>
      </Card>
      <FieldNote notice={notice} />
    </QueryState>
    <ConfirmAction open={Boolean(confirm)} reason title={confirm ? `${confirm.assigned ? 'Grant' : 'Remove'} ${confirm.code} ${confirm.assigned ? 'to' : 'from'} every ${role}?` : ''} description="This applies to every account with this role." confirmLabel={confirm?.assigned ? 'Grant permission' : 'Remove permission'} busy={change.isPending} error={error} onCancel={() => setConfirm(null)} onConfirm={run} />
  </AdminPage>
}
