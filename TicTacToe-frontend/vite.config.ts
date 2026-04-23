import path from 'node:path'
import { defineConfig } from 'vite'
import react from '@vitejs/plugin-react'
import tailwindcss from '@tailwindcss/vite'

// Vite (app) config lives here. Test config is in `vitest.config.ts` —
// splitting avoids a Vite-version type clash (Vitest bundles a slightly
// older Vite internally than our top-level Vite 8 + rolldown setup).
export default defineConfig({
  plugins: [react(), tailwindcss()],
  resolve: {
    alias: {
      '@': path.resolve(__dirname, './src'),
    },
  },
  server: {
    port: 5173,
  },
})
