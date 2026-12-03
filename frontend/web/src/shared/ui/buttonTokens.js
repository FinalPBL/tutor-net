const VARIANTS = {
  outline: 'border border-stone-300 bg-white text-stone-700 hover:bg-stone-50 disabled:border-stone-300 disabled:text-stone-400 disabled:hover:bg-transparent',
  neutral: 'border border-stone-300 bg-white text-stone-700 hover:bg-stone-50 disabled:opacity-50',
  solid: 'border border-primary bg-primary text-white hover:bg-primary-dark disabled:border-stone-300 disabled:bg-stone-300 disabled:hover:bg-stone-300',
}
const SIZES = {
  profile: 'min-h-10 px-3 py-2 text-sm',
  icon: 'h-10 w-10 shrink-0 p-2 text-sm',
  xs: 'px-3 py-1 text-xs',
  sm: 'px-3 py-1 text-sm',
  md: 'px-5 py-1.5 text-sm',
}

// Shared by native buttons and navigation links; preserves existing geometry.
export function getPillButtonClassName({ variant = 'outline', size = 'sm', className = '' } = {}) {
  return `rounded-lg font-semibold transition-colors disabled:cursor-not-allowed focus-visible:outline-2 focus-visible:outline-offset-2 focus-visible:outline-primary ${VARIANTS[variant]} ${SIZES[size]} ${className}`
}
