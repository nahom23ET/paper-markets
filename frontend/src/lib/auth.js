import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { api } from './api.js'

export const ME = ['me']

/** The logged-in user, or null. `isPending` is true until the server has answered once. */
export function useMe() {
  return useQuery({
    queryKey: ME,
    queryFn: async ({ signal }) => {
      try {
        return await api.get('/auth/me', { signal })
      } catch (error) {
        if (error.status === 401) return null
        throw error
      }
    },
    staleTime: 30_000,
  })
}

export function useAuthAction(action) {
  const client = useQueryClient()
  return useMutation({
    mutationFn: (form) => api.post('/auth/' + action, form),
    onSuccess: (me) => {
      // Nothing cached for the previous visitor may be shown to this one.
      client.removeQueries({ predicate: (q) => q.queryKey[0] === 'mine' })
      client.setQueryData(ME, me ?? null)
    },
  })
}

/** Call after anything that moves credits. */
export function useRefreshMine() {
  const client = useQueryClient()
  return () =>
    Promise.all([
      client.invalidateQueries({ queryKey: ME }),
      client.invalidateQueries({ queryKey: ['mine'] }),
    ])
}
