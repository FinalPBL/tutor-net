import { useId } from 'react'
import { handleTabKeyDown } from '@/shared/utils/tabKeyboard'
import { FEED_TABS } from '@/widgets/home-feed/model/feedTabs'
import { HOME_STYLES } from '@/shared/ui/homeStyles'

export function FeedTabs({ selectedTab, onChange, panelId }) {
  const id = useId()
  return (
    <div onKeyDown={handleTabKeyDown} role="tablist" aria-label="Feed filters" className={`${HOME_STYLES.feedTabs} flex min-w-0 overflow-x-auto border-b border-stone-200`}>
      {FEED_TABS.map(tab => (
        <button
          key={tab.id}
          type="button"
          role="tab"
          id={`${id}-${tab.id}`}
          aria-controls={panelId}
          aria-selected={selectedTab === tab.id}
          tabIndex={selectedTab === tab.id ? 0 : -1}
          onClick={() => onChange(tab.id)}
          className={`${HOME_STYLES.feedTab} min-w-max flex-1 border-b-2 px-3 py-2 text-sm font-medium focus-visible:outline-2 focus-visible:outline-offset-[-2px] focus-visible:outline-primary ${
            selectedTab === tab.id
              ? 'border-transparent bg-primary/5 text-primary'
              : 'border-transparent text-stone-500 hover:bg-stone-50 hover:text-stone-900'
          }`}
        >
          {tab.label}
        </button>
      ))}
    </div>
  )
}
