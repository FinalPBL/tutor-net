// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'

const CARD_PADDING = {
  default: 'p-5',
  compact: 'p-4',
  flush: 'p-0',
}

export function Card({ as: Tag = 'section', className = '', padding = 'default', children }) {
  return <Tag className={`rounded-xl border border-stone-200 bg-white ${CARD_PADDING[padding]} ${className}`}>{children}</Tag>
}