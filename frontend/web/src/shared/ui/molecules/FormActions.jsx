const ACTION_LABELS = {
  skip: 'Skip for now',
  submitting: 'Submitting…',
}

const BUTTON_BASE = 'h-12 rounded-full px-5 text-sm font-medium transition focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-60'
const BUTTON_STYLES = {
  primary: `${BUTTON_BASE} w-full bg-primary text-white hover:bg-primary-dark`,
  skip: 'mt-4 block w-full rounded text-center text-sm text-primary underline hover:text-primary-dark focus-visible:outline-none focus-visible:ring-2 focus-visible:ring-primary focus-visible:ring-offset-2 disabled:cursor-not-allowed disabled:opacity-60',
}

export function FormActions({ primaryLabel, isSubmitting = false, onSkip }) {
  let label = primaryLabel
  if (isSubmitting) label = ACTION_LABELS.submitting

  return (
    <div aria-busy={isSubmitting}>
      <button type="submit" disabled={isSubmitting} className={BUTTON_STYLES.primary}>{label}</button>
      <button type="button" onClick={onSkip} disabled={isSubmitting} className={BUTTON_STYLES.skip}>{ACTION_LABELS.skip}</button>
    </div>
  )
}
