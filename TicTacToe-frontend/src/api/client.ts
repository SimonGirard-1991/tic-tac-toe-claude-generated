import createClient from 'openapi-fetch'
import type { paths, components } from '@/api/schema'

/**
 * Typed HTTP client generated from ../contract/openapi.yaml.
 * `credentials: "include"` is required by the contract: the backend issues
 * an HTTP-only `session` cookie on POST /auth/oauth/{provider} and expects
 * it back on every authenticated request.
 */
export const api = createClient<paths>({
  baseUrl: import.meta.env.VITE_API_URL,
  credentials: 'include',
})

// Convenience re-exports from the generated schema. Keep this list tight —
// anything the app renders must come from here, not a hand-written type.
export type User = components['schemas']['User']
export type Score = components['schemas']['Score']
export type UserWithScore = components['schemas']['UserWithScore']
export type ResultRequest = components['schemas']['ResultRequest']
export type ApiErrorBody = components['schemas']['Error']

/**
 * Uniform error thrown on any non-2xx response so consumers (TanStack Query)
 * can gate retries and branch on status. Preserves the server-supplied
 * `code` when the response body matches the `Error` schema.
 */
export class ApiError extends Error {
  readonly status: number
  readonly code: string | undefined

  constructor(status: number, code: string | undefined, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

/**
 * Unwraps an openapi-fetch result into a bare value, throwing ApiError on
 * failure. Use this inside every queryFn / mutationFn that expects a body.
 */
export async function unwrap<T>(
  promise: Promise<{
    data?: T
    error?: ApiErrorBody
    response: Response
  }>,
): Promise<T> {
  const { data, error, response } = await promise
  if (!response.ok || data === undefined) {
    throw new ApiError(
      response.status,
      error?.code,
      error?.message ?? response.statusText,
    )
  }
  return data
}

/**
 * Same as `unwrap`, but for endpoints that respond 2xx with no body
 * (e.g. POST /auth/logout → 204). Keeps error handling uniform with ApiError.
 */
export async function unwrapEmpty(
  promise: Promise<{
    error?: ApiErrorBody
    response: Response
  }>,
): Promise<void> {
  const { error, response } = await promise
  if (!response.ok) {
    throw new ApiError(
      response.status,
      error?.code,
      error?.message ?? response.statusText,
    )
  }
}
