import { CheckIcon } from '@/shared/ui'

// The required learner details and whether each is present (from getLearnerCompletion).
export function LearnerCompletionDetails({ completion, className = '' }) {
  return <ul aria-label="Required learner details" className={`grid gap-x-4 gap-y-2 text-sm sm:grid-cols-2 ${className}`}>
    {completion.fields.map(field => <li key={field.key} data-field={field.key} data-done={field.done} className={`flex min-w-0 items-start gap-2 ${field.done ? 'text-stone-800' : 'text-amber-800'}`}>
      {field.done ? <CheckIcon size="small" className="h-4 w-4 shrink-0 text-green-700" /> : <span aria-hidden="true" className="ml-1 mr-1 h-2 w-2 shrink-0 rounded-full bg-amber-500" />}
      <span className="[overflow-wrap:anywhere]">{field.label} — {field.done ? 'added' : 'missing'}</span>
    </li>)}
  </ul>
}
