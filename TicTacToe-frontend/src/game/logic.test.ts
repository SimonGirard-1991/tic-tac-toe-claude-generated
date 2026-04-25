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
import { type Board, type Cell, type Player } from '@/game/types'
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
    // Invariant: X always moves first (regardless of which side the human
    // has chosen — the human/AI identities are a runtime concern, not a
    // property of the board).
    expect(getStatus(newBoard())).toEqual({ kind: 'in_progress', turn: 'X' })
  })

  it('infers turn from number of filled cells (even → X, odd → O)', () => {
    const afterOneMove = makeBoard(['X', null, null, null, null, null, null, null, null])
    expect(getStatus(afterOneMove)).toEqual({ kind: 'in_progress', turn: 'O' })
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
    const next = applyMove(newBoard(), 4, 'X')
    expect(next[4]).toBe('X')
  })

  it('is immutable — returns a new board without mutating the input', () => {
    const before = newBoard()
    const after = applyMove(before, 0, 'X')
    expect(after).not.toBe(before)         // different reference
    expect(before[0]).toBeNull()           // original untouched
  })

  it('throws when playing on a filled cell (defensive; callers must guard)', () => {
    const b = applyMove(newBoard(), 0, 'X')
    expect(() => applyMove(b, 0, 'O')).toThrow(/Cannot play on filled cell/)
  })
})

describe('toOutcome', () => {
  // toOutcome maps the game status to the backend contract's enum from the
  // *human's* perspective. The mapping depends on which side the human
  // played — it inverts when human = 'O'. Every branch is exercised
  // explicitly because the mapping is easy to invert by accident.
  it('maps a human-X win to WIN', () => {
    expect(
      toOutcome({ kind: 'won', winner: 'X', line: [0, 1, 2] }, 'X'),
    ).toBe('WIN')
  })

  it('maps an AI win (human is X, AI is O) to LOSS', () => {
    expect(
      toOutcome({ kind: 'won', winner: 'O', line: [0, 1, 2] }, 'X'),
    ).toBe('LOSS')
  })

  it('maps a human-O win to WIN (AI started, human came back)', () => {
    expect(
      toOutcome({ kind: 'won', winner: 'O', line: [0, 1, 2] }, 'O'),
    ).toBe('WIN')
  })

  it('maps an AI-X win (AI started and won) to LOSS', () => {
    expect(
      toOutcome({ kind: 'won', winner: 'X', line: [0, 1, 2] }, 'O'),
    ).toBe('LOSS')
  })

  it('maps a draw to DRAW regardless of which side the human played', () => {
    expect(toOutcome({ kind: 'draw' }, 'X')).toBe('DRAW')
    expect(toOutcome({ kind: 'draw' }, 'O')).toBe('DRAW')
  })

  it('returns null while the game is still in progress', () => {
    expect(toOutcome({ kind: 'in_progress', turn: 'X' }, 'X')).toBeNull()
  })
})

describe('pickAiMove', () => {
  it('returns a valid empty cell index on a fresh board', () => {
    const move = pickAiMove(newBoard(), 'O')
    expect(move).not.toBeNull()
    expect(move).toBeGreaterThanOrEqual(0)
    expect(move).toBeLessThanOrEqual(8)
  })

  it('takes an immediate win when one is available (AI is O)', () => {
    // O O .          AI to move — completing the top row wins instantly.
    // . X .          Anything else would be a minimax bug.
    // X X .
    const b = makeBoard(['O', 'O', null, null, 'X', null, 'X', 'X', null])
    expect(pickAiMove(b, 'O')).toBe(2)
  })

  it('blocks an imminent human win (AI is O, human is X)', () => {
    // X X .          Human threatens top row — AI must play index 2.
    // . O .
    // . . .
    const b = makeBoard(['X', 'X', null, null, 'O', null, null, null, null])
    expect(pickAiMove(b, 'O')).toBe(2)
  })

  /**
   * Property-style test. Minimax's whole promise is "perfect play" — the
   * AI should never lose to *any* sequence of legal moves, regardless of
   * whether it plays X or O. We run 200 games per side so both directions
   * of the minimax sign/symmetry are covered; if someone regresses the
   * aiPlayer parameterisation this lights up even if the specific boards
   * above still pass.
   *
   * Budget: the AI-as-X case is the expensive one — every game pays the
   * full 9! opening-move cost (no cache between games). 200 games × ~O(9!)
   * lands around 8-10s locally, so we raise the per-test timeout to 30s
   * to leave headroom on a cold CI runner. If this creeps up further,
   * add alpha-beta pruning or memoise the opening layer.
   */
  it.each([
    { aiPlayer: 'X' as Player, humanPlayer: 'O' as Player, games: 200 },
    { aiPlayer: 'O' as Player, humanPlayer: 'X' as Player, games: 500 },
  ])(
    'never loses when AI plays $aiPlayer — at least a draw against random humans',
    ({ aiPlayer, humanPlayer, games }) => {
      const rng = mulberry32(42) // deterministic seed so failures reproduce

      for (let game = 0; game < games; game++) {
        let b: Board = newBoard()
        let status = getStatus(b)

        while (status.kind === 'in_progress') {
          if (status.turn === humanPlayer) {
            const empty: number[] = []
            for (let i = 0; i < 9; i++) if (b[i] === null) empty.push(i)
            b = applyMove(b, empty[Math.floor(rng() * empty.length)], humanPlayer)
          } else {
            const move = pickAiMove(b, aiPlayer)
            // Defensive: `pickAiMove` should only return null on a full
            // board, which would have been caught by the in_progress check.
            // If it happens here, something is badly wrong — fail loudly
            // rather than silently exiting the game loop.
            if (move === null) {
              throw new Error(
                `pickAiMove returned null mid-game on ${JSON.stringify(b)}`,
              )
            }
            b = applyMove(b, move, aiPlayer)
          }
          status = getStatus(b)
        }

        if (status.kind === 'won' && status.winner === humanPlayer) {
          throw new Error(
            `AI (${aiPlayer}) lost on board ${JSON.stringify(b)} — minimax is broken`,
          )
        }
      }
    },
    30_000,
  )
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
