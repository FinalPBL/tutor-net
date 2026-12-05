import { api } from '@/shared/api'

export async function uploadMedia(file, { onProgress, signal } = {}) {
  const { data } = await api.post('/api/v1/images/upload-url', { contentType: file.type, contentLength: file.size }, { signal })
  if (!data?.objectKey || !data?.url || data.contentType !== file.type) throw new Error('Social Content upload returned an invalid upload contract.')
  const response = await fetch(data.url, { method: 'PUT', body: file, headers: { 'Content-Type': data.contentType }, signal })
  if (!response.ok) throw new Error(`Image upload failed (${response.status}).`)
  onProgress?.(100)
  return { objectKey: data.objectKey, url: data.url, contentType: data.contentType, type: file.type, size: file.size, expiresIn: data.expiresIn }
}
