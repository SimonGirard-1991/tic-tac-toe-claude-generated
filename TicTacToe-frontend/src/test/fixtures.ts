/**
 * Shared test fixtures. Anything used by 2+ test files belongs here —
 * keeps individual test files focused on the behaviour they're asserting
 * instead of repeating setup boilerplate.
 */
import type { Board, Cell } from '@/game/types'

/**
 * Build a typed 9-cell Board from a row-major array literal. The runtime
 * check here is deliberate — better a loud error than a silent truncation
 * if a test accidentally writes a 10-cell fixture.
 */
export function makeBoard(cells: readonly Cell[]): Board {
  if (cells.length !== 9) {
    throw new Error(`Board fixture must have 9 cells, got ${cells.length}`)
  }
  return cells as unknown as Board
}
