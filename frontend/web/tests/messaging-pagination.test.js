import { afterEach, describe, expect, test, vi } from 'vitest'
import { api } from '@/shared/api'
import { listConversations } from '@/entities/conversation/api/messagingApi'

afterEach(() => vi.restoreAllMocks())

describe('Messaging conversation pagination', () => {
  test('drains 21 raw-array conversations with the default page size and preserves order while deduplicating', async () => {
    const firstPage = Array.from({ length: 20 }, (_, index) => ({ id: `conversation-${String(index).padStart(2, '0')}` }))
    const twentyFirst = { id: 'conversation-20' }
    const signal = new AbortController().signal
    const get = vi.spyOn(api, 'get')
      .mockResolvedValueOnce({ data: firstPage })
      .mockResolvedValueOnce({ data: [firstPage[19], twentyFirst] })

    await expect(listConversations({ signal })).resolves.toEqual([...firstPage, twentyFirst])
    expect(get.mock.calls.map(([, config]) => config)).toEqual([
      { params: { page: 0, size: 20 }, signal },
      { params: { page: 1, size: 20 }, signal },
    ])
  })

  test('aborts a pending page-one request without returning a partial collection', async () => {
    const controller = new AbortController()
    let resolvePageOneStarted
    const pageOneStarted = new Promise(resolve => { resolvePageOneStarted = resolve })
    const get = vi.spyOn(api, 'get')
      .mockResolvedValueOnce({ data: Array.from({ length: 20 }, (_, index) => ({ id: `conversation-${index}` })) })
      .mockImplementationOnce((_path, { signal }) => new Promise((_resolve, reject) => {
        signal.addEventListener('abort', () => reject(Object.assign(new Error('request aborted'), { name: 'AbortError' })), { once: true })
        resolvePageOneStarted()
      }))
    const pending = listConversations({ signal: controller.signal })
    await pageOneStarted
    controller.abort()

    await expect(pending).rejects.toMatchObject({ name: 'AbortError' })
    expect(get.mock.calls.map(([, config]) => config)).toEqual([
      { params: { page: 0, size: 20 }, signal: controller.signal },
      { params: { page: 1, size: 20 }, signal: controller.signal },
    ])
  })

  test('does not return a partial collection when a later page fails', async () => {
    const firstPage = Array.from({ length: 20 }, (_, index) => ({ id: `conversation-${index}` }))
    const failure = new Error('page one unavailable')
    const get = vi.spyOn(api, 'get')
      .mockResolvedValueOnce({ data: firstPage })
      .mockRejectedValueOnce(failure)

    await expect(listConversations()).rejects.toBe(failure)
    expect(get.mock.calls.map(([, config]) => config.params)).toEqual([
      { page: 0, size: 20 }, { page: 1, size: 20 },
    ])
  })

  test('traverses the bounded raw-array contract, keeps unique IDs, and forwards abort signals', async () => {
    const signal = new AbortController().signal
    const rows = [{ id: 'c-1' }, { id: 'c-2' }]
    vi.spyOn(api, 'get')
      .mockResolvedValueOnce({ data: rows })
      .mockResolvedValueOnce({ data: [rows[1], { id: 'c-3' }] })
      .mockResolvedValueOnce({ data: [{ id: 'c-4' }] })

    await expect(listConversations({ signal, pageSize: 2 })).resolves.toEqual([...rows, { id: 'c-3' }, { id: 'c-4' }])
    expect(api.get.mock.calls.map(([, config]) => config.params)).toEqual([
      { page: 0, size: 2 }, { page: 1, size: 2 }, { page: 2, size: 2 },
    ])
    expect(api.get.mock.calls.every(([, config]) => config.signal === signal)).toBe(true)
  })

  test('returns compatibility full arrays once when an older server ignores paging', async () => {
    vi.spyOn(api, 'get').mockResolvedValue({ data: [{ id: 'c-1' }, { id: 'c-2' }] })

    await expect(listConversations({ pageSize: 2 })).resolves.toEqual([{ id: 'c-1' }, { id: 'c-2' }])
    expect(api.get).toHaveBeenCalledTimes(2)
  })

  test('stops after a legacy server repeats a full array larger than the requested page', async () => {
    const rows = [{ id: 'c-1' }, { id: 'c-2' }, { id: 'c-3' }]
    vi.spyOn(api, 'get').mockResolvedValue({ data: rows })

    await expect(listConversations({ pageSize: 2 })).resolves.toEqual(rows)
    expect(api.get).toHaveBeenCalledTimes(2)
    expect(api.get.mock.calls.map(([, config]) => config.params.page)).toEqual([0, 1])
  })
})
