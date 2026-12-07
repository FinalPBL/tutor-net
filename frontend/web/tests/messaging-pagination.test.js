import { afterEach, describe, expect, test, vi } from 'vitest'
import { api } from '@/shared/api'
import { listConversations } from '@/entities/conversation/api/messagingApi'

afterEach(() => vi.restoreAllMocks())

describe('Messaging conversation pagination', () => {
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
