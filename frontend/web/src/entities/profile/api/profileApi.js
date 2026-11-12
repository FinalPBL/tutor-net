import { api } from '@/shared/api'

export async function getMyProfile() {
  const { data } = await api.get('/api/v1/profiles/me')
  return data
}

export async function updateMyProfile(patch) {
  const { data } = await api.patch('/api/v1/profiles/me', patch, {
    headers: { 'Content-Type': 'application/merge-patch+json' },
  })
  return data
}
