/**
 * Pure-logic tests — the foundation of the test pyramid.
 *
 * Why these come first:
 *   - No React, no DOM, no timers, no mocks. They run in milliseconds.
 *   - Every bug they catch is a bug you'd otherwise only notice while
 *     clicking through the UI — expensive.
 *   - They document the rules of the game in executable form. Reading
 *     this file should teach you the invariants faster than reading
 *     `logic.ts` itself.
 *
 * Testing-Library-style "test what the user cares about" doesn't apply
 * here — these are units of computation, so we assert on return values.
 */
import { describe, expect, it } from 'vitest'
import {
  applyMove,
  getStatus,
  newBoard,
  pickAiMove,
  toOutcome,
} from '@/game/logic'
import { AI, HUMAN, type Board, type Cell } from '@/game/types'
import { makeBoard } from '@/test/fixtures'

describe('newBoard', () => {
  it('returns nine empty cells', () => {
    const b = newBoard()
    expect(b).toHaveLength(9)
    expect(b.every((c) => c === null)).toBe(true)
  })
})

describe('getStatus', () => {
  it('reports in_progress with X to move on an empty board', () => {
    // Invariant: X (HUMAN) always moves first.
    expect(getStatus(newBoard())).toEqual({ kind: 'in_progress', turn: HUMAN })
  })

  it('infers turn from number of filled cells (even → X, odd → O)', () => {
    const afterOneMove = makeBoard(['X', null, null, null, null, null, null, null, null])
    expect(getStatus(afterOneMove)).toEqual({ kind: 'in_progress', turn: AI })
  })

  // Parameterised tests — `it.each` runs the same assertion over several
  // inputs. Great for enumerating symmetrical cases (rows, cols, diagonals).
  // We run the table for both X and O so sign/symmetry bugs surface from
  // either side. Minimax bugs historically break the AI-winner path; line
  // detection should not care which player completed the triplet.
  const LINES = [
    { name: 'top row',     line: [0, 1, 2] as const },
    { name: 'middle row',  line: [3, 4, 5] as const },
    { name: 'bottom row',  line: [6, 7, 8] as const },
    { name: 'left col',    line: [0, 3, 6] as const },
    { name: 'middle col',  line: [1, 4, 7] as const },
    { name: 'right col',   line: [2, 5, 8] as const },
    { name: 'main diag',   line: [0, 4, 8] as const },
    { name: 'anti diag',   line: [2, 4, 6] as const },
  ]

  it.each(
    (['X', 'O'] as const).flatMap((winner) =>
      LINES.map(({ name, line }) => ({ winner, name, line })),
    ),
  )('detects a $winner win on the $name', ({ winner, line }) => {
    const cells: Cell[] = [null, null, null, null, null, null, null, null, null]
    for (const i of line) cells[i] = winner
    expect(getStatus(makeBoard(cells))).toEqual({ kind: 'won', winner, line })
  })

  it('detects a draw when the board is full with no winning line', () => {
    // X O X
    // X O O
    // O X X
    const full = makeBoard(['X', 'O', 'X', 'X', 'O', 'O', 'O', 'X', 'X'])
    expect(getStatus(full)).toEqual({ kind: 'draw' })
  })
})

describe('applyMove', () => {
  it('places the mark on the given cell', () => {
    const next = applyMove(newBoard(), 4, HUMAN)
    expect(next[4]).toBe('X')
  })

  it('is immutable — returns a new board without mutating the input', () => {
    const before = newBoard()
    const after = applyMove(before, 0, HUMAN)
    expect(after).not.toBe(before)         // different reference
    expect(before[0]).toBeNull()           // original untouched
  })

  it('throws when playing on a filled cell (defensive; callers must guard)', () => {
    const b = applyMove(newBoard(), 0, HUMAN)
    expect(() => applyMove(b, 0, AI)).toThrow(/Cannot play on filled cell/)
  })
})

