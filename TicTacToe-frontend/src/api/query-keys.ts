/**
 * Single source of truth for TanStack Query keys. Kept here so invalidation
 * from mutations can be surgical — `queryClient.invalidateQueries({ queryKey: qk.me() })`
 * beats stringly-typed keys scattered across files.
 */
export const qk = {
  me: () => ['me'] as const,
} as const
