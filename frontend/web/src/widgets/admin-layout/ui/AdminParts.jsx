import { useState } from 'react'
import { Card, Dialog, PillButton, TextAreaField } from '@/shared/ui'

export function AdminPage({ title, description, actions, children }) {
  return <>
    <div className="flex flex-wrap items-end justify-between gap-3"><div><h1 className="text-2xl font-semibold text-stone-900">{title}</h1>{description && <p className="mt-1 text-sm text-stone-500">{description}</p>}</div>{actions}</div>
    {children}
  </>
}

// Loading / error / empty states around a real query; never shows invented rows.
export function QueryState({ query, empty, errorMessage, children }) {
  if (query.isPending) return <Card><p role="status" className="text-sm text-stone-500">Loading…</p></Card>
  if (query.isError) return <Card><div role="alert" className="flex flex-wrap items-center justify-between gap-2 text-sm text-red-700">{errorMessage(query.error)}<PillButton onClick={() => query.refetch()}>Try again</PillButton></div></Card>
  if (empty) return <Card><p className="text-sm text-stone-500">{empty}</p></Card>
  return children
}

export function DataTable({ columns, rows, rowKey, label }) {
  return <Card padding="flush" className="overflow-x-auto">
    <table className="w-full min-w-[640px] text-left text-sm" aria-label={label}>
      <thead className="border-b border-stone-200 bg-stone-50 text-xs uppercase tracking-wide text-stone-500"><tr>{columns.map(column => <th key={column.key} scope="col" className="px-4 py-3 font-semibold">{column.label}</th>)}</tr></thead>
      <tbody className="divide-y divide-stone-100">{rows.map(row => <tr key={rowKey(row)} data-row-id={rowKey(row)} className="align-top hover:bg-stone-50/60">{columns.map(column => <td key={column.key} className="px-4 py-3 text-stone-700">{column.render(row)}</td>)}</tr>)}</tbody>
    </table>
  </Card>
}

// `total` when the API returns one (Identity, Social Content); `hasNext` otherwise (Profile).
export function Pager({ page, size, total, hasNext, onPage, busy }) {
  const last = total != null ? Math.max(0, Math.ceil(total / size) - 1) : null
  const next = total != null ? page < last : Boolean(hasNext)
  return <div className="flex flex-wrap items-center justify-between gap-2 text-sm text-stone-600">
    <span>{total != null ? `Page ${page + 1} of ${last + 1} · ${total} total` : `Page ${page + 1}`}</span>
    <div className="flex gap-2"><PillButton disabled={busy || page === 0} onClick={() => onPage(page - 1)}>Previous</PillButton><PillButton disabled={busy || !next} onClick={() => onPage(page + 1)}>Next</PillButton></div>
  </div>
}

export const StatusPill = ({ value, tone }) => {
  const tones = { good: 'bg-green-50 text-green-800', warn: 'bg-amber-50 text-amber-800', bad: 'bg-red-50 text-red-700', neutral: 'bg-stone-100 text-stone-700' }
  return <span className={`inline-flex rounded-full px-2.5 py-0.5 text-xs font-semibold ${tones[tone] ?? tones.neutral}`}>{value}</span>
}

// Confirmation for an important action. With `reason`, a non-blank reason (≤ 500) is required and
// passed to onConfirm (Identity writes it to the audit log).
export function ConfirmAction(props) {
  return props.open ? <ConfirmActionDialog {...props} /> : null
}
function ConfirmActionDialog({ title, description, confirmLabel, reason = false, busy, error, onCancel, onConfirm }) {
  const [text, setText] = useState('')
  const invalid = reason && (!text.trim() || text.trim().length > 500)
  return <Dialog open title={title} onClose={busy ? () => {} : onCancel} size="sm" busy={busy}>
    {description && <p className="mt-2 text-sm text-stone-600">{description}</p>}
    {reason && <div className="mt-4"><TextAreaField id="admin-action-reason" label="Reason (recorded in the audit log)" required rows={3} maxLength={500} value={text} onChange={event => setText(event.target.value)} /></div>}
    {error && <p role="alert" className="mt-3 text-sm text-red-700">{error}</p>}
    <div className="mt-5 flex flex-col gap-2 sm:flex-row sm:justify-end">
      <PillButton className="min-h-11 px-4" disabled={busy} onClick={onCancel}>Cancel</PillButton>
      <PillButton className="min-h-11 px-4" variant="solid" disabled={busy || invalid} onClick={() => onConfirm(text.trim())}>{busy ? 'Working…' : confirmLabel}</PillButton>
    </div>
  </Dialog>
}

export function FieldNote({ notice, error }) {
  return <div aria-live="polite">{error && <p role="alert" className="text-sm text-red-700">{error}</p>}{notice && <p role="status" className="text-sm text-primary">{notice}</p>}</div>
}
