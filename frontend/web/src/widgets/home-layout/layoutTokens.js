export const HOME_LAYOUT_TOKENS = Object.freeze({
  headerHeight: '4rem',
  columnGap: '1rem',
  stickyTop: 'var(--home-header-height)',
  container: 'w-full',
  maxWidth: 'max-w-[1600px]',
  outerPadding: '[padding-inline:clamp(16px,2vw,32px)]',
  sideWidth: 'clamp(220px,20vw,320px)',
  centerMinWidth: '480px',
  centerMaxWidth: '800px',
  gap: 'gap-4',
  grid: 'min-[768px]:grid-cols-[minmax(220px,1fr)_minmax(0,3fr)] min-[1024px]:grid-cols-[minmax(220px,1fr)_minmax(0,2fr)_minmax(220px,1fr)]',
  rhythm: 'space-y-4',
  sidebarColumn: 'flex flex-col gap-4',
  // FIX-15: a rail is only as tall as its content (self-start), so `sticky` really pins it below the
  // navbar while the page scrolls the center. A rail taller than the viewport scrolls on its own
  // (railScroll), with a thin scrollbar shown only when needed.
  rail: 'min-[768px]:self-start',
  leftRail: 'order-3 min-[768px]:order-none min-[768px]:sticky min-[768px]:top-[var(--home-rail-top)]',
  rightRail: 'order-2 min-[768px]:col-start-2 min-[768px]:row-start-2 min-[1024px]:col-start-3 min-[1024px]:row-start-1 min-[1024px]:sticky min-[1024px]:top-[var(--home-rail-top)]',
  // -m-1 p-1 keeps focus rings and card shadows visible inside the scroll box without moving content.
  leftRailScroll: '-m-1 p-1 min-[768px]:max-h-[var(--home-rail-max-height)] min-[768px]:overflow-y-auto min-[768px]:overscroll-contain [scrollbar-width:thin]',
  rightRailScroll: '-m-1 p-1 min-[1024px]:max-h-[var(--home-rail-max-height)] min-[1024px]:overflow-y-auto min-[1024px]:overscroll-contain [scrollbar-width:thin]',
  railMask: 'relative before:pointer-events-none before:absolute before:-inset-x-[var(--home-column-gap)] before:top-0 before:bottom-0 before:z-[-1] before:bg-stone-100',
  applicationRail: 'min-h-0 flex-col gap-4 min-[768px]:sticky min-[768px]:top-[var(--home-header-height)] min-[768px]:flex min-[768px]:h-[calc(100vh-var(--home-header-height)-var(--home-column-gap)*2)] max-[767px]:static max-[767px]:h-auto [&>*:first-child]:shrink-0 [&>*:last-child]:min-h-0 [&>*:last-child]:flex-1',
  sideCardContainer: 'w-full min-w-0',
  center: 'min-w-0 w-full space-y-4',
  slot: 'min-h-px',
  stickyBlock: 'sticky top-[var(--home-header-height)] z-20 bg-stone-100',
  toolbar: 'border-b border-stone-200 bg-stone-100',
  toolbarShadow: 'shadow-[0_8px_8px_-8px_var(--toolbar-shadow-color)]',
  collapsedHeader: 'sticky top-[var(--home-header-height)] z-20 bg-stone-100',
})
