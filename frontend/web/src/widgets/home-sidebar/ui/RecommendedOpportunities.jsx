import { getOpportunityViewState } from '@/entities/opportunity'
import { formatPriceRange, formatTeachingMode, useToggle } from '@/shared/utils'
import { APPLICATION_TOKENS, BookIcon, Card, HOME_STYLES, OpportunityActionButton, PinIcon, OfferStatusBadge, OpportunityTitle } from '@/shared/ui'

const COLLAPSED_COUNT = 2
export function RecommendedOpportunities({ opportunities, applications, onApply, title = 'Recommended Opportunities', showPricingContext = false }) {
  const [isExpanded, toggleExpanded] = useToggle()
  const visibleItems = isExpanded ? opportunities : opportunities.slice(0, COLLAPSED_COUNT)


  return (
    <div className={`${APPLICATION_TOKENS.sideCard} w-full min-w-0`}><Card padding="compact">
      <h2 className={`${HOME_STYLES.cardTitle} truncate`} title={title}>{title}</h2>
      <ul className={HOME_STYLES.itemList}>
        {visibleItems.map((item) => {
          const offer = applications.find(application => application.opportunityId === item.id)
          const viewState = getOpportunityViewState(item, offer)

          return (
            <li key={item.id} className="min-w-0 text-sm leading-relaxed">
              <OpportunityTitle title={item.title} />
              {viewState.badgeStatus && <div className="mt-1"><OfferStatusBadge status={viewState.badgeStatus} /></div>}
              <div className="mt-2 grid min-w-0 grid-cols-[auto_minmax(0,1fr)_auto] items-center gap-2.5">
                <span className="flex h-10 w-10 shrink-0 items-center justify-center rounded-lg bg-stone-100 text-green-700">
                  <BookIcon className="h-6 w-6" />
                </span>
                <div className="min-w-0 flex-1">
                  <p className={"flex items-center gap-1 " + HOME_STYLES.secondary}>
                    <PinIcon className="h-3.5 w-3.5 shrink-0 text-red-600" />
                    <span className="truncate" title={item.location}>{item.location}</span>
                  </p>
                  <p className="text-sm text-stone-700">{showPricingContext && <span>Budget: </span>}{formatPriceRange(item.rate)}</p>
                  {showPricingContext && <p className="text-xs text-stone-500">{formatTeachingMode(item.teachingMode)}</p>}
                </div>
                <span className="shrink-0"><OpportunityActionButton action={viewState.action} variant="outline" onApply={() => onApply(item)} /></span>
              </div>
            </li>
          )
        })}
      </ul>
      <button
        type="button"
        onClick={toggleExpanded}
        className={HOME_STYLES.footerAction}
      >
        {isExpanded ? 'Show less ▴' : 'Show more ▾'}
      </button>
    </Card></div>
  )
} 