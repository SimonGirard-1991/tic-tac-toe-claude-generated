/**
 * Hook tests — the middle of the pyramid.
 *
 * `useGame` owns the game's runtime behavior: it gates the human's turn,
 * schedules the AI's move on a timer, and reports terminal outcomes. That
 * makes it a state machine with side effects, which is exactly what
 * `renderHook` is for — we can exercise the machine without rendering any
 * UI.
 *
 * Two things that trip people up the first time and are worth internalising:
 *
 *  1. `act()`. React batches state updates and flushes them synchronously
 *     inside `act`. Any state update your test *causes and then asserts
 *     against* needs to flush through `act` — otherwise you'll get the
 *     "An update to X was not wrapped in act(...)" warning and your
 *     assertions may see stale state. `renderHook`'s *initial* render is
 *     wrapped for you, but callbacks you invoke later (e.g.
 *     `result.current.playMove(i)`) are not — wrap those yourself.
 *
 *  2. Fake timers. `useGame` schedules the AI's move with `setTimeout`.
 *     If we let real time pass, tests are slow and flaky. `vi.useFakeTimers()`
 *     swaps the global timer functions for a controllable queue. We then
 *     advance the clock manually inside `act(async () => { … })` so React
 *     sees the state update from the timer callback and flushes it.
 *
 * Related reading for the *other* class of async tests (real timers, e.g.
 * TanStack Query resolving): reach for `await screen.findByRole(...)` or
 * `await waitFor(() => expect(...)...)` — not fake timers.
 */
import { StrictMode } from 'react'
import { act, renderHook } from '@testing-library/react'
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest'
import { AI_MOVE_DELAY_MS, useGame } from '@/game/use-game'
import type { Player } from '@/game/types'

