import {
  opponent,
  type Board,
  type Cell,
  type GameStatus,
  type Player,
} from '@/game/types'

// INVARIANT: X always moves first. `getStatus` infers whose turn it is from
// the count of filled cells, so changing this assumption means updating both
// this file and any place that seeds a new game. Which side is "the human"
// and which is "the AI" is a runtime choice (see `pickAiMove` / `toOutcome`),
// not a fixed mapping to X/O.

/** The eight winning triplets in row-major index space. */
const WINNING_LINES: ReadonlyArray<readonly [number, number, number]> = [
  [0, 1, 2], [3, 4, 5], [6, 7, 8], // rows
  [0, 3, 6], [1, 4, 7], [2, 5, 8], // cols
  [0, 4, 8], [2, 4, 6],            // diagonals
]

export function newBoard(): Board {
  return [null, null, null, null, null, null, null, null, null]
}

export function getStatus(board: Board): GameStatus {
  for (const line of WINNING_LINES) {
    const [a, b, c] = line
    const v = board[a]
    if (v !== null && v === board[b] && v === board[c]) {
      return { kind: 'won', winner: v, line }
    }
  }
  if (board.every((cell) => cell !== null)) return { kind: 'draw' }
  const filled = board.filter((c) => c !== null).length
  // X always moves first.
  return { kind: 'in_progress', turn: filled % 2 === 0 ? 'X' : 'O' }
}

export function applyMove(board: Board, index: number, player: Player): Board {
  if (board[index] !== null) {
    throw new Error(`Cannot play on filled cell ${index}`)
  }
  const next: Cell[] = [...board]
  next[index] = player
  // Spreading a 9-tuple returns Cell[] to TS — the runtime length is always
  // 9 (we copied a 9-tuple), so the double-cast is sound.
  return next as unknown as Board
}

/**
 * Minimax for 3x3 tic-tac-toe — exhaustive, no pruning needed (total
 * reachable states ≪ 9!). The AI is the maximiser regardless of which side
 * (X or O) it plays: +1 for AI win, -1 for human win, 0 for draw. Depth is
 * baked into the score so the AI prefers faster wins and slower losses
 * (otherwise it may "stall" a loss indefinitely).
 */
function minimax(
  board: Board,
  aiPlayer: Player,
  isMaxTurn: boolean,
  depth: number,
): number {
  const status = getStatus(board)
  if (status.kind === 'won') {
    return status.winner === aiPlayer ? 10 - depth : depth - 10
  }
  if (status.kind === 'draw') return 0

  const player: Player = isMaxTurn ? aiPlayer : opponent(aiPlayer)
  let best = isMaxTurn ? -Infinity : Infinity
  for (let i = 0; i < 9; i++) {
    if (board[i] !== null) continue
    const score = minimax(applyMove(board, i, player), aiPlayer, !isMaxTurn, depth + 1)
    best = isMaxTurn ? Math.max(best, score) : Math.min(best, score)
  }
  return best
}

/**
 * Picks the AI's next move. Returns `null` only if the board has no empty
 * cells (terminal state) — callers should check `getStatus` first.
 */
export function pickAiMove(board: Board, aiPlayer: Player): number | null {
  let bestScore = -Infinity
  let bestMove: number | null = null
  for (let i = 0; i < 9; i++) {
    if (board[i] !== null) continue
    const score = minimax(applyMove(board, i, aiPlayer), aiPlayer, false, 0)
    if (score > bestScore) {
      bestScore = score
      bestMove = i
    }
  }
  return bestMove
}

/**
 * Maps a terminal `GameStatus` to the contract's ResultRequest.result enum,
 * from the *human's* perspective (what the backend records). The caller
 * supplies which side the human played — the mapping inverts if the human
 * is O and the AI is X.
 */
export function toOutcome(
  status: GameStatus,
  humanPlayer: Player,
): 'WIN' | 'LOSS' | 'DRAW' | null {
  if (status.kind === 'draw') return 'DRAW'
  if (status.kind === 'won') return status.winner === humanPlayer ? 'WIN' : 'LOSS'
  return null
}
