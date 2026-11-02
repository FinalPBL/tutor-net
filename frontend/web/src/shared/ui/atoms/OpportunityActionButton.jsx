const ACTION_VARIANTS = Object.freeze({
  solid: 'border-primary bg-primary text-white hover:bg-primary-dark',
  outline: 'border-primary text-primary hover:bg-primary/5',
  muted: 'border-stone-300 bg-stone-100 text-stone-500',
})

export function OpportunityActionButton({ action, onApply, variant }) {
  const actionVariant = variant ?? action.variant

  if (action.type === 'none') return null
  if (action.type === 'label') {
    return <span className={`text-sm ${action.className}`}>{action.label}</span>
  }

  return (
    <button
      type="button"
      className={`rounded-full border px-3 py-1 text-xs font-semibold transition-colors disabled:cursor-not-allowed disabled:opacity-60 disabled:pointer-events-none focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary ${ACTION_VARIANTS[actionVariant]}`}
      disabled={action.disabled}
      onClick={action.disabled ? undefined : onApply}
    >
      {action.label}
    </button>
  )
}
