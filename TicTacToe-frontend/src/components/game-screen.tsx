import { useCallback, useId, useState } from 'react'
import { toast } from 'sonner'
import { Board as BoardView } from '@/components/board'
import { Button } from '@/components/ui/button'
import { Header } from '@/components/header'
import { ScoreCard } from '@/components/score-card'
import { useGame } from '@/game/use-game'
import { useRecordResult } from '@/hooks/use-record-result'
import { cn } from '@/lib/utils'
import type { UserWithScore } from '@/api/client'
import type { Player } from '@/game/types'

function statusMessage(
  status: ReturnType<typeof useGame>['status'],
  humanPlayer: Player,
  isAiThinking: boolean,
): string {
  if (status.kind === 'won') {
    return status.winner === humanPlayer ? 'You won!' : 'The AI won this round.'
  }
  if (status.kind === 'draw') return "It's a draw."
  if (isAiThinking) return 'AI is thinking…'
  return status.turn === humanPlayer ? 'Your turn.' : 'AI to play.'
}

export function GameScreen({ me }: { me: UserWithScore }) {
  const recordResult = useRecordResult()
  // X always moves first (game rule), so "I start" ⇔ "human plays X".
  // Local state is fine here: this is a personal game preference, not a
  // shareable view. A refresh resetting to the default is acceptable.
  const [humanPlayer, setHumanPlayer] = useState<Player>('X')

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

  const { board, status, playMove, reset, isAiThinking } = useGame({
    humanPlayer,
    onGameEnd,
  })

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
            {statusMessage(status, humanPlayer, isAiThinking)}
          </div>
          <BoardView
            board={board}
            status={status}
            humanPlayer={humanPlayer}
            onCellClick={playMove}
            disabled={isAiThinking || isTerminal}
          />
          <div className="flex flex-col items-center gap-3">
            <StartingPlayerChoice
              value={humanPlayer}
              onChange={setHumanPlayer}
            />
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

type StartingPlayerChoiceProps = {
  value: Player
  onChange: (next: Player) => void
}

/**
 * Native <input type="radio"> inside a <fieldset> — the most accessible
 * pattern for "pick one of two" by default. The fieldset + legend give the
 * group its accessible name ("Who starts?"), and shared `name` on the radios
 * wires up arrow-key navigation and "N of 2" announcements. We deliberately
 * don't add an inner role="radiogroup" — it would override the fieldset's
 * native grouping and detach the legend from the group.
 *
 * Changing the selection starts a new game (see the `humanPlayer`-change
 * effect in `useGame`); the legend says so for discoverability.
 */
function StartingPlayerChoice({ value, onChange }: StartingPlayerChoiceProps) {
  const groupId = useId()
  return (
    // Reset UA-default fieldset border/padding so it doesn't render a stray
    // frame around the radio group. The legend's full text stays here
    // (rather than splitting it via aria-describedby) because AT support
    // for descriptions on <fieldset> is unreliable across NVDA/VoiceOver.
    <fieldset className="flex flex-col items-center gap-2 border-0 p-0">
      <legend className="text-muted-foreground text-xs">
        Who starts? Changing this begins a new game.
      </legend>
      <div className="flex gap-2">
        <RadioPill
          name={groupId}
          label="You play X (you start)"
          checked={value === 'X'}
          onChange={() => onChange('X')}
        />
        <RadioPill
          name={groupId}
          label="You play O (AI starts)"
          checked={value === 'O'}
          onChange={() => onChange('O')}
        />
      </div>
    </fieldset>
  )
}

type RadioPillProps = {
  name: string
  label: string
  checked: boolean
  onChange: () => void
}

function RadioPill({ name, label, checked, onChange }: RadioPillProps) {
  // Visible native radio + label is the simple, accessible path. We don't
  // hide the input — screen readers and keyboard users get the standard
  // radiogroup semantics for free (Arrow keys switch between options).
  return (
    <label
      className={cn(
        'border-input flex cursor-pointer items-center gap-2 rounded-md border px-3 py-1.5 text-sm',
        'has-[:focus-visible]:outline-ring has-[:focus-visible]:outline-2 has-[:focus-visible]:outline-offset-2',
        checked ? 'bg-accent text-accent-foreground' : 'bg-background',
      )}
    >
      <input
        type="radio"
        name={name}
        checked={checked}
        onChange={onChange}
        className="accent-foreground"
      />
      {label}
    </label>
  )
}
