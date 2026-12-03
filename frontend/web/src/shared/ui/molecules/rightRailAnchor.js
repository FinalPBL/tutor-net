// Where the Shared Layout's right sidebar sits (pageLayout.css + PageContainer), for header popovers
// that should cover that rail and never the center column. Mirrors:
//   .home-layout > .page-container  max-width 1600px, centered, px-4 (sm: px-6), md: py-6, gap 1rem
//   ≥ 1024: --page-sidebar-width = max(220px, (content − 2rem) / 4.55)  (three columns)
//   768–1023: side track = max(220px, (content − 1rem) / 4)              (1fr : 3fr)
const MAX_WIDTH = 1600
const GAP = 16
const RAIL_TOP = 24 // md:py-6
const RAIL_BOTTOM = 24 // --sidebar-available-height = 100dvh − navbar − 3rem

export function rightRailGeometry(viewportWidth) {
  const width = Math.min(viewportWidth, MAX_WIDTH)
  const padding = viewportWidth >= 640 ? 24 : 16
  const content = width - padding * 2
  const side = Math.max(220, viewportWidth >= 1024 ? (content - GAP * 2) / 4.55 : (content - GAP) / 4)
  const right = (viewportWidth - width) / 2 + width - padding
  return { left: right - side, width: side }
}

// Fixed-position box for the popover: the rendered right rail when the page has one beside the
// center column, otherwise the standard rail position (two-column pages, Messaging). The top is the
// rail's top under the navbar; the height is natural, capped by the viewport.
export function rightRailAnchor({ viewportWidth, viewportHeight, navbarBottom, rail = null }) {
  const standard = rightRailGeometry(viewportWidth)
  const box = rail && viewportWidth >= 1024 && rail.width > 0 ? { left: rail.left, width: rail.width } : standard
  const top = navbarBottom + RAIL_TOP
  return { position: 'fixed', top, left: Math.round(box.left), width: Math.round(box.width), maxHeight: Math.max(160, viewportHeight - top - RAIL_BOTTOM) }
}
