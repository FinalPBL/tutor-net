import { useState } from 'react'
import { Link } from 'react-router-dom'
import { adminApi, getAdminErrorMessage, useAdminQuery } from '@/entities/admin'
import { ROUTES } from '@/shared/config'
import { PillButton, TextField } from '@/shared/ui'
import { AdminPage, DataTable, Pager, QueryState, StatusPill, statusTone } from '@/widgets/admin-layout'

const SIZE = 20
const EMAIL = /^[^\s@]+@[^\s@]+\.[^\s@]+$/

// Identity accounts (GET /api/v1/admin/users). The API filters by exact email only.
export function AdminUsersPage() {
  const [page, setPage] = useState(0)
  const [input, setInput] = useState('')
  const [email, setEmail] = useState('')
  const [inputError, setInputError] = useState('')
  const users = useAdminQuery(['users', email, page], signal => adminApi.listUsers({ email, page, size: SIZE, signal }), { paged: true })
  const search = event => {
    event.preventDefault()
    const value = input.trim()
    if (value && !EMAIL.test(value)) return setInputError('Enter a full email address (the search matches the exact email).')
    setInputError(''); setEmail(value); setPage(0)
  }
  const items = users.data?.items ?? []
  return <AdminPage title="Users" description="Identity accounts, oldest first. Open an account to manage its status, roles and sessions.">
    <form onSubmit={search} className="flex flex-wrap items-end gap-2 rounded-xl border border-stone-200 bg-white p-4" role="search">
      <div className="min-w-64 flex-1"><TextField id="admin-user-email" label="Find by email" type="email" placeholder="name@example.com" value={input} error={inputError || undefined} onChange={event => setInput(event.target.value)} /></div>
      <PillButton type="submit" variant="solid">Search</PillButton>
      {email && <PillButton onClick={() => { setInput(''); setEmail(''); setPage(0) }}>Clear</PillButton>}
    </form>
    <QueryState query={users} errorMessage={error => getAdminErrorMessage(error, 'Nothing was loaded')} empty={users.isSuccess && !items.length ? (email ? 'No account has this email.' : 'No accounts yet.') : ''}>
      <DataTable label="Users" rowKey={row => row.userId} rows={items} columns={[
        { key: 'email', label: 'Email', render: row => <Link to={ROUTES.admin.user(row.userId)} className="font-medium text-primary underline-offset-2 hover:underline">{row.email ?? '(no email)'}</Link> },
        { key: 'status', label: 'Status', render: row => <StatusPill value={row.status} tone={statusTone(row.status)} /> },
        { key: 'verified', label: 'Email verified', render: row => (row.emailVerified ? 'Yes' : 'No') },
        { key: 'roles', label: 'Roles', render: row => (row.roles ?? []).join(', ') || '—' },
        { key: 'open', label: '', render: row => <Link to={ROUTES.admin.user(row.userId)} className="text-sm font-semibold text-primary">Manage</Link> },
      ]} />
      <Pager page={page} size={SIZE} total={users.data?.total} onPage={setPage} busy={users.isFetching} />
    </QueryState>
  </AdminPage>
}