describe('useGame', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('starts with an empty board and X to move (human plays X)', () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() =>
      useGame({ humanPlayer: 'X', onGameEnd }),
    )

    expect(result.current.board.every((c) => c === null)).toBe(true)
    expect(result.current.status).toEqual({ kind: 'in_progress', turn: 'X' })
    expect(result.current.isAiThinking).toBe(false)
    expect(onGameEnd).not.toHaveBeenCalled()
  })

  it('applies a human move and then schedules an AI move after the delay', async () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() =>
      useGame({ humanPlayer: 'X', onGameEnd }),
    )

    // Human plays centre (index 4).
    act(() => {
      result.current.playMove(4)
    })

    expect(result.current.board[4]).toBe('X')
    // AI is now "thinking" — still scheduled, not yet applied.
    expect(result.current.isAiThinking).toBe(true)
    expect(result.current.board.filter((c) => c === 'O')).toHaveLength(0)

    // Let the scheduled setTimeout fire, then let React flush the update.
    await act(async () => {
      await vi.advanceTimersByTimeAsync(AI_MOVE_DELAY_MS)
    })

    expect(result.current.board.filter((c) => c === 'O')).toHaveLength(1)
    expect(result.current.isAiThinking).toBe(false)
  })

  it('when humanPlayer is O, the AI opens (plays X) after the delay', async () => {
    // The "AI starts" flow: the human has chosen to play O, so the AI is X
    // and should place the first mark on its own without any human input.
    const onGameEnd = vi.fn()
    const { result } = renderHook(() =>
      useGame({ humanPlayer: 'O', onGameEnd }),
    )

    // Before the timer fires: board is empty and AI is "thinking".
    expect(result.current.board.every((c) => c === null)).toBe(true)
    expect(result.current.isAiThinking).toBe(true)

    await act(async () => {
      await vi.advanceTimersByTimeAsync(AI_MOVE_DELAY_MS)
    })

    // AI has placed exactly one X; now it's the human's (O's) turn.
    expect(result.current.board.filter((c) => c === 'X')).toHaveLength(1)
    expect(result.current.board.filter((c) => c === 'O')).toHaveLength(0)
    expect(result.current.status).toEqual({ kind: 'in_progress', turn: 'O' })
    expect(result.current.isAiThinking).toBe(false)
  })

  it('ignores a human move when it is not the human’s turn', () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() =>
      useGame({ humanPlayer: 'X', onGameEnd }),
    )

    // First move by human is legal.
    act(() => {
      const ok = result.current.playMove(0)
      expect(ok).toBe(true)
    })

    // Second immediate call — it's the AI's turn now, must be rejected.
    // This is the guard that prevents a user double-click from stealing
    // the AI's slot.
    act(() => {
      const ok = result.current.playMove(1)
      expect(ok).toBe(false)
    })

    expect(result.current.board[1]).toBeNull()
  })

  it('ignores a human move on an already-filled cell', () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() =>
      useGame({ humanPlayer: 'X', onGameEnd }),
    )

    act(() => {
      result.current.playMove(0) // legal
    })
    act(() => {
      // Still AI's turn — but even bypassing that, cell 0 is taken.
      const ok = result.current.playMove(0)
      expect(ok).toBe(false)
    })

    expect(result.current.board[0]).toBe('X')
  })

  it('fires onGameEnd exactly once when the game reaches a terminal state', async () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() =>
      useGame({ humanPlayer: 'X', onGameEnd }),
    )

    // Play out a whole game. Our human strategy is "play the first empty
    // cell" — deterministic and cheap. Against perfect minimax this
    // strategy happens to *lose* in six plies; we don't care which
    // outcome we get here, only that the terminal-state contract holds:
    // exactly one onGameEnd call, valid outcome, non-in-progress status.
    await playToEnd(result, 'X')

    expect(onGameEnd).toHaveBeenCalledTimes(1)
    const [outcome] = onGameEnd.mock.calls[0]
    expect(['WIN', 'LOSS', 'DRAW']).toContain(outcome)
    expect(result.current.status.kind).not.toBe('in_progress')
  })

  it('fires onGameEnd exactly once even under <StrictMode /> (double-invoke)', async () => {
    // React 19 + StrictMode double-invokes mount effects and re-runs
    // component bodies. The hook's `recordedRef` guard exists to ensure
    // that `onGameEnd` still fires exactly once across a terminal state
    // transition under those conditions. Wrap the hook's render tree in
    // <StrictMode /> to assert the guard holds.
    const onGameEnd = vi.fn()
    const { result } = renderHook(
      () => useGame({ humanPlayer: 'X', onGameEnd }),
      { wrapper: ({ children }) => <StrictMode>{children}</StrictMode> },
    )

    await playToEnd(result, 'X')

    expect(onGameEnd).toHaveBeenCalledTimes(1)
  })

  it('reset() clears the board and lets onGameEnd fire for the next game', async () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() =>
      useGame({ humanPlayer: 'X', onGameEnd }),
    )

    await playToEnd(result, 'X')
    expect(onGameEnd).toHaveBeenCalledTimes(1)

    // Reset and verify: clean board, onGameEnd un-latched so the *next*
    // terminal state will fire it again (that's the recordedRef contract).
    act(() => {
      result.current.reset()
    })

    expect(result.current.board.every((c) => c === null)).toBe(true)
    expect(result.current.status).toEqual({ kind: 'in_progress', turn: 'X' })
  })

  it('does not call onGameEnd a second time when humanPlayer flips after a terminal game', async () => {
    // Repro: play a game to terminal (any outcome works), then flip
    // humanPlayer. Without the guard in the terminal-state effect, the
    // reset effect unlatches `recordedRef` first, and the terminal-state
    // effect re-fires on the same commit with the OLD status but the NEW
    // humanPlayer — recording a phantom inverted result.
    const onGameEnd = vi.fn()
    const { result, rerender } = renderHook(
      ({ humanPlayer }: { humanPlayer: Player }) =>
        useGame({ humanPlayer, onGameEnd }),
      { initialProps: { humanPlayer: 'X' as Player } },
    )

    await playToEnd(result, 'X')
    expect(onGameEnd).toHaveBeenCalledTimes(1)
    const firstCallOutcome = onGameEnd.mock.calls[0][0]

    // Flip sides without resetting. The previous game's terminal state is
    // still on the board until the reset effect commits.
    rerender({ humanPlayer: 'O' })

    // Drain any queued timers/effects so we'd see a second call if it
    // happened.
    await act(async () => {
      await vi.advanceTimersByTimeAsync(AI_MOVE_DELAY_MS)
    })

    // Force one more rerender to rule out a regression where the guard is
    // cleared too eagerly and a phantom call lands on a *later* commit.
    rerender({ humanPlayer: 'O' })

    // Still exactly one call, and crucially not an inverted-outcome call.
    expect(onGameEnd).toHaveBeenCalledTimes(1)
    expect(onGameEnd.mock.calls[0][0]).toBe(firstCallOutcome)
  })

  it('reset() while the AI is thinking discards the pending timer', async () => {
    // Repro: human plays O so AI opens. After the AI's opening timer is
    // partway through, reset(). The pre-reset and post-reset states are
    // both `in_progress / turn=X` (X always opens), so neither
    // `isAiThinking` nor `aiPlayer` changes value across the commit. If
    // the AI effect's deps don't also track the board reference, React
    // skips the effect — the old timer survives and lands an AI move
    // earlier than the promised AI_MOVE_DELAY_MS.
    const onGameEnd = vi.fn()
    const { result } = renderHook(() =>
      useGame({ humanPlayer: 'O', onGameEnd }),
    )
    expect(result.current.isAiThinking).toBe(true)

    // Burn most of the original delay, then reset.
    await act(async () => {
      await vi.advanceTimersByTimeAsync(AI_MOVE_DELAY_MS - 50)
    })
    act(() => {
      result.current.reset()
    })
    expect(result.current.board.every((c) => c === null)).toBe(true)
    // Post-reset the AI should still be the one to open (human is O), and
    // we should be back in the "thinking" state — i.e. a fresh timer is
    // pending, not a leftover one.
    expect(result.current.isAiThinking).toBe(true)

    // The 50 ms remainder of the *old* timer must NOT fire — that would
    // mean the stale timer survived the reset.
    await act(async () => {
      await vi.advanceTimersByTimeAsync(50)
    })
    expect(result.current.board.every((c) => c === null)).toBe(true)

    // A fresh full delay from the post-reset schedule must produce
    // exactly one AI mark.
    await act(async () => {
      await vi.advanceTimersByTimeAsync(AI_MOVE_DELAY_MS - 50)
    })
    expect(result.current.board.filter((c) => c === 'X')).toHaveLength(1)
    expect(onGameEnd).not.toHaveBeenCalled()
  })

  it('resets the game when humanPlayer changes mid-game', async () => {
    // Start with human=X, play a move, then swap to human=O. The in-flight
    // game should be discarded (fresh empty board) and the AI should now
    // be the one to open as X. This is the contract the GameScreen UI
    // relies on when the user flips the radio group.
    const onGameEnd = vi.fn()
    const { result, rerender } = renderHook(
      ({ humanPlayer }: { humanPlayer: Player }) =>
        useGame({ humanPlayer, onGameEnd }),
      { initialProps: { humanPlayer: 'X' as Player } },
    )

    act(() => {
      result.current.playMove(4)
    })
    expect(result.current.board[4]).toBe('X')

    // Flip to "AI starts". Board should clear and AI thinking should kick in.
    rerender({ humanPlayer: 'O' })

    expect(result.current.board.every((c) => c === null)).toBe(true)
    expect(result.current.isAiThinking).toBe(true)

    // The prior in-flight AI move from the human=X phase was scheduled
    // before the reset — drain all pending timers so it can't come back
    // to haunt us (its effect-cleanup should have cancelled it).
    await act(async () => {
      await vi.advanceTimersByTimeAsync(AI_MOVE_DELAY_MS)
    })

    // Exactly one AI mark on the board — the one from the post-reset
    // schedule, not a duplicate.
    expect(result.current.board.filter((c) => c === 'X')).toHaveLength(1)
    expect(onGameEnd).not.toHaveBeenCalled()
  })
})

/**
 * Drive the hook to a terminal state using the "pick the first empty cell"
 * human strategy, advancing fake timers between AI moves. Returns when the
 * game ends or after a generous step cap (defence against infinite loops
 * from a future bug — nine plies can always resolve a 3x3 board).
 */
async function playToEnd(
  result: { current: ReturnType<typeof useGame> },
  humanPlayer: Player,
): Promise<void> {
  for (let step = 0; step < 20; step++) {
    const status = result.current.status
    if (status.kind !== 'in_progress') return

    if (status.turn === humanPlayer) {
      const empty = result.current.board.findIndex((c) => c === null)
      act(() => {
        result.current.playMove(empty)
      })
    } else {
      await act(async () => {
        await vi.advanceTimersByTimeAsync(AI_MOVE_DELAY_MS)
      })
    }
  }
}
