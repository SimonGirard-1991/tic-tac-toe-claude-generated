import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  AI,
  HUMAN,
  type Board,
  type GameStatus,
} from '@/game/types'
import {
  applyMove,
  getStatus,
  newBoard,
  pickAiMove,
  toOutcome,
} from '@/game/logic'

/**
 * Exported so tests can advance fake timers by exactly this amount instead
 * of duplicating the constant. If you change the delay, tests follow.
 */
export const AI_MOVE_DELAY_MS = 400

export type UseGameArgs = {
  /** Called exactly once per game when the game ends. */
  onGameEnd: (outcome: 'WIN' | 'LOSS' | 'DRAW') => void
}

export type UseGame = {
  board: Board
  status: GameStatus
  /**
   * Attempts a human move on `index`. Silently ignored when it's not the
   * human's turn or the cell is occupied. Returns true if the move was applied.
   */
  playMove: (index: number) => boolean
  /** Starts a fresh game. Resets the "already recorded outcome" guard. */
  reset: () => void
  /** True while we're waiting to apply the AI's move. */
  isAiThinking: boolean
}

export function useGame({ onGameEnd }: UseGameArgs): UseGame {
  const [board, setBoard] = useState<Board>(newBoard)
  const recordedRef = useRef(false)
  const onGameEndRef = useRef(onGameEnd)
  // Keep the latest callback in a ref so the terminal-state effect below
  // doesn't re-fire on every `onGameEnd` identity change. Ref writes must
  // happen after commit, not during render.
  useEffect(() => {
    onGameEndRef.current = onGameEnd
  }, [onGameEnd])

  // Memoise `status` so effects that depend on it don't re-run every render
  // due to object identity (getStatus returns a fresh object each call).
  const status = useMemo(() => getStatus(board), [board])
  // Derived — "thinking" iff it's AI's turn in-progress.
  const isAiThinking = status.kind === 'in_progress' && status.turn === AI

  const playMove = useCallback((index: number): boolean => {
    let applied = false
    setBoard((prev) => {
      const s = getStatus(prev)
      if (s.kind !== 'in_progress' || s.turn !== HUMAN) return prev
      if (prev[index] !== null) return prev
      applied = true
      return applyMove(prev, index, HUMAN)
    })
    return applied
  }, [])

  const reset = useCallback(() => {
    recordedRef.current = false
    setBoard(newBoard())
  }, [])

  // Schedule the AI's move on its turn. Functional setBoard keeps the
  // effect's dep list to the one thing that matters: *whether* AI should
  // move, not what the board looks like right now.
  useEffect(() => {
    if (!isAiThinking) return
    const id = window.setTimeout(() => {
      setBoard((prev) => {
        const move = pickAiMove(prev)
        return move === null ? prev : applyMove(prev, move, AI)
      })
    }, AI_MOVE_DELAY_MS)
    return () => window.clearTimeout(id)
  }, [isAiThinking])

  // Fire onGameEnd exactly once per terminal game. Ref guard prevents
  // StrictMode's double-invoke from recording twice.
  useEffect(() => {
    if (status.kind === 'in_progress') return
    if (recordedRef.current) return
    const outcome = toOutcome(status)
    if (!outcome) return
    recordedRef.current = true
    onGameEndRef.current(outcome)
  }, [status])

  return { board, status, playMove, reset, isAiThinking }
}