describe('toOutcome', () => {
  // toOutcome maps the game status to the backend contract's enum from the
  // *human's* perspective. This mapping is easy to invert by accident, so
  // every branch is exercised explicitly.
  it('maps a human win to WIN', () => {
    expect(toOutcome({ kind: 'won', winner: HUMAN, line: [0, 1, 2] })).toBe('WIN')
  })

  it('maps an AI win to LOSS', () => {
    expect(toOutcome({ kind: 'won', winner: AI, line: [0, 1, 2] })).toBe('LOSS')
  })

  it('maps a draw to DRAW', () => {
    expect(toOutcome({ kind: 'draw' })).toBe('DRAW')
  })

  it('returns null while the game is still in progress', () => {
    expect(toOutcome({ kind: 'in_progress', turn: HUMAN })).toBeNull()
  })
})

describe('pickAiMove', () => {
  it('returns a valid empty cell index on a fresh board', () => {
    const move = pickAiMove(newBoard())
    expect(move).not.toBeNull()
    expect(move).toBeGreaterThanOrEqual(0)
    expect(move).toBeLessThanOrEqual(8)
  })

  it('takes an immediate win when one is available', () => {
    // O O .          AI to move — completing the top row wins instantly.
    // . X .          Anything else would be a minimax bug.
    // X X .
    const b = makeBoard(['O', 'O', null, null, 'X', null, 'X', 'X', null])
    expect(pickAiMove(b)).toBe(2)
  })

  it('blocks an imminent human win', () => {
    // X X .          Human threatens top row — AI must play index 2.
    // . O .
    // . . .
    const b = makeBoard(['X', 'X', null, null, 'O', null, null, null, null])
    expect(pickAiMove(b)).toBe(2)
  })

  /**
   * Property-style test. Minimax's whole promise is "perfect play" — the
   * AI should never lose to *any* sequence of legal moves. We can assert
   * that promise by letting a random human opponent play out many games
   * and verifying none of them end in a HUMAN win. If someone later breaks
   * minimax (e.g. forgets depth weighting), this catches it even if the
   * specific test boards above still pass.
   *
   * Budget: 500 games × ~O(9!) minimax nodes ≈ ~2.5s locally, ~5s on a
   * cold CI runner. If it creeps up, drop the iteration count or add
   * alpha-beta pruning to the minimax itself.
   */
  it('never loses — plays at least a draw against random humans', () => {
    const rng = mulberry32(42) // deterministic seed so failures reproduce

    for (let game = 0; game < 500; game++) {
      let b: Board = newBoard()
      let status = getStatus(b)

      while (status.kind === 'in_progress') {
        if (status.turn === HUMAN) {
          const empty: number[] = []
          for (let i = 0; i < 9; i++) if (b[i] === null) empty.push(i)
          b = applyMove(b, empty[Math.floor(rng() * empty.length)], HUMAN)
        } else {
          const move = pickAiMove(b)
          // Defensive: `pickAiMove` should only return null on a full
          // board, which would have been caught by the in_progress check.
          // If it happens here, something is badly wrong — fail loudly
          // rather than silently exiting the game loop.
          if (move === null) {
            throw new Error(
              `pickAiMove returned null mid-game on ${JSON.stringify(b)}`,
            )
          }
          b = applyMove(b, move, AI)
        }
        status = getStatus(b)
      }

      if (status.kind === 'won' && status.winner === HUMAN) {
        throw new Error(
          `AI lost on board ${JSON.stringify(b)} — minimax is broken`,
        )
      }
    }
  })
})

/** Deterministic 32-bit PRNG — tiny and good enough for tests. */
function mulberry32(seed: number): () => number {
  let a = seed >>> 0
  return () => {
    a = (a + 0x6d2b79f5) >>> 0
    let t = a
    t = Math.imul(t ^ (t >>> 15), t | 1)
    t ^= t + Math.imul(t ^ (t >>> 7), t | 61)
    return ((t ^ (t >>> 14)) >>> 0) / 4294967296
  }
}
