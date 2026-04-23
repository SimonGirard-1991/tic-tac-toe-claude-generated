import { useCallback } from 'react'
import { toast } from 'sonner'
import { Board as BoardView } from '@/components/board'
import { Button } from '@/components/ui/button'
import { Header } from '@/components/header'
import { ScoreCard } from '@/components/score-card'
import { useGame } from '@/game/use-game'
import { useRecordResult } from '@/hooks/use-record-result'
import type { UserWithScore } from '@/api/client'

function statusMessage(
  status: ReturnType<typeof useGame>['status'],
  isAiThinking: boolean,
): string {
  if (status.kind === 'won') {
    return status.winner === 'X' ? 'You won!' : 'The AI won this round.'
  }
  if (status.kind === 'draw') return "It's a draw."
  if (isAiThinking) return 'AI is thinking…'
  return status.turn === 'X' ? 'Your turn.' : 'AI to play.'
}

export function GameScreen({ me }: { me: UserWithScore }) {
  const recordResult = useRecordResult()

  const onGameEnd = useCallback(
    (outcome: 'WIN' | 'LOSS' | 'DRAW') => {
      recordResult.mutate(outcome, {
        onError: (err) => {
          // The score won't be persisted, but the game result is still shown.
          // Toasting so the user (and us in dev) can see the failure.
          toast.error(`Could not save score: ${err.message}`)
        },
        onSuccess: () => {
          const message =
            outcome === 'WIN'
              ? 'Nice — win recorded.'
              : outcome === 'LOSS'
                ? 'Tough break — recorded.'
                : 'Draw recorded.'
          toast.success(message)
        },
      })
    },
    [recordResult],
  )

  const { board, status, playMove, reset, isAiThinking } = useGame({ onGameEnd })

  const isTerminal = status.kind !== 'in_progress'

  return (
    <div className="flex min-h-screen flex-col">
      <Header user={me.user} />
      <main className="mx-auto grid w-full max-w-3xl flex-1 gap-6 p-6 md:grid-cols-[1fr_auto]">
        <section aria-label="Game" className="flex flex-col gap-4">
          <div
            role="status"
            aria-live="polite"
            className="text-muted-foreground text-sm"
          >
            {statusMessage(status, isAiThinking)}
          </div>
          <BoardView
            board={board}
            status={status}
            onCellClick={playMove}
            disabled={isAiThinking || isTerminal}
          />
          <div className="flex justify-center">
            <Button onClick={reset} variant={isTerminal ? 'default' : 'outline'}>
              {isTerminal ? 'Play again' : 'Restart'}
            </Button>
          </div>
        </section>
        <aside className="w-full md:w-64">
          <ScoreCard score={me.score} />
        </aside>
      </main>
    </div>
  )
}
