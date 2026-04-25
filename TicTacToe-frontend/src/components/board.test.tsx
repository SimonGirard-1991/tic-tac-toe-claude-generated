/**
 * Component tests — the top of the pyramid for unit-style tests.
 *
 * The rule: test what the user experiences, not how the component is
 * written. React Testing Library makes the right thing easy and the wrong
 * thing awkward on purpose — its queries push you toward
 *
 *    getByRole('button', { name: 'Row 1, column 1, empty' })
 *
 * and away from
 *
 *    container.querySelector('.board__cell--0')
 *
 * The first survives refactors (rename a class, swap the styling library —
 * test still passes). The second is a brittle coupling to implementation.
 *
 * Query priority cheat-sheet (memorise this order — RTL docs call it
 * the "priority order"):
 *
 *   1. getByRole            ← start here. Mirrors assistive tech.
 *   2. getByLabelText       ← form inputs with associated <label>.
 *   3. getByPlaceholderText ← when no label exists (rare).
 *   4. getByText            ← non-interactive visible text.
 *   5. getByDisplayValue    ← form inputs by current value.
 *   6. getByAltText         ← images.
 *   7. getByTitle           ← title attrs (last-resort).
 *   8. getByTestId          ← escape hatch. Try everything else first.
 *
 * Async note: these tests are all synchronous because `<Board />` is a
 * pure presentational component. When a component *does* have async
 * behaviour (data fetch, transitions, real-timer animations), prefer the
 * async findBy* queries or `waitFor` instead of `act` gymnastics:
 *
 *    await screen.findByRole('status', { name: /loaded/i })
 *    await waitFor(() => expect(handler).toHaveBeenCalled())
 *
 * `findBy*` retries the query until it resolves or the timeout hits, so
 * you never have to guess at delays.
 */
import { render, screen, within } from '@testing-library/react'
import userEvent from '@testing-library/user-event'
import { describe, expect, it, vi } from 'vitest'
import { Board } from '@/components/board'
import type { GameStatus } from '@/game/types'
import { makeBoard } from '@/test/fixtures'

const empty = makeBoard([
  null, null, null,
  null, null, null,
  null, null, null,
])

const inProgressX: GameStatus = { kind: 'in_progress', turn: 'X' }

