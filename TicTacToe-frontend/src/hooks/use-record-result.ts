import { useMutation, useQueryClient } from '@tanstack/react-query'
import {
  api,
  unwrap,
  type ResultRequest,
  type Score,
  type UserWithScore,
} from '@/api/client'
import { qk } from '@/api/query-keys'

/**
 * Records the outcome of a finished game and updates the cached
 * UserWithScore in place so the header score refreshes without a roundtrip.
 *
 * We could `invalidateQueries(['me'])` instead, but the server's response
 * *is* the new canonical Score — writing it directly is one fewer request
 * and avoids a flicker.
 */
export function useRecordResult() {
  const qc = useQueryClient()
  return useMutation<Score, Error, ResultRequest['result']>({
    mutationFn: (result) =>
      unwrap(api.POST('/scores/result', { body: { result } })),
    onSuccess: (score) => {
      qc.setQueryData<UserWithScore | null>(qk.me(), (prev) =>
        prev ? { ...prev, score } : prev,
      )
    },
  })
}
