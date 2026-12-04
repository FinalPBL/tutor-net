import { mockDelay } from '@/shared/utils/mockDelay'
import { MOCK_UPLOAD_PROGRESS, MOCK_UPLOAD_STEP_MS } from '@/features/create-post/model/constants'

// Replace this mock transport with presigned-URL acquisition and upload later.
export async function uploadMedia(file, { url, onProgress, signal, mode = import.meta.env?.MODE } = {}) {
  if (mode !== 'test') throw Object.assign(new Error('Social content media upload is unavailable until the service upload contract is integrated.'), { code: 'SOCIAL_CONTENT_API_UNAVAILABLE' })
  for (const progress of MOCK_UPLOAD_PROGRESS) {
    await mockDelay(MOCK_UPLOAD_STEP_MS)
    signal?.throwIfAborted()
    onProgress?.(progress)
  }
  return { id: crypto.randomUUID(), name: file.name, size: file.size, type: file.type, url }
}
