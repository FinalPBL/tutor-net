import { useId } from 'react'
// The test renderer uses the classic JSX runtime.
// eslint-disable-next-line no-unused-vars
import React from 'react'
import { TextField } from '@/shared/ui'

import { formatBudgetInput } from '@/features/opportunity-filter/model/formatBudgetInput'

const BUDGET_FIELD_CLASS = 'min-w-0 [&_label]:whitespace-nowrap [&_input]:min-w-0 [&_input]:pr-8'

export function PriceRangeInput({ min, max, onChange, error, idPrefix = '' }) {
  const errorId = useId()
  return (
    <fieldset>
      <legend className="sr-only">Budget range</legend>
      <div className="grid min-w-0 grid-cols-1 sm:grid-cols-2 lg:grid-cols-1 gap-2">
        <TextField size="filter" id={`${idPrefix}budget-min`} aria-invalid={Boolean(error)} aria-describedby={error ? errorId : undefined} label="Min" type="text" inputMode="numeric" value={formatBudgetInput(min)} onChange={event => onChange('budgetMin', event.target.value.replaceAll(',', '').replace(/\D/g, ''))} suffix="₫" className={BUDGET_FIELD_CLASS} />
        <TextField size="filter" id={`${idPrefix}budget-max`} aria-invalid={Boolean(error)} aria-describedby={error ? errorId : undefined} label="Max" type="text" inputMode="numeric" value={formatBudgetInput(max)} onChange={event => onChange('budgetMax', event.target.value.replaceAll(',', '').replace(/\D/g, ''))} suffix="₫" className={BUDGET_FIELD_CLASS} />
      </div>
      {error && <p id={errorId} role="alert" className="mt-2 text-xs text-red-600">{error}</p>}
    </fieldset>
  )
}
