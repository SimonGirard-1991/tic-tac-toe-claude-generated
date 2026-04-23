import { StrictMode } from 'react'
import { createRoot } from 'react-dom/client'
import { QueryClientProvider } from '@tanstack/react-query'
import { Toaster } from '@/components/ui/sonner'
import { ErrorBoundary } from '@/components/error-boundary'
import { ThemeProvider } from '@/providers/theme-provider'
import { queryClient } from '@/providers/query-client'
import App from './App.tsx'
import './index.css'

// Provider-specific SDK context (e.g. GoogleOAuthProvider) is intentionally
// NOT mounted here — each OAuth provider in `src/auth/providers/*` owns its
// own SDK wrapper so adding a new provider never touches this file.

const rootEl = document.getElementById('root')
if (!rootEl) throw new Error('Missing #root element')

createRoot(rootEl).render(
  <StrictMode>
    <ErrorBoundary>
      <QueryClientProvider client={queryClient}>
        <ThemeProvider>
          <App />
          <Toaster richColors />
        </ThemeProvider>
      </QueryClientProvider>
    </ErrorBoundary>
  </StrictMode>,
)
