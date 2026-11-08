const positions = new Map()
const TOP = 0

export function savePageScroll(key, position = window.scrollY) {
  positions.set(key, position)
}

export function restorePageScroll(key, scrollTo = options => window.scrollTo(options)) {
  scrollTo({ top: positions.get(key) ?? TOP, left: TOP, behavior: 'instant' })
}
