import { useQuery } from '@tanstack/react-query'
import { api, ApiError, unwrap, type UserWithScore } from '@/api/client'
import { qk } from '@/api/query-keys'

/**
 * Cold-boot auth check. The contract: GET /me returns 200 with the user
 * when the session cookie is valid, and 401 when it is missing or expired.
 *
 * We translate 401 to `null` at the query boundary so consumers render a
 * clean tri-state: loading | null (logged out) | UserWithScore.
 * Any other failure still surfaces as `query.error`.
 */
export function useMe() {
  return useQuery<UserWithScore | null>({
    queryKey: qk.me(),
    queryFn: async () => {
      try {
        return await unwrap(api.GET('/me'))
      } catch (err) {
        if (err instanceof ApiError && err.status === 401) return null
        throw err
      }
    },
    staleTime: 5 * 60_000,
  })
}
