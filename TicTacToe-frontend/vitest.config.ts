import path from 'node:path'
import { defineConfig } from 'vitest/config'

/**
 * Vitest config. Deliberately separate from `vite.config.ts` so the test
 * toolchain doesn't drag its (slightly older, rollup-based) Vite typings
 * into the app's typecheck.
 *
 * We re-declare the `@` alias here so tests resolve imports the same way
 * the app does. Keep in sync with `vite.config.ts`.
 *
 * Note: `@vitejs/plugin-react` is intentionally not loaded here. Vitest
 * transforms TSX via esbuild, which handles the automatic JSX runtime on
 * its own. The React plugin only adds Fast Refresh (irrelevant in tests)
 * and it also pulls in a rolldown-flavoured `Plugin` type that clashes
 * with vitest's bundled rollup-based Vite typings.
 *
 * IF React Compiler is adopted later (`babel-plugin-react-compiler` wired
 * into `@vitejs/plugin-react`), tests need that compile step too — at
 * which point the type clash must be solved properly (pin Vite versions
 * or cast the plugin array). Until then, esbuild's JSX is sufficient.
 */
export default defineConfig({
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },
  test: {
    // jsdom gives tests a fake `document`/`window` so React can mount.
    // The alternative — `happy-dom` — is faster but diverges from real
    // browsers in subtle ways (focus, contenteditable). Prefer jsdom for
    // parity; switch only if test speed becomes a real problem.
    environment: 'jsdom',
    // Auto-import describe/it/expect/vi into every test file. Types come
    // from `"vitest/globals"` in tsconfig.app.json.
    globals: true,
    setupFiles: ['./src/test/setup.ts'],
    exclude: ['node_modules', 'dist'],
  },
})
