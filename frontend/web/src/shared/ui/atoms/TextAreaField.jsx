import { useId } from 'react'

export function TextAreaField({ id, label, required, inputClassName = '', hint, error, 'aria-describedby': describedBy, 'aria-invalid': invalid, ...props }) {
  const generatedId = useId()
  const inputId = id ?? generatedId
  const messageId = error ? `${generatedId}-error` : hint ? `${generatedId}-hint` : undefined
  const description = [describedBy, messageId].filter(Boolean).join(' ') || undefined
  return <div>
    <label htmlFor={inputId} className="mb-2 block text-sm font-medium">{label}{required && <span className="ml-1 text-red-600">*</span>}</label>
    <textarea id={inputId} required={required} {...props} aria-invalid={error ? true : invalid ?? false} aria-describedby={description} className={`w-full resize-none rounded-lg border ${error ? 'border-red-500 focus:ring-red-500' : 'border-neutral-400 focus:ring-primary'} bg-white px-3.5 py-3 text-sm placeholder:text-neutral-600 focus:outline-none focus:ring-2 disabled:cursor-not-allowed disabled:bg-stone-100 disabled:text-neutral-500 ${inputClassName}`} />
    {error ? <p id={messageId} className="mt-1.5 text-xs text-red-600">{error}</p> : hint && <p id={messageId} className="mt-1.5 text-xs text-neutral-500">{hint}</p>}
  </div>
}
