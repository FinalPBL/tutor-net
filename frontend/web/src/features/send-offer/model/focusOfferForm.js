export function focusOfferForm(element) {
  if (!element) return
  element.scrollIntoView?.({ behavior: 'smooth', block: 'center' })
  element.querySelector('input, textarea, button')?.focus({ preventScroll: true })
}
