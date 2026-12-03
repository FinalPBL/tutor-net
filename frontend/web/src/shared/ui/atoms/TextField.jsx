// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { useId, useState } from 'react'
import { FILTER_CONTROL_TOKENS, TEXT_FIELD_SIZES, TEXT_FIELD_TOGGLE_SIZES } from '@/shared/ui/filterControlTokens'
import { EyeIcon } from '@/shared/ui/icons/EyeIcon'

export function TextField({ id, label, type = 'text', hint, error, className = '', required, suffix, size = 'default', 'aria-describedby': describedBy, 'aria-invalid': invalid, ...props }) {
  const generatedId = useId()
  const inputId = id ?? generatedId
  const messageId = error ? `${generatedId}-error` : hint ? `${generatedId}-hint` : undefined
  const description = [describedBy, messageId].filter(Boolean).join(' ') || undefined
  const [show, setShow] = useState(false)
  const isPassword = type === 'password'

  return (
    <div className={`flex flex-col ${className}`}>
      <label htmlFor={inputId} className={`mb-2 font-medium ${size === 'filter' ? FILTER_CONTROL_TOKENS.subLabel : 'text-sm'}`}>{label}{required && <span className="ml-1 text-red-600">*</span>}</label>

      <div className="relative">
        <input
          id={inputId}
          required={required}
          type={isPassword && show ? 'text' : type}
          aria-invalid={error ? true : invalid ?? false}
          aria-describedby={description}
          className={
            TEXT_FIELD_SIZES[size] + ' w-full rounded-lg border bg-white px-3.5 placeholder:text-neutral-600 ' +
            'focus:outline-none focus:ring-2 disabled:cursor-not-allowed disabled:bg-stone-100 disabled:text-neutral-500 ' +
            (isPassword ? 'pr-11 ' : '') +
            (error
              ? 'border-red-500 focus:ring-red-500'
              : 'border-neutral-400 focus:ring-primary')
          }
          {...props}
        />
        {suffix && <span className="pointer-events-none absolute right-3 top-1/2 -translate-y-1/2 text-sm text-neutral-500">{suffix}</span>}
        {isPassword && (
          <button
            type="button"
            disabled={props.disabled}
            onClick={() => setShow((v) => !v)}
            aria-label={show ? 'Hide password' : 'Show password'}
            className={`absolute right-0 top-0 grid ${TEXT_FIELD_TOGGLE_SIZES[size]} cursor-pointer disabled:cursor-not-allowed disabled:opacity-60 place-items-center text-neutral-500 hover:text-neutral-800 focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary`}
          >
            <EyeIcon off={show} />
          </button>
        )}
      </div>

      {error ? (
        <p id={messageId} className="mt-1.5 text-xs text-red-600">{error}</p>
      ) : (
        hint && <p id={messageId} className="mt-1.5 text-xs text-neutral-500">{hint}</p>
      )}
    </div>
  )
}