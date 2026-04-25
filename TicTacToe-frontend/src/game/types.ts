/**
 * Domain types for the tic-tac-toe game. Intentionally decoupled from the
 * API contract — these describe the local game state; only the *outcome*
 * crosses the wire (ResultRequest.result: WIN | LOSS | DRAW, from the
 * human's perspective).
 */

export type Player = 'X' | 'O'
export type Cell = Player | null
/** Fixed-length 9-cell board, row-major (indices 0..8). */
export type Board = readonly [
  Cell, Cell, Cell,
  Cell, Cell, Cell,
  Cell, Cell, Cell,
]

/** Discriminated union over the game's terminal and in-progress states. */
export type GameStatus =
  | { kind: 'in_progress'; turn: Player }
  | { kind: 'won'; winner: Player; line: readonly [number, number, number] }
  | { kind: 'draw' }

/**
 * X always moves first (tic-tac-toe convention; `getStatus` relies on this to
 * infer whose turn it is from cell-count parity). The human plays either X
 * (starts) or O (AI starts) — the choice is a runtime input to `useGame`,
 * not a module-level constant, so we can't bake HUMAN/AI identities here.
 */
export function opponent(p: Player): Player {
  return p === 'X' ? 'O' : 'X'
}
