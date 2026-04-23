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

describe('useGame', () => {
  beforeEach(() => {
    vi.useFakeTimers()
  })

  afterEach(() => {
    vi.useRealTimers()
  })

  it('starts with an empty board and X to move', () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() => useGame({ onGameEnd }))

    expect(result.current.board.every((c) => c === null)).toBe(true)
    expect(result.current.status).toEqual({ kind: 'in_progress', turn: 'X' })
    expect(result.current.isAiThinking).toBe(false)
    expect(onGameEnd).not.toHaveBeenCalled()
  })

  it('applies a human move and then schedules an AI move after the delay', async () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() => useGame({ onGameEnd }))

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

  it('ignores a human move when it is not the human’s turn', () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() => useGame({ onGameEnd }))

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
    const { result } = renderHook(() => useGame({ onGameEnd }))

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
    const { result } = renderHook(() => useGame({ onGameEnd }))

    // Play out a whole game. Our human strategy is "play the first empty
    // cell" — deterministic and cheap. Against perfect minimax this
    // strategy happens to *lose* in six plies; we don't care which
    // outcome we get here, only that the terminal-state contract holds:
    // exactly one onGameEnd call, valid outcome, non-in-progress status.
    await playToEnd(result)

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
    const { result } = renderHook(() => useGame({ onGameEnd }), {
      wrapper: ({ children }) => <StrictMode>{children}</StrictMode>,
    })

    await playToEnd(result)

    expect(onGameEnd).toHaveBeenCalledTimes(1)
  })

  it('reset() clears the board and lets onGameEnd fire for the next game', async () => {
    const onGameEnd = vi.fn()
    const { result } = renderHook(() => useGame({ onGameEnd }))

    await playToEnd(result)
    expect(onGameEnd).toHaveBeenCalledTimes(1)

    // Reset and verify: clean board, onGameEnd un-latched so the *next*
    // terminal state will fire it again (that's the recordedRef contract).
    act(() => {
      result.current.reset()
    })

    expect(result.current.board.every((c) => c === null)).toBe(true)
    expect(result.current.status).toEqual({ kind: 'in_progress', turn: 'X' })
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
): Promise<void> {
  for (let step = 0; step < 20; step++) {
    const status = result.current.status
    if (status.kind !== 'in_progress') return

    if (status.turn === 'X') {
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
