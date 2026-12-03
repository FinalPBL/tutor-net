import { useState } from 'react'
import { useMutation, useMutationState, useQueryClient } from '@tanstack/react-query'
import { setAuthorFollowed } from '@/entities/post'
import { getSessionUserId } from '@/entities/profile'
import { graphKeys, socialGraphApi } from '@/entities/social-graph'

const FOLLOW_KEY = ['social', 'follow']
const followError = error => (error?.response?.status === 404 ? 'This person can’t be followed.' : error?.response ? 'Couldn’t update follow. Please try again.' : 'Couldn’t reach TutorNET. Check your connection and try again.')

// Follow / unfollow a person (Social Graph). The new state shows at once on every loaded post of
// that author and in suggestions, and is rolled back if the request fails. Nothing is re-ordered:
// the Feed ranking changes on the next load.
export function useFollow() {
  const client = useQueryClient()
  const [errors, setErrors] = useState({})
  const mutation = useMutation({
    mutationKey: FOLLOW_KEY,
    retry: false,
    mutationFn: ({ userId, followed }) => (followed ? socialGraphApi.follow(userId) : socialGraphApi.unfollow(userId)),
    onMutate: ({ userId, followed }) => {
      const viewer = getSessionUserId()
      setErrors(current => ({ ...current, [userId]: null }))
      const suggestions = client.getQueryData(graphKeys.suggestions(viewer))
      setAuthorFollowed(client, viewer, userId, followed)
      client.setQueryData(graphKeys.suggestions(viewer), list => list?.map(person => (person.userId === userId ? { ...person, followed } : person)))
      return { viewer, suggestions }
    },
    onError: (error, { userId, followed }, context) => {
      setAuthorFollowed(client, context.viewer, userId, !followed)
      client.setQueryData(graphKeys.suggestions(context.viewer), context.suggestions)
      setErrors(current => ({ ...current, [userId]: followError(error) }))
    },
  })
  const pending = useMutationState({ filters: { mutationKey: FOLLOW_KEY, status: 'pending' }, select: m => m.state.variables?.userId })
  return {
    set: (userId, followed) => mutation.mutate({ userId, followed }),
    isPending: userId => pending.includes(userId),
    errorFor: userId => errors[userId] ?? null,
  }
}
