import { ROUTES } from '@/shared/config'

function copyWithDocument(url, documentRef) {
  if (!documentRef?.createElement || !documentRef.execCommand) throw new Error('Clipboard is unavailable')
  const input = documentRef.createElement('textarea')
  input.value = url
  input.setAttribute('readonly', '')
  input.style.position = 'fixed'
  input.style.opacity = '0'
  documentRef.body.appendChild(input)
  input.select()
  const copied = documentRef.execCommand('copy')
  documentRef.body.removeChild(input)
  if (!copied) throw new Error('Copy failed')
}

async function copyOpportunityUrl(url, navigatorRef, documentRef) {
  if (navigatorRef?.clipboard?.writeText) {
    try {
      await navigatorRef.clipboard.writeText(url)
      return
    } catch {
      // Try the browser's document copy command when clipboard permission is denied.
    }
  }
  copyWithDocument(url, documentRef)
}

export async function shareOpportunity(opportunityId, title, {
  navigatorRef = globalThis.navigator,
  windowRef = globalThis.window,
  documentRef = globalThis.document,
} = {}) {
  if (!opportunityId || !windowRef?.location?.href) throw new Error('Opportunity URL is unavailable')
  const url = new URL(ROUTES.opportunityDetail(opportunityId), windowRef.location.href).toString()

  if (typeof navigatorRef?.share === 'function') {
    try {
      await navigatorRef.share({ title, url })
      return { status: 'shared', url }
    } catch (error) {
      if (error?.name === 'AbortError') return { status: 'cancelled', url }
    }
  }

  await copyOpportunityUrl(url, navigatorRef, documentRef)
  return { status: 'copied', url }
}
