// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'

// `error` renders an inline message and marks the control invalid, like TextField.
export function SelectField({ id, label, placeholder, options, required, className = '', error, ...props }) {
  const messageId = error ? `${id}-error` : undefined
  return <div className="flex flex-col"><label htmlFor={id} className="mb-2 text-sm font-medium">{label}{required && <span className="ml-1 text-red-600">*</span>}</label><select id={id} required={required} aria-invalid={error ? true : undefined} aria-describedby={messageId} {...props} className={`h-11 w-full rounded-lg border ${error ? 'border-red-500 focus:ring-red-500' : 'border-neutral-400 focus:ring-primary'} bg-white px-3.5 text-sm text-neutral-800 focus:outline-none focus:ring-2 disabled:cursor-not-allowed disabled:bg-stone-100 disabled:text-neutral-500 ${className}`}><option value="">{placeholder}</option>{options.map(item => <option key={item.id} value={item.id}>{item.name}</option>)}</select>{error && <p id={messageId} className="mt-1.5 text-xs text-red-600">{error}</p>}</div>
}
