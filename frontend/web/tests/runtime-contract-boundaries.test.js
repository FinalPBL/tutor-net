import { expect, test, vi, afterEach } from 'vitest'
import { api } from '@/shared/api'
import { createOpportunity } from '@/features/create-tutor-request/api/createOpportunity'
import { uploadMedia } from '@/features/create-post/api/uploadMedia'
import { createPost } from '@/features/create-post/model/createPost'

test('Marketplace create adapter rejects unmapped catalog input outside tests', async () => {
  await expect(createOpportunity({}, { mode: 'development' })).rejects.toMatchObject({ code: 'INVALID_CATALOG_ID' })
})

afterEach(() => vi.restoreAllMocks())

test('social content publication propagates the real API failure instead of local success', async () => {
  vi.spyOn(api, 'post').mockRejectedValue(new Error('Gateway unavailable'))
  await expect(createPost({ id: 'user' }, { content: 'hello' })).rejects.toThrow('Gateway unavailable')
})

test('social content upload propagates the real upload-url failure instead of local success', async () => {
  vi.spyOn(api, 'post').mockRejectedValue(new Error('Gateway unavailable'))
  await expect(uploadMedia({ name: 'photo.jpg', size: 1, type: 'image/jpeg' })).rejects.toThrow('Gateway unavailable')
})
