import { afterEach, describe, expect, test, vi } from 'vitest'
import { api } from '@/shared/api'
import { publishSocialPost } from '@/entities/post/api/postApi'
import { uploadMedia } from '@/features/create-post/api/uploadMedia'

afterEach(() => vi.restoreAllMocks())

describe('Social Content adapters', () => {
  test('publishes a post using the server DTO and uploaded object key', async () => {
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: { id: 'post-1', content: 'hello' } })

    await expect(publishSocialPost({ content: 'hello', attachments: [{ objectKey: 'social-content/user-1/photo.jpg' }] }))
      .resolves.toEqual({ id: 'post-1', content: 'hello' })

    expect(post).toHaveBeenCalledWith('/api/v1/posts', {
      content: 'hello',
      imageObjectKey: 'social-content/user-1/photo.jpg',
    })
  })

  test('rejects more than one image instead of inventing a multi-image payload', async () => {
    await expect(publishSocialPost({ content: 'hello', attachments: [{ objectKey: 'one' }, { objectKey: 'two' }] }))
      .rejects.toMatchObject({ code: 'UNSUPPORTED_ATTACHMENT_COUNT' })
  })

  test('rejects unsupported connections-only visibility instead of silently publishing publicly', async () => {
    await expect(publishSocialPost({ content: 'hello', visibility: 'CONNECTIONS' }))
      .rejects.toMatchObject({ code: 'UNSUPPORTED_POST_VISIBILITY' })
  })

  test('requests a signed upload URL then puts the file directly to it', async () => {
    const post = vi.spyOn(api, 'post').mockResolvedValue({ data: {
      objectKey: 'social-content/user-1/photo.jpg',
      url: 'https://storage.example/upload',
      contentType: 'image/jpeg',
      expiresIn: 300,
    } })
    const put = vi.spyOn(globalThis, 'fetch').mockResolvedValue({ ok: true })
    const file = { type: 'image/jpeg', size: 12 }

    await expect(uploadMedia(file)).resolves.toEqual({
      objectKey: 'social-content/user-1/photo.jpg',
      url: 'https://storage.example/upload',
      contentType: 'image/jpeg',
      type: 'image/jpeg',
      size: 12,
      name: undefined,
      expiresIn: 300,
    })

    expect(post).toHaveBeenCalledWith('/api/v1/images/upload-url', { contentType: 'image/jpeg', contentLength: 12 }, { signal: undefined })
    expect(put).toHaveBeenCalledWith('https://storage.example/upload', {
      method: 'PUT',
      body: file,
      headers: { 'Content-Type': 'image/jpeg' },
      signal: undefined,
    })
  })
})
