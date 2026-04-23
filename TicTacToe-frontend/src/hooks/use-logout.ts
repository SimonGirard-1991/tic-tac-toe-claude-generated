import { useMutation, useQueryClient } from '@tanstack/react-query'
import { api, unwrapEmpty } from '@/api/client'
import { qk } from '@/api/query-keys'

/**
 * POST /auth/logout → 204 (no body) and server-side cookie expiry.
 * We flip the cache to `null` (logged-out) directly — no invalidation, since
 * the server has already told us the session is gone. The next genuine
 * change to /me (a successful login) will be seeded via useLoginWithGoogle.
 *
 * Contract guarantees 204 always. If the backend ever starts returning 401
 * for an expired-cookie logout, treat it as already-logged-out (success from
 * the user's POV) rather than surfacing the error toast.
 */
export function useLogout() {
  const qc = useQueryClient()
  return useMutation<void, Error, void>({
    mutationFn: () => unwrapEmpty(api.POST('/auth/logout')),
    onSuccess: () => {
      qc.setQueryData(qk.me(), null)
    },
  })
}
