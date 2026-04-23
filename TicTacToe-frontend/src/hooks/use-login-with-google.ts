import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api, unwrap, type UserWithScore } from '@/api/client'
import { qk } from '@/api/query-keys'

/**
 * Exchanges a Google-issued ID token for a session cookie. On success the
 * backend Set-Cookie'd a `session=...; HttpOnly` cookie — we just need to
 * seed the TanStack cache with the returned UserWithScore so the UI flips
 * to the authenticated state without an extra /me roundtrip.
 */
export function useLoginWithGoogle() {
  const qc = useQueryClient()
  return useMutation<UserWithScore, Error, { idToken: string }>({
    mutationFn: ({ idToken }) =>
      unwrap(api.POST('/auth/google', { body: { idToken } })),
    onSuccess: (data) => {
      qc.setQueryData(qk.me(), data)
    },
  })
}
