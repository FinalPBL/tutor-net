// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React, { useId, useMemo, useRef, useState } from 'react'
import { matchesFoldedText } from '@/shared/utils'
import { TEXT_FIELD_SIZES, FILTER_CONTROL_TOKENS } from '@/shared/ui/filterControlTokens'
import { CloseIcon } from '@/shared/ui/icons'

// A select with a search box (ARIA combobox + listbox). Only listed options can be chosen; typing
// filters them ignoring Vietnamese diacritics ("cau giay" finds "Cầu Giấy"). options: [{ value, label, hint? }].
export function SearchableSelect({
  id, label, value, options, onChange, onBlur, required = false, placeholder = 'Search…', disabled = false,
  error, hint, emptyText = 'No matches', clearable = false, size = 'default', className = '',
}) {
  const generated = useId()
  const inputId = id ?? generated
  const listId = `${inputId}-listbox`
  const messageId = error ? `${inputId}-error` : hint ? `${inputId}-hint` : undefined
  const [open, setOpen] = useState(false)
  const [query, setQuery] = useState('')
  const [active, setActive] = useState(0)
  const listRef = useRef(null)
  const selected = options.find(option => option.value === value)
  const filtered = useMemo(() => options.filter(option => matchesFoldedText(option.label, query)), [options, query])

  const close = () => { setOpen(false); setQuery('') }
  const choose = option => { if (option.value !== value) onChange(option.value); close() }
  const show = index => {
    setActive(index)
    listRef.current?.querySelector(`[data-index="${index}"]`)?.scrollIntoView?.({ block: 'nearest' })
  }
  const onKeyDown = event => {
    if (event.key === 'ArrowDown' || event.key === 'ArrowUp') {
      event.preventDefault()
      if (!open) { setOpen(true); setActive(0); return }
      if (filtered.length) show((active + (event.key === 'ArrowDown' ? 1 : -1) + filtered.length) % filtered.length)
    } else if (event.key === 'Enter' && open) {
      event.preventDefault()
      if (filtered[active]) choose(filtered[active])
    } else if (event.key === 'Escape' && open) {
      event.preventDefault()
      close()
    }
  }

  const isFilter = size === 'filter'
  return (
    <div className={`flex flex-col ${className}`}>
      <label htmlFor={inputId} className={`mb-2 font-medium ${isFilter ? FILTER_CONTROL_TOKENS.subLabel : 'text-sm'}`}>{label}{required && <span className="ml-1 text-red-600">*</span>}</label>
      <div className="relative">
        <input
          id={inputId}
          type="text"
          role="combobox"
          autoComplete="off"
          aria-autocomplete="list"
          aria-expanded={open}
          aria-controls={listId}
          aria-activedescendant={open && filtered[active] ? `${listId}-${active}` : undefined}
          aria-required={required || undefined}
          aria-invalid={error ? true : undefined}
          aria-describedby={messageId}
          disabled={disabled}
          placeholder={selected ? selected.label : placeholder}
          value={open ? query : selected?.label ?? ''}
          onFocus={() => { setOpen(true); setActive(0) }}
          onClick={() => setOpen(true)}
          onChange={event => { setQuery(event.target.value); setOpen(true); setActive(0) }}
          onKeyDown={onKeyDown}
          onBlur={() => { close(); onBlur?.() }}
          className={`${TEXT_FIELD_SIZES[size]} w-full rounded-lg border bg-white px-3.5 ${clearable && selected ? 'pr-10' : ''} placeholder:text-neutral-600 focus:outline-none focus:ring-2 disabled:cursor-not-allowed disabled:bg-stone-100 disabled:text-neutral-500 ${error ? 'border-red-500 focus:ring-red-500' : 'border-neutral-400 focus:ring-primary'}`}
        />
        {clearable && selected && !disabled && (
          <button type="button" aria-label={`Clear ${label}`} onMouseDown={event => event.preventDefault()} onClick={() => { onChange(''); close() }}
            className="absolute right-2 top-1/2 -translate-y-1/2 rounded p-1 text-stone-500 hover:text-primary">
            <CloseIcon className="h-4 w-4" />
          </button>
        )}
        {open && (
          <ul id={listId} ref={listRef} role="listbox" aria-label={label}
            className="absolute z-30 mt-1 max-h-64 w-full overflow-y-auto rounded-lg border border-stone-200 bg-white py-1 text-sm shadow-lg">
            {filtered.length === 0 && <li className="px-3.5 py-2 text-stone-500">{emptyText}</li>}
            {filtered.map((option, index) => (
              <li key={option.value} id={`${listId}-${index}`} data-index={index} role="option" aria-selected={option.value === value}
                onMouseDown={event => event.preventDefault()} onMouseEnter={() => setActive(index)} onClick={() => choose(option)}
                className={`flex cursor-pointer items-center justify-between gap-2 px-3.5 py-2 ${index === active ? 'bg-stone-100' : ''} ${option.value === value ? 'font-semibold text-primary' : 'text-neutral-800'}`}>
                <span>{option.label}</span>
                {option.hint && <span className="text-xs font-normal text-stone-500">{option.hint}</span>}
              </li>
            ))}
          </ul>
        )}
      </div>
      {error ? <p id={messageId} className="mt-1.5 text-xs text-red-600">{error}</p>
        : hint && <p id={messageId} className="mt-1.5 text-xs text-stone-500">{hint}</p>}
    </div>
  )
}
