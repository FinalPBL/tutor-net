import { api } from '@/shared/api'

export async function getCurrentIdentity() {
  const { data } = await api.get('/api/v1/users/me')
  return data
}
