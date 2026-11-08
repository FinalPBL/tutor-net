// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'

export function SelectField({ id, label, placeholder, options, required, className = '', ...props }) {
  return <div className="flex flex-col"><label htmlFor={id} className="mb-2 text-sm font-medium">{label}{required && <span className="ml-1 text-red-600">*</span>}</label><select id={id} required={required} {...props} className={`h-11 w-full rounded-lg border border-neutral-400 bg-white px-3.5 text-sm text-neutral-800 focus:outline-none focus:ring-2 focus:ring-primary ${className}`}><option value="">{placeholder}</option>{options.map(item => <option key={item.id} value={item.id}>{item.name}</option>)}</select></div>
}
