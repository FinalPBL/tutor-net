import { api } from '@/shared/api/client'
import { getHttpStatus, getProblemCode } from '@/shared/api/authErrors'

export const SESSION_PAGE_SIZE = 20

export async function getMySessionsPage({ page = 0, size = SESSION_PAGE_SIZE, signal } = {}, request = api.get) {
  if (!Number.isInteger(page) || page < 0 || page > 10000
    || !Number.isInteger(size) || size < 1 || size > 50) {
    throw new RangeError('Invalid session pagination')
  }

  const { data } = await request('/api/v1/sessions', { params: { page, size }, signal })
  if (!Array.isArray(data)) throw Object.assign(new Error('Scheduling returned an invalid session page.'), { code: 'SCHEDULING_INVALID_RESPONSE' })
  return { items: data, page, size, hasNext: data.length === size }
}

export function schedulingErrorMessage(error) {
  const status = getHttpStatus(error)
  const code = getProblemCode(error)
  if (status === 401 || code === 'SCHEDULING_UNAUTHENTICATED') return 'Sign in to view your sessions.'
  if (status === 403 || code === 'SCHEDULING_FORBIDDEN') return 'Your account cannot access these sessions.'
  return 'Sessions are temporarily unavailable through the API Gateway.'
}
