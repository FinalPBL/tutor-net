const VARIANTS = {
  outline: 'border border-primary text-primary hover:bg-primary/5 disabled:border-stone-300 disabled:text-stone-400 disabled:hover:bg-transparent',
  solid: 'border border-primary bg-primary text-white hover:bg-primary-dark disabled:border-stone-300 disabled:bg-stone-300 disabled:hover:bg-stone-300',
}
const SIZES = {
  xs: 'px-3 py-1 text-xs',
  sm: 'px-3 py-1 text-sm',
  md: 'px-5 py-1.5 text-sm',
}

// Shared by native buttons and navigation links; preserves existing geometry.
export function getPillButtonClassName({ variant = 'outline', size = 'sm', className = '' } = {}) {
  return `rounded-full font-semibold transition-colors disabled:cursor-not-allowed focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary ${VARIANTS[variant]} ${SIZES[size]} ${className}`
}
