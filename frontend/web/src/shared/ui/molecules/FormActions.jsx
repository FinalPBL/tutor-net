import { getPillButtonClassName } from '@/shared/ui/buttonTokens'

const ACTION_LABELS = {
  skip: 'Skip for now',
  submitting: 'Submitting…',
}

const BUTTON_STYLES = {
  primary: getPillButtonClassName({ variant: 'solid', size: 'profile', className: 'min-h-11 w-full' }),
  skip: getPillButtonClassName({ variant: 'neutral', size: 'profile', className: 'mt-3 min-h-11 w-full' }),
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
