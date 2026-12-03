// eslint-disable-next-line no-unused-vars
import React from 'react'
import { Card } from '@/shared/ui/atoms/Card'

export function PageHeaderCard({ title, subtitle, children, compact = false }) {
  return (
    <Card padding="default">
      <h1 className={compact ? 'text-lg font-semibold text-stone-900' : 'text-2xl font-semibold text-stone-900'}>{title}</h1>
      {!compact && subtitle && <p className="mt-1 text-sm text-stone-500">{subtitle}</p>}
      {children && <div className={compact ? 'mt-2' : 'mt-4'}>{children}</div>}
    </Card>
  )
}
