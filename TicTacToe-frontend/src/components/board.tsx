import { cn } from '@/lib/utils'
import type { Board, GameStatus, Player } from '@/game/types'

type Props = {
  board: Board
  status: GameStatus
  /** Which side the human plays — drives the "(you)" / "(opponent)" label. */
  humanPlayer: Player
  /** Called when the human clicks an empty cell on their turn. */
  onCellClick: (index: number) => void
  /** True while the AI's move is pending — disables the board. */
  disabled: boolean
}

function cellLabel(
  value: Board[number],
  index: number,
  humanPlayer: Player,
): string {
  const row = Math.floor(index / 3) + 1
  const col = (index % 3) + 1
  const occupant =
    value === null
      ? 'empty'
      : value === humanPlayer
        ? `${value} (you)`
        : `${value} (opponent)`
  return `Row ${row}, column ${col}, ${occupant}`
}

export function Board({ board, status, humanPlayer, onCellClick, disabled }: Props) {
  const winningLine =
    status.kind === 'won' ? new Set(status.line) : null

  return (
    // Plain grid of <button>s — Tab navigation and Enter/Space activation come
    // for free. We deliberately avoid role="grid" which promises roving
    // tabindex + arrow-key navigation the 9-button UI doesn't need.
    <div
      aria-label="Tic tac toe board"
      className="bg-border grid aspect-square w-full grid-cols-3 gap-1 rounded-lg p-1"
    >
      {board.map((value, i) => {
        const isWinning = winningLine?.has(i) ?? false
        const isEmpty = value === null
        const isInteractive = !disabled && isEmpty && status.kind === 'in_progress'
        return (
          <button
            type="button"
            key={i}
            aria-label={cellLabel(value, i, humanPlayer)}
            aria-disabled={!isInteractive}
            disabled={!isInteractive}
            onClick={() => onCellClick(i)}
            className={cn(
              'bg-card text-foreground flex items-center justify-center rounded-md text-5xl font-semibold transition-colors',
              'focus-visible:outline-ring focus-visible:outline-2 focus-visible:outline-offset-2',
              isInteractive && 'hover:bg-accent cursor-pointer',
              !isInteractive && !isEmpty && 'cursor-default',
              !isInteractive && isEmpty && 'cursor-not-allowed opacity-70',
              isWinning && 'bg-primary text-primary-foreground',
            )}
          >
            {value ?? ''}
          </button>
        )
      })}
    </div>
  )
}
