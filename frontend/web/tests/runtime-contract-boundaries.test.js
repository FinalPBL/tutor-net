import { expect, test } from 'vitest'
import { createOpportunity } from '@/features/create-tutor-request/api/createOpportunity'
import { uploadMedia } from '@/features/create-post/api/uploadMedia'
import { createPost } from '@/features/create-post/model/createPost'

test('Marketplace create adapter reports the unresolved contract gap outside tests', async () => {
  await expect(createOpportunity({}, { mode: 'development' })).rejects.toMatchObject({ code: 'BACKEND_CONTRACT_GAP' })
})

test('unsupported social content adapters do not report local mock success', async () => {
  await expect(uploadMedia({ name: 'photo.jpg', size: 1, type: 'image/jpeg' }, { mode: 'development' })).rejects.toMatchObject({ code: 'SOCIAL_CONTENT_API_UNAVAILABLE' })
  await expect(createPost({ id: 'user' }, { content: 'hello', mode: 'development' })).rejects.toMatchObject({ code: 'SOCIAL_CONTENT_API_UNAVAILABLE' })
})
