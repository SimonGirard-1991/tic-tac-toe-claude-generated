import { QueryClient } from '@tanstack/react-query'
import { ApiError } from '@/api/client'

/**
 * Globally sane defaults for a cookie-authed SPA:
 *   - Do not retry on 4xx. A 401 on /me is "logged out", not a transient
 *     failure — retrying would thrash the login boot and waste requests.
 *   - Retry 5xx twice; beyond that, surface the error.
 *   - Do not refetch on window focus by default. Financial/game apps decide
 *     this per-query; it is too aggressive as a global default.
 */
export const queryClient = new QueryClient({
  defaultOptions: {
    queries: {
      retry: (failureCount, error) => {
        if (error instanceof ApiError && error.status < 500) return false
        return failureCount < 2
      },
      refetchOnWindowFocus: false,
      staleTime: 30_000,
    },
    mutations: {
      retry: false,
    },
  },
})
