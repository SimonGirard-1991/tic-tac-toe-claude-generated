import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api, unwrap, type UserWithScore } from '@/api/client'
import { qk } from '@/api/query-keys'
import type { OAuthProviderId } from '@/auth/providers/types'

type LoginVariables = {
  provider: OAuthProviderId
  /** Provider-issued credential (OIDC ID token, authorization code, …). */
  credential: string
}

/**
 * Exchanges a provider-issued credential for a session cookie via
 * `POST /auth/oauth/{provider}`. Works for any provider registered in
 * `@/auth/providers/registry` — the backend verifies the credential for
 * the given provider and Set-Cookie's `session=...`. We seed the TanStack
 * cache with the returned UserWithScore so the UI flips to the
 * authenticated state without an extra `/me` roundtrip.
 */
export function useLoginWithOAuth() {
  const qc = useQueryClient()
  return useMutation<UserWithScore, Error, LoginVariables>({
    mutationFn: ({ provider, credential }) =>
      unwrap(
        api.POST('/auth/oauth/{provider}', {
          params: { path: { provider } },
          body: { credential },
        }),
      ),
    onSuccess: (data) => {
      qc.setQueryData(qk.me(), data)
    },
  })
}
