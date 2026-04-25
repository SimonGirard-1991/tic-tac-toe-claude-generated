import { useCallback, useEffect, useMemo, useRef, useState } from 'react'
import {
  opponent,
  type Board,
  type GameStatus,
  type Player,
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
  /**
   * Which side the human plays. 'X' → human starts (X always moves first by
   * tic-tac-toe convention). 'O' → AI starts. Changing this resets the game.
   */
  humanPlayer: Player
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

export function useGame({ humanPlayer, onGameEnd }: UseGameArgs): UseGame {
  const aiPlayer = opponent(humanPlayer)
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
  const isAiThinking = status.kind === 'in_progress' && status.turn === aiPlayer

  const playMove = useCallback((index: number): boolean => {
    let applied = false
    setBoard((prev) => {
      const s = getStatus(prev)
      if (s.kind !== 'in_progress' || s.turn !== humanPlayer) return prev
      if (prev[index] !== null) return prev
      applied = true
      return applyMove(prev, index, humanPlayer)
    })
    return applied
  }, [humanPlayer])

  const reset = useCallback(() => {
    recordedRef.current = false
    setBoard(newBoard())
  }, [])

  // When the human swaps sides (e.g. "AI starts" → "I start"), the current
  // board no longer represents the intended game, so start a fresh one.
  // Skip the initial mount — `useState(newBoard)` already gave us an empty
  // board, and triggering setBoard here would force an extra render.
  //
  // Any in-flight AI `setTimeout` from before the swap is cancelled by the
  // AI-move effect's cleanup — its deps include `board`, which we replace
  // with a fresh reference here. That's what keeps a stale timer from
  // landing a move on the fresh board.
  //
  // `pendingResetRef` flags the transition commit: between when humanPlayer
  // changes here and when the queued setBoard() flushes, `status` is still
  // the *previous* game's terminal state but `humanPlayer` is already the
  // *new* side. The terminal-state effect below uses this flag to bail
  // rather than firing onGameEnd with an inverted W/L outcome.
  const humanPlayerRef = useRef(humanPlayer)
  const pendingResetRef = useRef(false)
  useEffect(() => {
    if (humanPlayerRef.current === humanPlayer) return
    humanPlayerRef.current = humanPlayer
    pendingResetRef.current = true
    recordedRef.current = false
    setBoard(newBoard())
  }, [humanPlayer])

  // Schedule the AI's move on its turn. The dep list includes `board` so
  // that *any* board replacement — including reset() to a fresh empty board
  // that's structurally identical to the prior in-progress state — fires
  // the cleanup and cancels the stale timer. Without `board` in the deps,
  // resetting while the AI is "thinking" as the same side leaves both
  // `isAiThinking` and `aiPlayer` unchanged, so React skips the effect and
  // the old timer survives into the new game (firing earlier than the
  // promised 400 ms delay). Re-running on every board change costs one
  // clearTimeout + setTimeout per ply — negligible.
  useEffect(() => {
    if (!isAiThinking) return
    const id = window.setTimeout(() => {
      setBoard((prev) => {
        const move = pickAiMove(prev, aiPlayer)
        return move === null ? prev : applyMove(prev, move, aiPlayer)
      })
    }, AI_MOVE_DELAY_MS)
    return () => window.clearTimeout(id)
  }, [board, isAiThinking, aiPlayer])

  // Fire onGameEnd exactly once per terminal game. Ref guard prevents
  // StrictMode's double-invoke from recording twice.
  //
  // The in-progress branch clears `pendingResetRef` once the reset effect's
  // setBoard has committed — that's our signal that `status` and
  // `humanPlayer` are now consistent again. While the flag is still set,
  // bail: the terminal status we're seeing belongs to the *previous* game,
  // and calling toOutcome with the new humanPlayer would invert the W/L.
  useEffect(() => {
    if (status.kind === 'in_progress') {
      pendingResetRef.current = false
      return
    }
    if (pendingResetRef.current) return
    if (recordedRef.current) return
    const outcome = toOutcome(status, humanPlayer)
    if (!outcome) return
    recordedRef.current = true
    onGameEndRef.current(outcome)
  }, [status, humanPlayer])

  return { board, status, playMove, reset, isAiThinking }
}
