/**
 * Vitest setup — runs once before every test file (see `setupFiles` in
 * vite.config.ts). Two responsibilities:
 *
 * 1. Extend `expect` with jest-dom matchers so assertions like
 *    `expect(button).toBeDisabled()` read naturally.
 * 2. Unmount any React trees and reset jsdom between tests so state from
 *    one test never leaks into another. RTL auto-registers this cleanup
 *    when vitest globals are enabled, but declaring it explicitly makes
 *    the contract obvious and survives a future globals flip.
 */
import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach } from 'vitest'

afterEach(() => {
  cleanup()
})
