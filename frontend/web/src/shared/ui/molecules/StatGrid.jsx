// eslint-disable-next-line no-unused-vars
import React from 'react'

export function StatGrid({ items }) {
  return <dl className="grid min-w-0 grid-cols-2 gap-3">
    {items.map(({ label, value }) => <div key={label} className="min-w-0 rounded-lg bg-stone-50 p-3">
      <dt className="text-xs text-stone-600 [overflow-wrap:anywhere]">{label}</dt>
      <dd className="mt-1 text-xl font-semibold text-stone-900">{value}</dd>
    </div>)}
  </dl>
}
