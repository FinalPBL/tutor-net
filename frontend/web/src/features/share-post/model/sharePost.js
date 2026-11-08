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

async function copyPostUrl(url, navigatorRef, documentRef) {
  if (navigatorRef?.clipboard?.writeText) {
    try {
      await navigatorRef.clipboard.writeText(url)
      return
    } catch {
      // Fall back when clipboard permission is denied.
    }
  }
  copyWithDocument(url, documentRef)
}

export async function sharePost(postId, title, {
  navigatorRef = globalThis.navigator,
  windowRef = globalThis.window,
  documentRef = globalThis.document,
} = {}) {
  if (!postId || !windowRef?.location?.href) throw new Error('Post URL is unavailable')
  const url = new URL(`${windowRef.location.pathname}${windowRef.location.search}#post-${postId}`, windowRef.location.href).toString()

  if (typeof navigatorRef?.share === 'function') {
    try {
      await navigatorRef.share({ title, url })
      return { status: 'shared', url }
    } catch (error) {
      if (error?.name === 'AbortError') return { status: 'cancelled', url }
    }
  }

  await copyPostUrl(url, navigatorRef, documentRef)
  return { status: 'copied', url }
}
