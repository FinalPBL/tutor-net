export const HOME_LAYOUT_TOKENS = Object.freeze({
  sideWidth: '300px',
  gap: 'gap-4',
  grid: 'lg:grid-cols-[300px_minmax(0,1fr)_300px]',
  rhythm: 'space-y-4',
  rail: 'sticky top-[var(--home-sidebar-top)] hidden lg:block self-start space-y-4',
  railScroll: 'max-h-[calc(100vh-var(--home-sidebar-top))] overflow-y-auto pb-6 [scrollbar-width:thin] [&::-webkit-scrollbar]:w-1.5 [&::-webkit-scrollbar-thumb]:rounded-full [&::-webkit-scrollbar-thumb]:bg-stone-300',
  center: 'min-w-0 space-y-4',
  slot: 'min-h-px',
})
