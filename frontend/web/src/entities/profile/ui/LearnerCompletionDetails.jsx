import { CheckIcon } from '@/shared/ui'

// The required learner details and whether each is present (from getLearnerCompletion).
export function LearnerCompletionDetails({ completion, className = '' }) {
  return <ul aria-label="Required learner details" className={`space-y-1 text-sm ${className}`}>
    {completion.fields.map(field => <li key={field.key} data-field={field.key} data-done={field.done} className={`flex items-center gap-2 ${field.done ? 'text-stone-800' : 'text-amber-800'}`}>
      {field.done ? <CheckIcon size="small" className="h-4 w-4 shrink-0 text-green-700" /> : <span aria-hidden="true" className="ml-1 mr-1 h-2 w-2 shrink-0 rounded-full bg-amber-500" />}
      <span>{field.label} — {field.done ? 'added' : 'missing'}</span>
    </li>)}
  </ul>
}