describe('<Board />', () => {
  it('renders nine cells with human-readable accessible names', () => {
    render(
      <Board
        board={empty}
        status={inProgressX}
        humanPlayer="X"
        onCellClick={() => {}}
        disabled={false}
      />,
    )

    // Every cell is a <button>. Using getAllByRole makes it obvious what
    // we expect the DOM shape to be for assistive tech.
    const cells = screen.getAllByRole('button')
    expect(cells).toHaveLength(9)

    // We can also ask by accessible name — this is exactly what a screen
    // reader user would hear, so it's the strongest correctness signal.
    expect(
      screen.getByRole('button', { name: 'Row 1, column 1, empty' }),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Row 3, column 3, empty' }),
    ).toBeInTheDocument()
  })

  it('reflects occupied cells in the accessible name (human plays X)', () => {
    const mid = makeBoard([
      null, null, null,
      null, 'X',  null,
      null, null, 'O',
    ])
    render(
      <Board
        board={mid}
        status={inProgressX}
        humanPlayer="X"
        onCellClick={() => {}}
        disabled={false}
      />,
    )

    expect(
      screen.getByRole('button', { name: 'Row 2, column 2, X (you)' }),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Row 3, column 3, O (opponent)' }),
    ).toBeInTheDocument()
  })

  it('flips the "you"/"opponent" labels when the human plays O', () => {
    // Human chose "AI starts", so the AI is X and the human is O. The
    // accessible name is how a screen-reader user tells which mark is
    // theirs — if this flips incorrectly they can't play. Exercises the
    // humanPlayer prop end-to-end through cellLabel.
    const mid = makeBoard([
      null, null, null,
      null, 'X',  null,
      null, null, 'O',
    ])
    render(
      <Board
        board={mid}
        status={inProgressX}
        humanPlayer="O"
        onCellClick={() => {}}
        disabled={false}
      />,
    )

    expect(
      screen.getByRole('button', { name: 'Row 2, column 2, X (opponent)' }),
    ).toBeInTheDocument()
    expect(
      screen.getByRole('button', { name: 'Row 3, column 3, O (you)' }),
    ).toBeInTheDocument()
  })

  it('calls onCellClick with the right index when the user clicks an empty cell', async () => {
    const onCellClick = vi.fn()
    // `userEvent.setup()` returns an interactor bound to a fresh document.
    // Always prefer userEvent over fireEvent — it simulates the realistic
    // sequence of DOM events (pointerdown → focus → mouseup → click) and
    // will surface "this button isn't actually focusable" bugs.
    const user = userEvent.setup()

    render(
      <Board
        board={empty}
        status={inProgressX}
        humanPlayer="X"
        onCellClick={onCellClick}
        disabled={false}
      />,
    )

    await user.click(
      screen.getByRole('button', { name: 'Row 2, column 2, empty' }),
    )

    expect(onCellClick).toHaveBeenCalledTimes(1)
    expect(onCellClick).toHaveBeenCalledWith(4) // centre = index 4
  })

  it('disables every cell when `disabled` is true (AI thinking)', () => {
    render(
      <Board
        board={empty}
        status={inProgressX}
        humanPlayer="X"
        onCellClick={() => {}}
        disabled={true}
      />,
    )

    for (const cell of screen.getAllByRole('button')) {
      expect(cell).toBeDisabled()
    }
  })

  it('disables every cell when the game is over', () => {
    // Top row X win.
    const won = makeBoard([
      'X',  'X',  'X',
      null, 'O',  null,
      'O',  null, null,
    ])
    const status: GameStatus = { kind: 'won', winner: 'X', line: [0, 1, 2] }

    render(
      <Board
        board={won}
        status={status}
        humanPlayer="X"
        onCellClick={() => {}}
        disabled={false}
      />,
    )

    for (const cell of screen.getAllByRole('button')) {
      expect(cell).toBeDisabled()
    }
  })

  it('does not call onCellClick when clicking a filled cell', async () => {
    const onCellClick = vi.fn()
    const user = userEvent.setup()
    // 1 X on the board → it's O's turn by the game's "X always first"
    // invariant. Board coherence doesn't matter here; we only care about
    // the filled-cell guard.
    const mid = makeBoard([
      'X',  null, null,
      null, null, null,
      null, null, null,
    ])

    render(
      <Board
        board={mid}
        status={{ kind: 'in_progress', turn: 'O' }}
        humanPlayer="X"
        onCellClick={onCellClick}
        disabled={false}
      />,
    )

    const filled = screen.getByRole('button', { name: 'Row 1, column 1, X (you)' })
    // The component's contract is that filled cells are disabled (see
    // `isInteractive` in board.tsx). Assert that first — if someone later
    // removes that internal rule, this test fails on the *right* line
    // rather than silently continuing to pass because `userEvent.click`
    // honours the `disabled` attribute.
    expect(filled).toBeDisabled()
    await user.click(filled)

    expect(onCellClick).not.toHaveBeenCalled()
  })

  it('renders the move as visible text inside the cell', () => {
    const mid = makeBoard([
      'X',  null, null,
      null, null, null,
      null, null, null,
    ])
    render(
      <Board
        board={mid}
        status={inProgressX}
        humanPlayer="X"
        onCellClick={() => {}}
        disabled={false}
      />,
    )

    // `within` scopes a query to a subtree — useful when you want to
    // assert "this particular button contains the text X", not just
    // "the page contains the text X somewhere".
    const cell = screen.getByRole('button', { name: /Row 1, column 1, X/ })
    expect(within(cell).getByText('X')).toBeInTheDocument()
  })
})
