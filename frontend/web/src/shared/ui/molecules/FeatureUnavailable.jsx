import { Card } from '@/shared/ui/atoms'

// A feature whose Backend is not available yet. Says so plainly instead of showing sample data,
// keeps the page's structure, and can offer one real next step. Nothing here is simulated.
export function FeatureUnavailable({ title, children, icon = null, action = null, compact = false, headingLevel = 2, showBadge = true }) {
  const Heading = `h${headingLevel}`
  return (
    <Card padding={compact ? 'compact' : undefined} className={compact ? '' : 'py-10 text-center'}>
      <div data-feature-unavailable>
        {icon && !compact && <span aria-hidden="true" className="inline-flex rounded-full bg-primary/10 p-4 text-primary">{icon}</span>}
        <Heading className={`${compact ? 'text-base' : 'mt-4 text-lg'} font-semibold text-stone-900`}>{title}</Heading>
        <p className={`${compact ? 'mt-1' : 'mx-auto mt-2 max-w-md'} text-sm leading-relaxed text-stone-600`}>{children}</p>
        {showBadge && <p className={`${compact ? 'mt-2' : 'mt-3'} inline-flex rounded-full bg-amber-50 px-3 py-1 text-xs font-semibold text-amber-800`}>Not available yet</p>}
        {action && <div className={compact ? 'mt-3' : 'mt-5'}>{action}</div>}
      </div>
    </Card>
  )
}
